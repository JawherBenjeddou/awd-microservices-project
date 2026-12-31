import { ChangeDetectorRef, Component, inject, Input, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiError, request, Shell } from './api';

// MS2 · Location de véhicules (Jihen Bjaoui): a customer searches, books and pays (MS6); an agency
// (a verified AGENCE_LOCATION of MS5) runs its fleet, its bookings and the check-in / check-out.

type Category = 'CITADINE' | 'BERLINE' | 'SUV' | 'UTILITAIRE' | 'LUXE';
type Status = 'EN_ATTENTE_PAIEMENT' | 'CONFIRMEE' | 'EN_COURS' | 'TERMINEE' | 'ANNULEE';
type Method = 'CARTE' | 'E_DINAR' | 'VIREMENT';

interface Price {
  prixJour: number;
  prixSemaine: number;
  caution: number;
  kmInclusParJour: number;
}
interface RentalCar {
  id: number;
  agenceId: number;
  marque: string;
  modele: string;
  annee: number;
  categorie: Category;
  nbPlaces: number;
  ville: string;
  actif: boolean;
  tarif: Price | null;
}
interface Inspection {
  id: number;
  type: 'DEPART' | 'RETOUR';
  kilometrage: number;
  niveauCarburant: number;
  dommages?: string | null;
}
interface Rental {
  id: number;
  vehiculeId: number;
  clientId: string;
  dateDebut: string;
  dateFin: string;
  montantTotal: number;
  paiementId: number | null;
  statut: Status;
  contrat?: { numero: string; signe: boolean } | null;
  etatsDesLieux: Inspection[];
}
/** Payment kept by MS6 for one booking. */
interface Payment {
  paiementId: number;
  reservationId: number;
  total: number;
  caution: number;
  statut: 'PENDING' | 'COMPLETED' | 'REFUNDED' | 'CANCELLED';
  cautionStatut: 'NON_BLOQUEE' | 'BLOQUEE' | 'RETENUE' | 'LIBEREE';
  motifRetenue?: string | null;
  reference?: string | null;
}
/** Agency as MS2 reads it from MS5 (GET rentals/vehicles/{id}/agency). */
interface Agency {
  id: number;
  nom: string;
  ville: string;
  verified: boolean;
}
/** Professional of MS5 (search line or the caller's own business). */
interface Pro {
  id: number;
  raisonSociale: string;
  ville: string;
  type: string;
  statut?: string;
}
interface Unavailability {
  id: number;
  debut: string;
  fin: string;
  motif: string;
}

type NextStep =
  | 'PAYER'
  | 'ATTENDRE_CONFIRMATION'
  | 'CHANGER_DE_VEHICULE'
  | 'RETIRER_LE_VEHICULE'
  | 'RENDRE_LE_VEHICULE'
  | 'AUCUNE';
/** GET bookings/{id}/details: MS2 adds the agency (MS5) and the payment (MS6) to the booking. */
interface RentalFile {
  reservation: Rental;
  vehicule: RentalCar;
  agence: Agency | null;
  paiement: Payment | null;
  prochaineEtape: NextStep;
  avertissements: string[];
}

const day = (offset = 0) => {
  const d = new Date(Date.now() + offset * 86_400_000);
  return new Date(d.getTime() - d.getTimezoneOffset() * 60_000).toISOString().slice(0, 10);
};
const blankCar = () => ({
  id: 0,
  agenceId: 0,
  marque: '',
  modele: '',
  annee: new Date().getFullYear(),
  categorie: 'CITADINE' as Category,
  nbPlaces: 5,
  ville: '',
  prixJour: 90,
  prixSemaine: 560,
  caution: 500,
  kmInclusParJour: 250,
});
const pause = (ms: number) => new Promise((done) => setTimeout(done, ms));

@Component({
  selector: 'app-location-tab',
  imports: [FormsModule],
  templateUrl: './location-tab.html',
})
export class LocationTab implements OnInit {
  @Input({ required: true }) shell!: Shell;
  private changes = inject(ChangeDetectorRef);

