import { ChangeDetectorRef, Component, inject, Input, OnDestroy, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiError, Car, request, Shell, stamp, when, whenFree } from './api';

// MS4 · Pièces détachées (Aziz Barhoumi): a customer searches the catalogue by text or by vehicle,
// orders, pays through MS6 and follows the delivery; a seller publishes an offer, alone or attached
// to one of their listings (MS1); the administrator ships the paid orders.

type Category = 'MOTEUR' | 'FREINAGE' | 'SUSPENSION' | 'ELECTRIQUE' | 'CARROSSERIE' | 'ENTRETIEN';
type Condition = 'NEUVE' | 'OCCASION' | 'RECONDITIONNEE';
type Status = 'EN_ATTENTE_PAIEMENT' | 'PAYEE' | 'EXPEDIEE' | 'LIVREE' | 'ANNULEE';
type Method = 'CARTE' | 'E_DINAR' | 'VIREMENT';

/** Vehicles a part fits: "*" stands for every brand or every model. */
interface Fit {
  marque: string;
  modele: string;
  anneeDebut: number;
  anneeFin: number;
}
interface Part {
  id: number;
  reference: string;
  nom: string;
  categorie: Category;
  fabricant: string;
  compatibilites: Fit[];
}
interface PartOffer {
  id: number;
  pieceId: number;
  vendeurId: number;
  etat: Condition;
  prix: number;
  stock: number;
}
interface PartDetail extends Part {
  offres: PartOffer[];
}
interface Line {
  offreId: number;
  quantite: number;
  prixUnitaire: number;
  pieceId: number;
  reference: string;
  nom: string;
}
interface Shipment {
  transporteur: string;
  numeroSuivi: string;
  dateExpedition: string;
  livraisonPrevue: string;
}
interface Order {
  id: number;
  acheteurId: number;
  dateCommande: string;
  total: number;
  /** Payment MS6 opened for the order (OpenFeign), paid with POST payments/{id}/pay. */
  paiementId: number | null;
  statut: Status;
  lignes: Line[];
  expedition: Shipment | null;
}
/** Answer of MS4 once it has read the vehicle of a listing in MS1. */
interface Compatibility {
  marque: string;
  modele: string;
  annee: number;
  disponibilite: { stockTotal: number; prixMinimum: number | null };
}
interface BasketLine {
  offer: PartOffer;
  part: Part;
  quantity: number;
}

const day = (offset = 0) => {
  const d = new Date(Date.now() + offset * 86_400_000);
  return new Date(d.getTime() - d.getTimezoneOffset() * 60_000).toISOString().slice(0, 10);
};
const blankSearch = () => ({ q: '', marque: '', modele: '', annee: null as number | null });
const blankOffer = () => ({
  pieceId: 0,
  etat: 'OCCASION' as Condition,
  prix: 50,
  stock: 1,
  listingId: 0,
});
const blankShipment = () => ({ transporteur: 'Aramex', numeroSuivi: '', livraisonPrevue: day(3) });
const pause = (ms: number) => new Promise((done) => setTimeout(done, ms));
/** A listing in one of these statuses has left the market: no part is attached to it. */
const gone = ['VENDUE', 'RETIREE'];

