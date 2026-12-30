import { ChangeDetectorRef, Component, inject, Input, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiError, download, request, Shell } from './api';

// MS5 · Profils & professionnels (Nader Ayedi): the user's profile and vehicles, the space of a
// professional (documents, opening hours, promotions), the public search and the admin verification.

type ProType = 'CONCESSIONNAIRE' | 'AGENCE_LOCATION' | 'GARAGE' | 'VENDEUR_PIECES';
type Status = 'EN_ATTENTE' | 'VERIFIE' | 'REJETE' | 'SUSPENDU';
type DocType = 'REGISTRE_COMMERCE' | 'PATENTE' | 'PIECE_IDENTITE';

interface Profile {
  id: number;
  nom: string;
  prenom: string;
  email: string;
  ville?: string;
  telephone?: string;
  typeCompte: string;
}
interface Vehicle {
  id: number;
  immatriculation: string;
  vin?: string | null;
  marque: string;
  modele: string;
  annee?: number | null;
  kilometrage?: number | null;
}
interface Doc {
  id: number;
  type: DocType;
  nomFichier: string;
  fichierUrl: string;
}
interface Promo {
  id: number;
  titre: string;
  description?: string;
  pourcentageRemise?: number | null;
  debut: string;
  fin: string;
  active: boolean;
  enCours: boolean;
}
interface ProForm {
  raisonSociale: string;
  type: ProType;
  description?: string;
  adresse?: string;
  ville: string;
  telephone?: string;
  latitude?: number | null;
  longitude?: number | null;
}
interface Pro extends ProForm {
  id: number;
  proprietaireId: number;
  noteMoyenne: number;
  nombreAvis: number;
  statut: Status;
  motifDecision?: string | null;
  documents: Doc[];
  horaires: { jour: string; ouverture: string; fermeture: string }[];
  promotions: Promo[];
}
interface ProLine {
  id: number;
  raisonSociale: string;
  type: ProType;
  ville: string;
  adresse?: string;
  telephone?: string;
  noteMoyenne: number;
  nombreAvis: number;
  distanceKm?: number | null;
}
interface Day {
  jour: string;
  label: string;
  open: boolean;
  ouverture: string;
  fermeture: string;
}

const DAYS: [string, string][] = [
  ['MONDAY', 'Lundi'],
  ['TUESDAY', 'Mardi'],
  ['WEDNESDAY', 'Mercredi'],
  ['THURSDAY', 'Jeudi'],
  ['FRIDAY', 'Vendredi'],
  ['SATURDAY', 'Samedi'],
  ['SUNDAY', 'Dimanche'],
];
/** City centres (latitude, longitude): a quick way to place a business or search around a city. */
const CITIES: Record<string, [number, number]> = {
  Tunis: [36.8065, 10.1815],
  Sousse: [35.8256, 10.6369],
  Sfax: [34.7406, 10.7603],
  Bizerte: [37.2744, 9.8739],
  Nabeul: [36.4561, 10.7376],
};
const blankVehicle = (): Vehicle => ({ id: 0, immatriculation: '', vin: '', marque: '', modele: '' });
const blankPro = (): ProForm => ({ raisonSociale: '', type: 'GARAGE', ville: '' });
const blankPromo = () => ({ titre: '', description: '', pourcentageRemise: null as number | null, debut: '', fin: '' });

@Component({
  selector: 'app-profile-tab',
  imports: [FormsModule],
  templateUrl: './profile-tab.html',
})
export class ProfileTab implements OnInit {
  @Input({ required: true }) shell!: Shell;
  private changes = inject(ChangeDetectorRef);

  view = 'Mon profil';
  types: Record<ProType, string> = {
    CONCESSIONNAIRE: 'Concessionnaire',
    AGENCE_LOCATION: 'Agence de location',
    GARAGE: 'Garage',
    VENDEUR_PIECES: 'Vendeur de pièces',
  };
  typeKeys = Object.keys(this.types) as ProType[];
  statuses: Record<Status, string> = {
    EN_ATTENTE: 'En attente de vérification',
    VERIFIE: 'Vérifié',
    REJETE: 'Rejeté',
    SUSPENDU: 'Suspendu',
  };
  docs: Record<DocType, string> = {
    REGISTRE_COMMERCE: 'Registre de commerce',
    PATENTE: 'Patente',
    PIECE_IDENTITE: 'Pièce d’identité',
  };
  docKeys = Object.keys(this.docs) as DocType[];
  cities = Object.keys(CITIES);
  week = DAYS.map(([jour, label]) => ({ jour, label }));