  view = 'Louer';
  categories: Record<Category, string> = {
    CITADINE: 'Citadine',
    BERLINE: 'Berline',
    SUV: 'SUV',
    UTILITAIRE: 'Utilitaire',
    LUXE: 'Luxe',
  };
  categoryKeys = Object.keys(this.categories) as Category[];
  statuses: Record<Status, string> = {
    EN_ATTENTE_PAIEMENT: 'En attente de paiement',
    CONFIRMEE: 'Confirmée',
    EN_COURS: 'En cours',
    TERMINEE: 'Terminée',
    ANNULEE: 'Annulée',
  };
  statusKeys = Object.keys(this.statuses) as Status[];
  methods: Record<Method, string> = {
    CARTE: 'Carte bancaire',
    E_DINAR: 'e-Dinar',
    VIREMENT: 'Virement',
  };
  methodKeys = Object.keys(this.methods) as Method[];
  today = day();
  private money = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 2 });

  /** Every vehicle, used to name the vehicle of a booking. */
  fleet: RentalCar[] = [];
  // Louer
  search = { ville: '', du: day(1), au: day(4), categorie: '' };
  cities: string[] = [];
  cars: RentalCar[] = [];
  searched = false;
  chosen?: RentalCar;
  agency?: Agency;
  // Mes locations
  mine: Rental[] = [];
  /** Payments of the customer, by payment id. */
  payments: Record<number, Payment> = {};
  method: Method = 'CARTE';
  file?: RentalFile;
  /** Booking whose vehicle is being changed, with the vehicles free on the same dates. */
  changing?: Rental;
  alternatives: RentalCar[] = [];
  steps: Record<NextStep, string> = {
    PAYER: 'Réglez la location pour la confirmer.',
    ATTENDRE_CONFIRMATION: 'Confirmation du paiement en cours.',
    CHANGER_DE_VEHICULE: 'L’agence est suspendue : changez de véhicule ou annulez.',
    RETIRER_LE_VEHICULE: 'Retirez le véhicule à l’agence le jour du départ.',
    RENDRE_LE_VEHICULE: 'Rendez le véhicule à l’agence à la date de retour.',
    AUCUNE: 'Aucune action à faire.',
  };
  // Réservations (agence)
  bookings: Rental[] = [];
  statusFilter: Status | '' = '';
  inspecting?: Rental;
  inspection = { kilometrage: 0, niveauCarburant: 100, dommages: '' };
  // Mon parc (agence)
  agencies: Pro[] = [];
  form = blankCar();
  planning?: RentalCar;
  unavailabilities: Unavailability[] = [];
  block = { debut: day(1), fin: day(2), motif: '' };

  get views() {
    return ['Louer', 'Mes locations', ...(this.shell.session.pro ? ['Réservations', 'Mon parc'] : [])];
  }
  /** Rental days of the current search: 0 until both dates are valid. */
  get days() {
    const { du, au } = this.search;
    const n = Math.round((Date.parse(au) - Date.parse(du)) / 86_400_000);
    return du && au && n > 0 ? n : 0;
  }
  get shownBookings() {
    return this.statusFilter ? this.bookings.filter((b) => b.statut === this.statusFilter) : this.bookings;
  }
  get myFleet() {
    if (this.shell.session.admin) return this.fleet;
    const ids = this.agencies.map((a) => a.id);
    return this.fleet.filter((c) => ids.includes(c.agenceId));
  }

  ngOnInit() {
    // After the first render: the shell shows its progress bar while the catalogue loads.
    queueMicrotask(() => this.open(this.view));
  }

  /**
   * Runs an action through the shell (progress bar, notice, error). This component is only
   * re-rendered when it is marked: once now for the busy state, once when the action has ended.
   */
  private run(action: () => Promise<unknown>, success?: string | (() => string)) {
    const done = this.shell.run(action, success).finally(() => this.changes.markForCheck());
    this.changes.markForCheck();
    return done;
  }
  private api<T>(path: string, method = 'GET', body?: unknown) {
    return request<T>(this.shell.session.token, path, method, body);
  }
  /** GET that answers undefined when the resource is missing or its service is down. */
  private async optional<T>(path: string, ...statuses: number[]) {
    try {
      return await this.api<T>(path);
    } catch (e) {
      if (e instanceof ApiError && statuses.includes(e.status)) return undefined;
      throw e;
    }
  }

  tnd(amount: number) {
    return this.money.format(amount) + ' TND';
  }
  label(vehicleId: number) {
    const car = this.fleet.find((c) => c.id === vehicleId);
    return car ? `${car.marque} ${car.modele} · ${car.ville}` : `Véhicule n° ${vehicleId}`;
  }
  /** Same rule as MS2: full weeks at the weekly price, remaining days at the daily price. */
  estimate(car: RentalCar) {
    if (!car.tarif || !this.days) return 0;
    return Math.floor(this.days / 7) * car.tarif.prixSemaine + (this.days % 7) * car.tarif.prixJour;
  }
  paymentOf(rental: Rental): Payment | undefined {
    return this.payments[rental.paiementId ?? 0];
  }
  inspectionOf(rental: Rental, type: 'DEPART' | 'RETOUR') {
    return rental.etatsDesLieux.find((e) => e.type === type);
  }
  agencyName(id: number) {
    return this.agencies.find((a) => a.id === id)?.raisonSociale || `Agence n° ${id}`;
  }

  open(view: string) {
    if (this.shell.busy) return;
    this.view = view;
    this.chosen = this.inspecting = this.planning = undefined;
    this.file = this.changing = undefined;
    this.run(async () => {
      this.fleet = await this.api<RentalCar[]>('rentals/vehicles');
      if (view === 'Mes locations') await this.loadMine();
      else if (view === 'Réservations') this.bookings = await this.api<Rental[]>('bookings');
      else if (view === 'Mon parc') await this.loadAgencies();
      else this.catalogue();
    });
  }

  // ---------- Louer ----------
  private catalogue() {
    this.cars = this.fleet.filter((c) => c.actif && c.tarif);
    this.cities = [...new Set(this.cars.map((c) => c.ville))].sort();
    // Default city: the one with the most vehicles to rent.
    const size = (city: string) => this.cars.filter((c) => c.ville === city).length;
    this.search.ville ||= [...this.cities].sort((a, b) => size(b) - size(a))[0] || '';
    this.searched = false;
  }
  find() {
    const { ville, du, au, categorie } = this.search;
    this.chosen = undefined;
    this.run(async () => {
      const query = new URLSearchParams({ ville, dateDebut: du, dateFin: au });
      if (categorie) query.set('categorie', categorie);
      this.cars = await this.api<RentalCar[]>('rentals/vehicles/search?' + query);
      this.searched = true;
    });
  }
  pick(car: RentalCar) {
    this.chosen = car;
    this.agency = undefined;
    // MS2 asks MS5 for the agency with the token of the customer (OpenFeign).
    this.run(async () => {
      this.agency = await this.optional<Agency>(`rentals/vehicles/${car.id}/agency`, 404, 503);
    });
  }
  book(car: RentalCar) {
    const { du, au } = this.search;
    this.run(async () => {
      await this.api('bookings', 'POST', { vehiculeId: car.id, dateDebut: du, dateFin: au });
      this.chosen = undefined;
      this.view = 'Mes locations';
      await this.loadMine();
    }, 'Réservation enregistrée. Réglez-la pour la confirmer.');
  }

  // ---------- Mes locations ----------
  private async loadMine() {
    this.mine = await this.api<Rental[]>('bookings/history');
    const payments = (await this.optional<Payment[]>('payments', 503)) || [];
    this.payments = Object.fromEntries(payments.map((p) => [p.paiementId, p]));
  }
  /** MS6 takes the payment and publishes payment.completed; MS2 confirms the booking when it consumes it. */
  pay(rental: Rental) {
    let confirmed = false;
    this.run(
      async () => {
        await this.api(`payments/${rental.paiementId}/pay`, 'POST', { methode: this.method });
        for (let attempt = 0; attempt < 10 && !confirmed; attempt++) {
          await pause(500);
          confirmed = (await this.api<Rental>('bookings/' + rental.id)).statut !== 'EN_ATTENTE_PAIEMENT';
        }
        await this.loadMine();
      },
      () =>
        confirmed
          ? 'Paiement accepté. Votre réservation est confirmée.'
          : 'Paiement enregistré. La confirmation arrive : actualisez dans un instant.',
    );
  }
  cancel(rental: Rental) {
    const paid = rental.statut === 'CONFIRMEE';
    this.run(
      async () => {
        await this.api('bookings/' + rental.id, 'DELETE');
        await this.loadMine();
      },
      paid ? 'Réservation annulée. Le paiement est remboursé.' : 'Réservation annulée.',
    );
  }
  showFile(rental: Rental) {
    this.changing = undefined;
    this.run(async () => {
      this.file = await this.api<RentalFile>(`bookings/${rental.id}/details`);
    });
  }
  /** Vehicles free on the dates of the booking, in the city of its current vehicle. */
  chooseAnother(rental: Rental) {
    this.file = undefined;
    this.run(async () => {
      const ville = this.fleet.find((c) => c.id === rental.vehiculeId)?.ville || '';
      const query = new URLSearchParams({ ville, dateDebut: rental.dateDebut, dateFin: rental.dateFin });
      const free = await this.api<RentalCar[]>('rentals/vehicles/search?' + query);
      this.alternatives = free.filter((c) => c.id !== rental.vehiculeId);
      this.changing = rental;
    });
  }
  changeCar(rental: Rental, car: RentalCar) {
    this.run(async () => {
      await this.api(`bookings/${rental.id}/vehicle`, 'PUT', { vehiculeId: car.id });
      this.changing = undefined;
      await this.loadMine();
    }, 'Véhicule changé. L’ancien paiement est clos : réglez le nouveau montant.');
  }
  refresh() {
    this.run(() => this.loadMine());
  }

  // ---------- Réservations (agence) ----------
  refuse(rental: Rental) {
    this.run(async () => {
      await this.api(`bookings/${rental.id}/decision`, 'PUT', { decision: 'REFUSER' });
      this.bookings = await this.api<Rental[]>('bookings');
    }, 'Réservation refusée.');
  }
  inspect(rental?: Rental) {
    this.inspecting = rental;
    const depart = rental && this.inspectionOf(rental, 'DEPART');
    this.inspection = {
      kilometrage: depart?.kilometrage ?? 0,
      niveauCarburant: depart?.niveauCarburant ?? 100,
      dommages: '',
    };
  }
  saveInspection() {
    const rental = this.inspecting!;
    const out = rental.statut === 'EN_COURS';
    const { kilometrage, niveauCarburant, dommages } = this.inspection;
    this.run(
      async () => {
        await this.api(`bookings/${rental.id}/${out ? 'checkout' : 'checkin'}`, 'POST', {
          kilometrage,
          niveauCarburant,
          dommages: dommages.trim() || null,
        });
        this.inspecting = undefined;
        this.bookings = await this.api<Rental[]>('bookings');
      },
      out
        ? dommages.trim()
          ? 'Retour enregistré. Les dommages sont signalés : la caution est retenue.'
          : 'Retour enregistré. Location terminée.'
        : 'Départ enregistré. Le contrat est signé.',
    );
  }

  // ---------- Mon parc (agence) ----------
  private async loadAgencies() {
    if (this.shell.session.admin) {
      this.agencies = await this.api<Pro[]>('pros/search?type=AGENCE_LOCATION');
    } else {
      const own = await this.optional<Pro>('pros/me', 404);
      this.agencies = own && own.type === 'AGENCE_LOCATION' && own.statut === 'VERIFIE' ? [own] : [];
    }
    this.edit();
  }
  edit(car?: RentalCar) {
    this.planning = undefined;
    this.form = car
      ? {
          ...blankCar(),
          ...car,
          ...(car.tarif || {}),
        }
      : { ...blankCar(), agenceId: this.agencies[0]?.id || 0, ville: this.agencies[0]?.ville || '' };
  }
  save() {
    const { id, prixJour, prixSemaine, caution, kmInclusParJour, ...car } = this.form;
    const body = {
      agenceId: Number(car.agenceId),
      marque: car.marque.trim(),
      modele: car.modele.trim(),
      annee: car.annee,
      categorie: car.categorie,
      nbPlaces: car.nbPlaces,
      ville: car.ville.trim(),
    };
    this.run(async () => {
      const saved = id
        ? await this.api<RentalCar>('rentals/vehicles/' + id, 'PUT', body)
        : await this.api<RentalCar>('rentals/vehicles', 'POST', body);
      await this.api(`rentals/vehicles/${saved.id}/pricing`, 'PUT', {
        prixJour,
        prixSemaine,
        caution,
        kmInclusParJour,
      });
      this.fleet = await this.api<RentalCar[]>('rentals/vehicles');
      this.edit();
    }, id ? 'Véhicule mis à jour.' : 'Véhicule publié.');
  }
  toggle(car: RentalCar) {
    this.run(
      async () => {
        if (car.actif) await this.api('rentals/vehicles/' + car.id, 'DELETE');
        else await this.api(`rentals/vehicles/${car.id}/activate`, 'PUT');
        this.fleet = await this.api<RentalCar[]>('rentals/vehicles');
      },
      car.actif ? 'Véhicule retiré de la location.' : 'Véhicule remis en location.',
    );
  }
  plan(car: RentalCar) {
    this.planning = car;
    this.block = { debut: day(1), fin: day(2), motif: '' };
    this.run(async () => {
      this.unavailabilities = await this.api(`rentals/vehicles/${car.id}/unavailabilities`);
    });
  }
  addBlock() {
    const car = this.planning!;
    this.run(async () => {
      await this.api(`rentals/vehicles/${car.id}/unavailabilities`, 'POST', this.block);
      this.unavailabilities = await this.api(`rentals/vehicles/${car.id}/unavailabilities`);
      this.block.motif = '';
    }, 'Indisponibilité enregistrée.');
  }
  removeBlock(item: Unavailability) {
    const car = this.planning!;
    this.run(async () => {
      await this.api(`rentals/vehicles/${car.id}/unavailabilities/${item.id}`, 'DELETE');
      this.unavailabilities = this.unavailabilities.filter((u) => u.id !== item.id);
    });
  }
}