@Component({
  selector: 'app-parts-tab',
  imports: [FormsModule],
  templateUrl: './parts-tab.html',
})
export class PartsTab implements OnInit, OnDestroy {
  @Input({ required: true }) shell!: Shell;
  /** View shown first: "Mes commandes" when a shipping notification leads here. */
  @Input() start = 'Catalogue';
  private changes = inject(ChangeDetectorRef);
  /** Timer of whenFree: a reload waiting for the request in progress to end. */
  waiting?: ReturnType<typeof setTimeout>;
  view = 'Catalogue';
  categories: Record<Category, string> = {
    ENTRETIEN: 'Entretien',
    MOTEUR: 'Moteur',
    FREINAGE: 'Freinage',
    SUSPENSION: 'Suspension',
    ELECTRIQUE: 'Électrique',
    CARROSSERIE: 'Carrosserie',
  };
  categoryKeys = Object.keys(this.categories) as Category[];
  conditions: Record<Condition, string> = {
    NEUVE: 'Neuve',
    OCCASION: 'Occasion',
    RECONDITIONNEE: 'Reconditionnée',
  };
  conditionKeys = Object.keys(this.conditions) as Condition[];
  statuses: Record<Status, string> = {
    EN_ATTENTE_PAIEMENT: 'En attente de paiement',
    PAYEE: 'Payée · en préparation',
    EXPEDIEE: 'Expédiée',
    LIVREE: 'Livrée',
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
  when = when;
  stamp = stamp;
  private money = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 2 });

  /** Listings of MS1: a search by vehicle, a compatibility check or an offer starts from one. */
  listings: Car[] = [];
  // Catalogue
  search = blankSearch();
  /** Vehicle of the search that produced the list on screen, empty for the whole catalogue. */
  found = '';
  /** Listing chosen in "Véhicule du marché": it fills the brand, the model and the year. */
  vehicle = 0;
  category: Category | '' = '';
  parts: Part[] = [];
  chosen?: PartDetail;
  /** Quantity typed next to each offer, by offer id. */
  quantities: Record<number, number> = {};
  checked = 0;
  check?: { ok: boolean; text: string };
  basket: BasketLine[] = [];
  // Mes commandes
  orders: Order[] = [];
  method: Method = 'CARTE';
  // Vendre
  catalogue: Part[] = [];
  offer = blankOffer();
  // Expéditions (administrateur)
  all: Order[] = [];
  statusFilter: Status | '' = 'PAYEE';
  shipping?: Order;
  shipment = blankShipment();

  get views() {
    return [
      'Catalogue',
      'Mes commandes',
      'Vendre',
      ...(this.shell.session.admin ? ['Expéditions'] : []),
    ];
  }
  get shown() {
    return this.category ? this.parts.filter((p) => p.categorie === this.category) : this.parts;
  }
  /** MS4 wants the brand and the model together, and a year only with them. */
  get incomplete() {
    const { marque, modele, annee } = this.search;
    return !marque.trim() !== !modele.trim() || (annee != null && !marque.trim());
  }
  /** MS4 refuses a year before the first automobile; the form stops at 2100. */
  get badYear() {
    const { annee } = this.search;
    return annee != null && !(Number.isInteger(annee) && annee >= 1886 && annee <= 2100);
  }
  get total() {
    return this.basket.reduce((sum, line) => sum + line.offer.prix * line.quantity, 0);
  }
  get units() {
    return this.basket.reduce((sum, line) => sum + line.quantity, 0);
  }
  /** Listings the seller may attach an offer to: their own, still on the market. */
  get myListings() {
    return this.listings.filter(
      (c) => c.vendeurId === this.shell.session.profile && !gone.includes(c.statut),
    );
  }
  get market() {
    return this.listings.filter((c) => !gone.includes(c.statut));
  }

  ngOnInit() {
    // After the first render: the shell shows its progress bar while the catalogue loads.
    queueMicrotask(() => this.open(this.views.includes(this.start) ? this.start : this.view));
  }
  ngOnDestroy() {
    clearTimeout(this.waiting);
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

  tnd(amount: number) {
    return this.money.format(amount) + ' TND';
  }
  vehicleName(car: Car) {
    return `${car.vehicule.marque} ${car.vehicule.modele} ${car.vehicule.annee}`;
  }
  fit(f: Fit) {
    if (f.marque === '*') return `Tous véhicules ${f.anneeDebut}–${f.anneeFin}`;
    return `${f.marque} ${f.modele === '*' ? '(tous modèles)' : f.modele} ${f.anneeDebut}–${f.anneeFin}`;
  }
  fits(part: Part) {
    return part.compatibilites.map((f) => this.fit(f)).join(' · ');
  }
  seller(offer: PartOffer) {
    return offer.vendeurId === this.shell.session.profile
      ? 'Votre offre'
      : 'Vendeur n° ' + offer.vendeurId;
  }
  /** Units of an offer still free once the basket is counted. */
  left(offer: PartOffer) {
    return offer.stock - (this.basket.find((l) => l.offer.id === offer.id)?.quantity ?? 0);
  }

  open(view: string) {
    if (this.shell.busy) return;
    this.view = view;
    this.shipping = undefined;
    this.run(async () => {
      if (view === 'Mes commandes') return this.loadOrders();
      if (view === 'Expéditions') return this.loadAll();
      // MS1 down: the catalogue still opens, only the choice of a vehicle is empty.
      this.listings = await this.api<Car[]>('listings').catch(() => []);
      if (view === 'Vendre') {
        this.catalogue = await this.api<Part[]>('parts/search');
        this.offer.pieceId ||= this.catalogue[0]?.id ?? 0;
      } else await this.load();
    });
  }

  // ---------- Catalogue ----------
  private async load() {
    const { q, marque, modele, annee } = this.search;
    const query = new URLSearchParams();
    if (q.trim()) query.set('q', q.trim());
    if (marque.trim() && modele.trim()) {
      query.set('marque', marque.trim());
      query.set('modele', modele.trim());
      if (annee) query.set('annee', String(annee));
    }
    const criteria = query.toString();
    this.parts = await this.api<Part[]>('parts/search' + (criteria ? '?' + criteria : ''));
    this.found = query.has('marque')
      ? [query.get('marque'), query.get('modele'), query.get('annee')].filter(Boolean).join(' ')
      : '';
    if (this.chosen && !this.parts.some((p) => p.id === this.chosen!.id)) this.chosen = undefined;
  }
  find() {
    this.run(() => this.load());
  }
  /** A listing of the market gives its brand, model and year to the search. */
  pickVehicle() {
    const car = this.listings.find((c) => c.id === Number(this.vehicle));
    this.search = car
      ? {
          ...this.search,
          marque: car.vehicule.marque,
          modele: car.vehicule.modele,
          annee: car.vehicule.annee,
        }
      : { ...this.search, marque: '', modele: '', annee: null };
    whenFree(this, () => this.find());
  }
  reset() {
    this.search = blankSearch();
    this.vehicle = 0;
    this.category = '';
    this.find();
  }
  pick(part: Part) {
    this.run(async () => {
      this.check = undefined;
      this.chosen = await this.api<PartDetail>('parts/' + part.id);
      for (const o of this.chosen.offres) this.quantities[o.id] ||= 1;
      this.checked = Number(this.vehicle) || this.market[0]?.id || 0;
    });
  }
  /** MS4 reads the vehicle of the listing in MS1 (OpenFeign), then answers for this part. */
  verify() {
    const part = this.chosen!;
    this.run(async () => {
      try {
        const c = await this.api<Compatibility>(
          `parts/${part.id}/compatibility?listingId=${this.checked}`,
        );
        const stock = c.disponibilite.stockTotal;
        this.check = {
          ok: true,
          text:
            `Compatible avec ${c.marque} ${c.modele} ${c.annee} · ` +
            (stock
              ? `${stock} en stock, à partir de ${this.tnd(c.disponibilite.prixMinimum ?? 0)}`
              : 'en rupture de stock'),
        };
      } catch (e) {
        // 409 is an answer, not a failure: the part does not fit this vehicle.
        if (!(e instanceof ApiError) || e.status !== 409) throw e;
        this.check = { ok: false, text: e.message };
      }
    });
  }
  add(offer: PartOffer) {
    const quantity = Math.max(1, Math.min(this.left(offer), Math.floor(this.quantities[offer.id] || 1)));
    const line = this.basket.find((l) => l.offer.id === offer.id);
    if (line) line.quantity += quantity;
    else this.basket.push({ offer, part: this.chosen!, quantity });
    this.quantities[offer.id] = 1;
  }
  remove(line: BasketLine) {
    this.basket = this.basket.filter((l) => l !== line);
  }
  /** MS4 records the order and asks MS6 to open its payment in the same call. */
  order() {
    this.run(async () => {
      await this.api('parts-orders', 'POST', {
        acheteurId: this.shell.session.profile,
        lignes: this.basket.map((l) => ({ offreId: l.offer.id, quantite: l.quantity })),
      });
      this.basket = [];
      this.chosen = undefined;
      this.view = 'Mes commandes';
      await this.loadOrders();
    }, 'Commande enregistrée. Réglez-la pour la confirmer.');
  }

  // ---------- Mes commandes ----------
  private async loadOrders() {
    this.orders = await this.api<Order[]>(
      'parts-orders/history?acheteurId=' + this.shell.session.profile,
    );
  }
  /** MS6 takes the payment and publishes PaymentCompleted; MS4 takes the stock when it consumes it. */
  pay(order: Order) {
    let statut: Status = order.statut;
    this.run(
      async () => {
        await this.api(`payments/${order.paiementId}/pay`, 'POST', { methode: this.method });
        for (let attempt = 0; attempt < 10 && statut === 'EN_ATTENTE_PAIEMENT'; attempt++) {
          await pause(500);
          statut = (await this.api<Order>('parts-orders/' + order.id)).statut;
        }
        await this.loadOrders();
      },
      () =>
        statut === 'PAYEE'
          ? 'Paiement accepté. Votre commande est en préparation.'
          : statut === 'ANNULEE'
            ? 'Le stock a été vendu entre-temps : commande annulée et paiement remboursé.'
            : 'Paiement enregistré. La confirmation arrive : actualisez dans un instant.',
    );
  }
  cancel(order: Order) {
    this.run(async () => {
      await this.api(`parts-orders/${order.id}/cancel`, 'PUT');
      await this.loadOrders();
    }, 'Commande annulée.');
  }
  receive(order: Order) {
    this.run(async () => {
      await this.api(`parts-orders/${order.id}/deliver`, 'PUT');
      await this.loadOrders();
    }, 'Réception confirmée. Merci !');
  }
  refresh() {
    this.run(() => (this.view === 'Expéditions' ? this.loadAll() : this.loadOrders()));
  }

  // ---------- Vendre ----------
  publish() {
    const { pieceId, etat, prix, stock, listingId } = this.offer;
    this.run(async () => {
      await this.api('parts/offers', 'POST', {
        pieceId: Number(pieceId),
        vendeurId: this.shell.session.profile,
        etat,
        prix,
        stock,
        ...(Number(listingId) ? { listingId: Number(listingId) } : {}),
      });
      this.offer = { ...blankOffer(), pieceId };
      // Back to the catalogue, on the part that has just received the offer.
      this.search = blankSearch();
      this.vehicle = 0;
      this.category = '';
      this.view = 'Catalogue';
      await this.load();
      this.check = undefined;
      this.chosen = await this.api<PartDetail>('parts/' + pieceId);
      for (const o of this.chosen.offres) this.quantities[o.id] ||= 1;
      this.checked = this.market[0]?.id || 0;
    }, 'Offre publiée dans le catalogue.');
  }

  // ---------- Expéditions (administrateur) ----------
  private async loadAll() {
    this.all = await this.api<Order[]>(
      'parts-orders' + (this.statusFilter ? '?statut=' + this.statusFilter : ''),
    );
    if (this.shipping && !this.all.some((o) => o.id === this.shipping!.id)) this.shipping = undefined;
  }
  filter() {
    this.shipping = undefined;
    whenFree(this, () => this.run(() => this.loadAll()));
  }
  prepare(order: Order) {
    this.shipping = order;
    this.shipment = blankShipment();
  }
  /** MS4 records the shipment and publishes PartOrderShipped: MS6 notifies the buyer. */
  ship() {
    const order = this.shipping!;
    this.run(async () => {
      await this.api(`parts-orders/${order.id}/ship`, 'PUT', this.shipment);
      this.shipping = undefined;
      await this.loadAll();
    }, `Commande n° ${order.id} expédiée. L’acheteur est prévenu.`);
  }
}