  // Mon profil
  me?: Profile;
  draft = { nom: '', prenom: '', ville: '', telephone: '' };
  // Mes véhicules
  vehicles: Vehicle[] = [];
  car = blankVehicle();
  // Espace pro
  pro?: Pro;
  proForm = blankPro();
  proEditing = false;
  docType: DocType = 'REGISTRE_COMMERCE';
  file?: File;
  days: Day[] = [];
  promo = blankPromo();
  // Trouver un pro
  filters = { type: '', ville: '', around: '', radiusKm: 20 };
  results: ProLine[] = [];
  detail?: Pro;
  // Vérifications (admin)
  all: Pro[] = [];
  motifs: Record<number, string> = {};

  get views() {
    const admin = this.shell.session.admin ? ['Vérifications'] : [];
    return ['Mon profil', 'Mes véhicules', 'Espace pro', 'Trouver un pro', ...admin];
  }

  ngOnInit() {
    // After the first render: the shell shows its progress bar while the profile loads.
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
  /** GET that answers undefined on 404: "not created yet" is a normal state here. */
  private async optional<T>(path: string) {
    try {
      return await this.api<T>(path);
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) return undefined;
      throw e;
    }
  }

  open(view: string) {
    if (this.shell.busy) return;
    this.view = view;
    this.detail = undefined;
    this.run(async () => {
      if (view === 'Mes véhicules') this.vehicles = await this.api('my-vehicles');
      else if (view === 'Espace pro') await this.loadPro();
      else if (view === 'Trouver un pro') await this.find();
      else if (view === 'Vérifications') this.all = await this.api('pros/all');
      else await this.loadMe();
    });
  }

  // ---------- Mon profil ----------
  private async loadMe() {
    this.me = await this.optional<Profile>('profiles/me');
    if (this.me) {
      const { nom, prenom, ville = '', telephone = '' } = this.me;
      this.draft = { nom, prenom, ville, telephone };
    }
  }
  saveMe() {
    this.run(async () => {
      this.me = await this.api<Profile>(
        this.me ? 'profiles/me' : 'profiles',
        this.me ? 'PUT' : 'POST',
        this.draft,
      );
    }, 'Profil enregistré.');
  }

  // ---------- Mes véhicules ----------
  editCar(vehicle?: Vehicle) {
    this.car = vehicle ? { ...vehicle } : blankVehicle();
  }
  saveCar() {
    this.run(async () => {
      const { id, ...body } = this.car;
      await this.api(id ? 'my-vehicles/' + id : 'my-vehicles', id ? 'PUT' : 'POST', {
        ...body,
        vin: body.vin || null,
      });
      this.car = blankVehicle();
      this.vehicles = await this.api('my-vehicles');
    }, 'Véhicule enregistré.');
  }
  removeCar(vehicle: Vehicle) {
    if (!confirm('Retirer ' + vehicle.marque + ' ' + vehicle.modele + ' de vos véhicules ?')) return;
    this.run(async () => {
      await this.api('my-vehicles/' + vehicle.id, 'DELETE');
      this.vehicles = await this.api('my-vehicles');
    }, 'Véhicule retiré.');
  }

