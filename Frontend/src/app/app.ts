import {
  afterNextRender,
  ChangeDetectorRef,
  Component,
  DestroyRef,
  inject,
  Injector,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Session } from './session';
import {
  ApiError,
  Booking,
  Car,
  CompatiblePart,
  History,
  label,
  Message,
  newCar,
  Notice,
  Offer,
  reasons,
  Repair,
  Report,
  request,
  Service,
  stamp,
  Thread,
  when,
} from './api';
import { LocationTab } from './location-tab';
import { ModerationTab } from './moderation-tab';
import { PartsTab } from './parts-tab';
import { ProfileTab } from './profile-tab';

const inbox = 'interactions/messagerie/conversations';
const tomorrow = () => {
  const d = new Date(Date.now() + 86400000);
  return [
    d.getFullYear(),
    String(d.getMonth() + 1).padStart(2, '0'),
    String(d.getDate()).padStart(2, '0'),
  ].join('-');
};

/** Screens kept in their own component: they load their data themselves. */
const standalone = ['Location', 'Pièces', 'Profil', 'Modération'];
/** A listing in one of these statuses is gone: no offer, no booking, hidden from the market. */
const gone = ['VENDUE', 'RETIREE'];
/** sessionStorage key: a page reload comes back to the screen the user was on. */
const lastTab = 'aw-tab';

@Component({
  selector: 'app-root',
  imports: [FormsModule, LocationTab, ModerationTab, PartsTab, ProfileTab],
  templateUrl: './app.html',
})
export class App {
  private changes = inject(ChangeDetectorRef);
  private injector = inject(Injector);
  private destroyed = inject(DestroyRef);
  private fade?: ReturnType<typeof setTimeout>;
  session = new Session();
  tab = 'Marché';
  busy = false;
  error = '';
  notice = '';
  search = '';
  budget?: number;
  sort = '';
  /** Marché: only the listings of the signed-in seller, whatever their status. */
  mine = false;
  cars: Car[] = [];
  favoriteIds: number[] = [];
  compared: number[] = [];
  comparison: Car[] = [];
  selected?: Car;
  editing?: Car;
  photo = '';
  offers: Offer[] = [];
  amount = 0;
  text = '';
  history?: History;
  services: Service[] = [];
  bookings: Booking[] = [];
  repairs: Repair[] = [];
  garage?: { name: string; city: string };
  rating?: { count: number; averageRating: number };
  reviews: { rating: number; comment: string; createdAt?: string }[] = [];
  serviceId = '';
  carId = 0;
  day = tomorrow();
  slots: string[] = [];
  slot = '';
  issue = '';
  comment = '';
  stars = 5;
  work = '';
  mileage = 0;
  /** Atelier: parts of MS4 that fit the vehicle of the open appointment, and the one to quote. */
  compatible: CompatiblePart[] = [];
  partId = 0;
  partQuantity = 1;
  /** Counts the notifications opened on the screen already shown: that screen is then loaded again. */
  visit = 0;
  /** View the "Pièces" screen opens on: the orders when a shipping notification leads there. */
  partsView = 'Catalogue';
  opened = '';
  /** Notifications of MS6: the unread count is shown in the header, the list on demand. */
  unread = 0;
  notices: Notice[] = [];
  bell = false;
  /** Report of the open listing: the one already sent, or the one being written. */
  reported?: Report;
  reason = 'FRAUDE';
  reasonText = '';
  reasons = reasons;
  reasonKeys = Object.keys(reasons);
  threads: Thread[] = [];
  thread?: Thread;
  messages: Message[] = [];
  fuels = ['ESSENCE', 'DIESEL', 'HYBRIDE', 'ELECTRIQUE', 'GPL'];
  price = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 2 });
  note = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 1 });
  label = label;
  when = when;
  stamp = stamp;
  /** The moderation screen of MS6 is only offered to an administrator. */
  get tabs() {
    return [
      'Marché',
      'Location',
      'Atelier',
      'Pièces',
      'Messages',
      'Favoris',
      'Profil',
      ...(this.session.admin ? ['Modération'] : []),
    ];
  }
  get service() {
    return this.services.find((x) => x.id === this.serviceId);
  }
  /** Stock of the part chosen for the quote: the quantity cannot exceed it. */
  /** A quoted part needs a whole quantity between one unit and its stock. */
  get badQuantity() {
    const quantity = this.partQuantity;
    return (
      !!Number(this.partId) && !(Number.isInteger(quantity) && quantity >= 1 && quantity <= this.partStock)
    );
  }
  get partStock() {
    return this.compatible.find((p) => p.partId === Number(this.partId))?.stock ?? 1;
  }
  get filtered() {
    const term = this.search.toLowerCase().trim();
    const rows = this.cars.filter(
      (c) =>
        (this.tab === 'Favoris'
          ? this.favoriteIds.includes(c.id)
          : this.mine
            ? c.vendeurId === this.session.profile
            : !gone.includes(c.statut)) &&
        [c.titre, c.vehicule.marque, c.vehicule.modele, c.description]
          .join(' ')
          .toLowerCase()
          .includes(term) &&
        (!this.budget || c.prix <= this.budget),
    );
    return this.sort
      ? rows.sort((a, b) => (this.sort === 'asc' ? a.prix - b.prix : b.prix - a.prix))
      : rows;
  }
  /** Workshop: a garage only takes a vehicle that is still on sale. */
  get bookable() {
    return this.cars.filter((c) => !gone.includes(c.statut));
  }
  /** Comparison: the lowest price, the lowest mileage and the most recent year are highlighted. */
  get best() {
    const of = (pick: (c: Car) => number, choose: (...n: number[]) => number) =>
      choose(...this.comparison.map(pick));
    return {
      prix: of((c) => c.prix, Math.min),
      km: of((c) => c.vehicule.kilometrage, Math.min),
      annee: of((c) => c.vehicule.annee, Math.max),
    };
  }
  owns(car: Car) {
    return car.vendeurId === this.session.profile;
  }
  available(car: Car) {
    return !gone.includes(car.statut);
  }
  /** MS1 accepts an offer from 70 % of a negotiable price, and only the price itself otherwise. */
  minOffer(car: Car) {
    return car.negociable ? Math.ceil(car.prix * 0.7) : car.prix;
  }
  starsOf(rating: number) {
    const full = Math.max(0, Math.min(5, Math.round(rating)));
    return '★'.repeat(full) + '☆'.repeat(5 - full);
  }
  ngOnInit() {
    this.run(async () => {
      await this.session.init();
      if (this.session.token) await this.load();
    }).then(() => {
      const saved = sessionStorage.getItem(lastTab);
      if (this.session.token && saved && saved !== this.tab && this.tabs.includes(saved))
        this.go(saved);
    });
    // A notification raised by someone else (a shipped order, a decision) shows up by itself.
    const poll = setInterval(() => this.countUnread(), 30_000);
    this.destroyed.onDestroy(() => clearInterval(poll));
  }
  private api<T>(path: string, method = 'GET', body?: unknown) {
    return request<T>(this.session.token, path, method, body);
  }
  async run(action: () => Promise<unknown>, success: string | (() => string) = '') {
    if (this.busy) return;
    this.busy = true;
    this.error = '';
    this.notice = '';
    clearTimeout(this.fade);
    try {
      await action();
      this.countUnread();
      this.notice = typeof success === 'function' ? success() : success;
      // A confirmation leaves by itself; an error stays until it is read and closed.
      if (this.notice) this.fade = setTimeout(() => this.dismiss(), 5000);
    } catch (e) {
      this.error = e instanceof Error ? e.message : 'Erreur réseau';
      // Expired token: back to the welcome screen, where the message invites to sign in again.
      if (e instanceof ApiError && e.status === 401) this.session.clear();
    } finally {
      this.busy = false;
      this.changes.markForCheck();
    }
  }
  dismiss() {
    this.notice = '';
    this.error = '';
    this.changes.markForCheck();
  }
  async load() {
    this.cars = await this.api<Car[]>('listings');
    this.favoriteIds = await this.api<number[]>('listings/favorites');
    this.services = (await this.api<Service[]>('garage-services')).filter((s) => s.active);
    this.serviceId ||= this.services[0]?.id;
    if (!this.bookable.some((c) => c.id === this.carId)) this.carId = this.bookable[0]?.id || 0;
  }
  // ---------- Notifications (MS6) ----------
  /** Never shown as an error: without MS6 the header simply keeps its last count. */
  private countUnread() {
    if (!this.session.token) return;
    this.api<{ nonLues: number }>('notifications/unread-count').then(
      (result) => {
        if (result.nonLues === this.unread) return;
        this.unread = result.nonLues;
        this.changes.markForCheck();
      },
      () => undefined,
    );
  }
  toggleBell() {
    if (this.bell) {
      this.bell = false;
      return;
    }
    this.run(async () => {
      this.notices = await this.api<Notice[]>('notifications');
      this.unread = this.notices.filter((n) => !n.lue).length;
      this.bell = true;
    });
  }
  /** Reading a notification opens the screen it is about. */
  openNotice(notice: Notice) {
    this.bell = false;
    const tab = notice.ecran && this.tabs.includes(notice.ecran) ? notice.ecran : '';
    const read = notice.lue
      ? Promise.resolve()
      : this.api('notifications/' + notice.id + '/read', 'PUT').then(
          () => this.countUnread(),
          () => undefined,
        );
    notice.lue = true;
    read.then(() => {
      if (!tab || this.busy) return;
      const again = tab === this.tab && standalone.includes(tab);
      this.go(tab);
      if (notice.type === 'PartOrderShipped') this.partsView = 'Mes commandes';
      // A screen that loads itself is created again, to show what the notification announces.
      if (again) this.visit++;
    });
  }
  readAll() {
    this.run(async () => {
      await this.api('notifications/read-all', 'PUT');
      this.notices = this.notices.map((n) => ({ ...n, lue: true }));
      this.unread = 0;
    });
  }

  go(tab: string) {
    if (this.busy) return;
    this.bell = false;
    if (tab !== this.tab) this.mine = false;
    this.tab = tab;
    this.partsView = 'Catalogue';
    // Also reached after a request (a notification that was just read), outside any click.
    this.changes.markForCheck();
    sessionStorage.setItem(lastTab, tab);
    this.selected = undefined;
    this.editing = undefined;
    this.comparison = [];
    this.search = '';
    this.budget = undefined;
    this.text = '';
    this.thread = undefined;
    this.opened = '';
    if (standalone.includes(tab)) return;
    this.run(async () => {
      if (tab === 'Messages') this.threads = await this.api<Thread[]>(inbox);
      else {
        await this.load();
        if (tab === 'Atelier') {
          await this.schedule();
          await this.loadBookings();
        }
      }
    });
  }
  view(car: Car) {
    this.run(() => this.read(car.id));
  }
  private async read(id: number) {
    this.offers = [];
    this.history = undefined;
    this.reported = undefined;
    this.reasonText = '';
    this.text = '';
    this.selected = await this.api<Car>('listings/' + id);
    this.amount = this.selected.prix;
    this.offers = await this.api<Offer[]>('listings/' + id + '/offers');
    this.history = await this.api<History>('listings/' + id + '/historique-entretien');
    // Without MS6 the page still opens: only the state of a report already sent is unknown.
    // An administrator receives every report: only their own counts here.
    const mine = await this.api<Report[]>('reports').catch(() => []);
    this.reported = mine.find(
      (r) =>
        r.annonceId === id &&
        r.statut === 'EN_ATTENTE' &&
        String(r.auteurId) === String(this.session.profile),
    );
  }
  /** Opens a listing from another screen (the moderation of MS6), whatever its status. */
  show(id: number) {
    if (this.busy) return;
    this.tab = 'Marché';
    sessionStorage.setItem(lastTab, this.tab);
    this.selected = undefined;
    this.editing = undefined;
    this.comparison = [];
    this.run(async () => {
      await this.load();
      await this.read(id);
    });
  }
  /** MS6 checks the listing in MS1, then keeps the report for the administrator. */
  report(car: Car) {
    this.run(async () => {
      this.reported = await this.api<Report>('reports', 'POST', {
        annonceId: car.id,
        motif: this.reason,
        description: this.reasonText.trim() || undefined,
      });
      this.reasonText = '';
    }, 'Signalement envoyé à la modération.');
  }
  favorite(id: number) {
    this.run(async () => {
      this.favoriteIds = await this.api(
        'listings/' + id + '/favorite?enabled=' + !this.favoriteIds.includes(id),
        'PUT',
      );
    });
  }
  toggle(id: number) {
    this.compared = this.compared.includes(id)
      ? this.compared.filter((x) => x !== id)
      : [...this.compared, id].slice(0, 3);
  }
  compare() {
    this.run(async () => {
      this.comparison = await this.api('listings/compare', 'POST', this.compared);
    });
  }
  /** No reply possible: MS6 archived the conversation, or its listing has left the market. */
  closed(thread: Thread) {
    return thread.statut !== 'OUVERTE' || thread.annonceDisponible === 'NON';
  }
  /** Workshop of a listed vehicle, from its page. */
  bookFor(car: Car) {
    this.carId = car.id;
    this.go('Atelier');
  }
  edit(car?: Car) {
    this.editing = car ? structuredClone(car) : newCar();
    this.photo = '';
    this.editing.vendeurId = this.session.profile;
  }
  save(car: Car) {
    let saved: Car | undefined;
    this.run(
      async () => {
        saved = await this.api<Car>(
          car.id ? 'listings/' + car.id : 'listings',
          car.id ? 'PUT' : 'POST',
          car,
        );
        this.editing = saved;
        if (this.photo)
          await this.api('listings/' + saved.id + '/photos', 'POST', { url: this.photo });
        await this.load();
        this.editing = undefined;
        this.selected = undefined;
        // A withdrawn listing has left the market: show it where its owner still finds it.
        if (saved.statut === 'RETIREE') this.mine = true;
      },
      // MS1 keeps the listing of a professional as a draft until MS5 says the seller is verified.
      () =>
        car.statut === 'PUBLIEE' && saved?.statut === 'BROUILLON'
          ? 'Annonce enregistrée en brouillon : votre profil professionnel doit d’abord être vérifié.'
          : 'Annonce enregistrée.',
    );
  }
  buyer(action: string) {
    const car = this.selected!;
    this.run(
      async () => {
        const data = await this.api<{ conversationId: number }>(
          'listings/' + car.id + '/' + action,
          'POST',
          {
            acheteurId: this.session.profile,
            montant: this.amount,
            message: this.text,
            commentaire: this.text,
            garageServiceId: this.serviceId,
          },
        );
        this.text = '';
        if (action === 'contact') {
          this.threads = await this.api<Thread[]>(inbox);
          this.tab = 'Messages';
          sessionStorage.setItem(lastTab, this.tab);
          this.selected = undefined;
          const thread = this.threads.find((t) => t.id === data.conversationId);
          if (thread) await this.readThread(thread);
        } else this.offers = await this.api('listings/' + car.id + '/offers');
      },
      action === 'inspection'
        ? 'Inspection demandée. Le vendeur a été prévenu.'
        : action === 'offers'
          ? 'Offre envoyée au vendeur.'
          : 'Envoi confirmé.',
    );
  }
  decision(path: string) {
    const id = this.selected!.id;
    this.run(async () => {
      await this.api('listings/' + id + '/' + path, 'PUT');
      this.selected = await this.api<Car>('listings/' + id);
      this.offers = await this.api('listings/' + id + '/offers');
    }, 'Statut mis à jour.');
  }
  async readThread(thread: Thread) {
    const result = await this.api<{ conversation?: { statut: string }; messages: Message[] }>(
      inbox + '/' + thread.id + '/messages',
    );
    // MS6 archives the conversation as soon as the car is sold: the reply box follows.
    this.thread = { ...thread, statut: result.conversation?.statut ?? thread.statut };
    this.messages = result.messages;
    this.text = '';
    afterNextRender(
      () => {
        const chat = document.querySelector('.chat');
        if (chat) chat.scrollTop = chat.scrollHeight;
      },
      { injector: this.injector },
    );
  }
  open(thread: Thread) {
    this.run(() => this.readThread(thread));
  }
  send() {
    if (!this.text.trim()) return;
    this.run(async () => {
      await this.api(inbox + '/' + this.thread!.id + '/messages', 'POST', { contenu: this.text });
      await this.readThread(this.thread!);
      this.threads = await this.api(inbox);
    });
  }
  async schedule() {
    this.slot = '';
    this.slots = [];
    this.rating = undefined;
    this.garage = undefined;
    this.reviews = [];
    if (!this.service || !this.day) return;
    const id = this.service.garageId;
    [this.garage, this.rating, this.slots, this.reviews] = await Promise.all([
      this.api<{ name: string; city: string }>('business-profiles/' + id),
      this.api<{ count: number; averageRating: number }>('reviews/garages/' + id + '/summary'),
      this.api<string[]>(
        'workshop/garages/' + id + '/slots?serviceId=' + this.serviceId + '&date=' + this.day,
      ),
      this.api<{ rating: number; comment: string; createdAt?: string }[]>('reviews/garages/' + id),
    ]);
  }
  refreshSlots() {
    this.run(() => this.schedule());
  }
  async loadBookings() {
    this.bookings = await this.api('appointments');
    this.repairs = await this.api('repair-requests');
  }
  book() {
    this.run(async () => {
      const base = { garageId: this.service!.garageId, garageServiceId: this.serviceId };
      const confirmLowRating =
        this.rating && this.rating.count >= 3 && this.rating.averageRating < 3.5;
      if (confirmLowRating && !confirm('Note inférieure à 3,5. Maintenir la réservation ?'))
        throw Error('Réservation annulée.');
      await this.api('appointments', 'POST', {
        ...base,
        scheduledAt: this.slot,
        vehicleListingId: this.carId,
        notes: this.issue,
        confirmLowRating,
      });
      this.issue = '';
      await this.loadBookings();
      await this.schedule();
    }, 'Rendez-vous enregistré.');
  }
  repair(b: Booking) {
    return this.repairs.find((r) => r.id === b.repairRequestId);
  }
  expand(b: Booking) {
    this.opened = this.opened === b.id ? '' : b.id;
    this.comment = '';
    this.work = '';
    this.mileage = b.mileageKm;
    this.compatible = [];
    this.partId = 0;
    this.partQuantity = 1;
    const quoting = this.repair(b)?.status === 'SUBMITTED' && b.status === 'CONFIRMED';
    if (this.opened && this.session.pro && quoting) this.loadParts(b);
  }
  /**
   * Parts of MS4 in stock for the vehicle of the appointment: the garage adds one to its quote.
   * Not an error when MS4 is away: the quote is then made of labour only.
   */
  private loadParts(b: Booking) {
    if (!b.vehicleBrand) return;
    const query = new URLSearchParams({ marque: b.vehicleBrand });
    if (b.vehicleModel) query.set('modele', b.vehicleModel);
    if (b.vehicleYear) query.set('annee', String(b.vehicleYear));
    this.api<{ items: CompatiblePart[] }>('parts/compatible?' + query).then(
      (result) => {
        if (this.opened !== b.id) return;
        this.compatible = result.items.filter((p) => p.stock > 0);
        this.changes.markForCheck();
      },
      () => undefined,
    );
  }
  update(b: Booking, action: string) {
    const url = 'appointments/' + b.id + '/';
    this.run(async () => {
      switch (action) {
        case 'cancel':
          await this.api(url + 'cancel', 'PUT');
          break;
        case 'quote':
          await this.api(url + 'quote', 'POST', {
            parts: Number(this.partId)
              ? [{ partId: Number(this.partId), quantity: this.partQuantity }]
              : [],
          });
          break;
        case 'accept':
        case 'reject':
          await this.api('quotes/' + b.repairRequestId + '/decision', 'PUT', {
            accepted: action === 'accept',
          });
          break;
        case 'start':
          await this.api(url + 'status', 'PUT', { status: 'IN_PROGRESS' });
          break;
        case 'finish':
          await this.api(url + 'intervention', 'POST', {
            work: this.work,
            mileageKm: this.mileage,
          });
          break;
        case 'review':
          await this.api('reviews', 'POST', {
            appointmentId: b.id,
            rating: this.stars,
            comment: this.comment,
          });
          this.comment = '';
          break;
      }
      await this.loadBookings();
      await this.schedule();
    }, 'Mise à jour enregistrée.');
  }
}