  // ---------- Espace pro ----------
  private async loadPro() {
    this.me = await this.optional<Profile>('profiles/me');
    this.show(await this.optional<Pro>('pros/me'));
  }
  private show(pro?: Pro) {
    this.pro = pro;
    this.proEditing = false;
    this.proForm = pro ? { ...pro } : blankPro();
    this.days = DAYS.map(([jour, label]) => {
      const hour = pro?.horaires.find((h) => h.jour === jour);
      return {
        jour,
        label,
        open: !!hour,
        ouverture: hour?.ouverture.slice(0, 5) || '08:00',
        fermeture: hour?.fermeture.slice(0, 5) || '18:00',
      };
    });
  }
  place(city: string) {
    if (!CITIES[city]) return;
    [this.proForm.latitude, this.proForm.longitude] = CITIES[city];
    this.proForm.ville ||= city;
  }
  savePro() {
    this.run(async () => {
      const { raisonSociale, type, description, adresse, ville, telephone, latitude, longitude } =
        this.proForm;
      const body = { raisonSociale, type, description, adresse, ville, telephone, latitude, longitude };
      this.show(
        await this.api<Pro>(this.pro ? 'pros/' + this.pro.id : 'pros', this.pro ? 'PUT' : 'POST', body),
      );
    }, 'Profil professionnel enregistré.');
  }
  pick(event: Event) {
    this.file = (event.target as HTMLInputElement).files?.[0];
  }
  upload(input: HTMLInputElement) {
    this.run(async () => {
      const form = new FormData();
      form.append('type', this.docType);
      form.append('file', this.file!);
      await this.api('pros/' + this.pro!.id + '/documents', 'POST', form);
      this.file = undefined;
      input.value = '';
      this.show(await this.api<Pro>('pros/me'));
    }, 'Justificatif déposé.');
  }
  saveHours() {
    this.run(async () => {
      const hours = this.days
        .filter((d) => d.open)
        .map(({ jour, ouverture, fermeture }) => ({ jour, ouverture, fermeture }));
      this.show(await this.api<Pro>('pros/' + this.pro!.id + '/hours', 'PUT', hours));
    }, 'Horaires enregistrés.');
  }
  promotion(action: 'add' | 'toggle' | 'delete', promo?: Promo) {
    const url = 'pros/' + this.pro!.id + '/promotions';
    this.run(async () => {
      if (action === 'add') {
        await this.api(url, 'POST', this.promo);
        this.promo = blankPromo();
      } else if (action === 'toggle') await this.api(url + '/' + promo!.id + '/toggle', 'PATCH', {});
      else await this.api(url + '/' + promo!.id, 'DELETE');
      this.show(await this.api<Pro>('pros/me'));
    }, 'Promotions mises à jour.');
  }
  openDocument(doc: Doc) {
    this.run(async () => {
      // fichierUrl = /api/pros/{id}/documents/{docId}/file, readable by the owner and the admins only
      const blob = await download(this.shell.session.token, doc.fichierUrl.replace(/^\/api\//, ''));
      window.open(URL.createObjectURL(blob), '_blank');
    });
  }

  // ---------- Trouver un pro ----------
  private position() {
    return new Promise<[number, number]>((resolve, reject) =>
      navigator.geolocation.getCurrentPosition(
        (p) => resolve([p.coords.latitude, p.coords.longitude]),
        () => reject(Error('Position indisponible. Choisissez une ville.')),
        { timeout: 8000 },
      ),
    );
  }
  private async find() {
    const { type, ville, around, radiusKm } = this.filters;
    const query = new URLSearchParams();
    if (type) query.set('type', type);
    if (ville.trim()) query.set('ville', ville.trim());
    if (around) {
      const [lat, lng] = around === 'me' ? await this.position() : CITIES[around];
      query.set('lat', String(lat));
      query.set('lng', String(lng));
      query.set('radiusKm', String(radiusKm || 20));
    }
    this.results = await this.api<ProLine[]>('pros/search?' + query);
  }
  search() {
    this.detail = undefined;
    this.run(() => this.find());
  }
  hours(pro: Pro, jour: string) {
    const hour = pro.horaires.find((h) => h.jour === jour);
    return hour ? hour.ouverture.slice(0, 5) + ' – ' + hour.fermeture.slice(0, 5) : 'Fermé';
  }
  showPro(id: number) {
    this.run(async () => {
      this.detail = await this.api<Pro>('pros/' + id);
    });
  }

  // ---------- Vérifications (admin) ----------
  decide(pro: Pro, statut: Status) {
    this.run(
      async () => {
        await this.api('pros/' + pro.id + '/verification', 'PUT', {
          statut,
          motif: this.motifs[pro.id] || undefined,
        });
        this.motifs[pro.id] = '';
        this.all = await this.api('pros/all');
      },
      pro.raisonSociale + ' : ' + this.statuses[statut].toLowerCase() + '.',
    );
  }
}
