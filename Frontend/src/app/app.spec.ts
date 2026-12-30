import { TestBed } from '@angular/core/testing';
import { App } from './app';
import { label, newCar, when, whenFree } from './api';
import { PartsTab } from './parts-tab';
import { Session } from './session';

/** Unsigned token with the claims the client reads: enough for Session, which never verifies it. */
function token(expiresInSeconds: number, roles: string[] = ['USER']) {
  const claims = {
    exp: Math.floor(Date.now() / 1000) + expiresInSeconds,
    preferred_username: 'user',
    profile_id: 2,
    realm_access: { roles },
  };
  return 'x.' + btoa(JSON.stringify(claims)).replace(/=+$/, '') + '.x';
}

describe('App', () => {
  afterEach(() => sessionStorage.clear());

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [App],
    })
      .compileComponents();
  });

  it('should create the app', () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    expect(app).toBeTruthy();
  });

  it('should render title', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('h1')?.textContent).toContain('vous appartient');
  });

  it('caps comparisons at three different listings', () => {
    const app = TestBed.createComponent(App).componentInstance;
    [1, 2, 3, 4].forEach(id => app.toggle(id));
    expect(app.compared).toEqual([1, 2, 3]);
    app.toggle(2);
    expect(app.compared).toEqual([1, 3]);
  });

  it('combines budget, search, availability and favorites', () => {
    const app = TestBed.createComponent(App).componentInstance;
    app.cars = [1, 2, 3].map(id => ({...newCar(), id, titre: 'BMW', prix: id*1000}));
    app.cars[0].statut = 'VENDUE';
    app.budget = 2500;
    app.search = 'bmw';
    expect(app.filtered.map(c => c.id)).toEqual([2]);
    app.tab = 'Favoris';
    app.favoriteIds = [1];
    expect(app.filtered.map(c => c.id)).toEqual([1]);
  });

  it('lists every listing of the seller, sold ones included, under "Mes annonces"', () => {
    const app = TestBed.createComponent(App).componentInstance;
    app.session.profile = 7;
    app.cars = [1, 2, 3].map(id => ({...newCar(), id, vendeurId: id === 3 ? 9 : 7}));
    app.cars[0].statut = 'VENDUE';
    expect(app.filtered.map(c => c.id)).toEqual([2, 3]);
    app.mine = true;
    expect(app.filtered.map(c => c.id)).toEqual([1, 2]);
    expect(app.bookable.map(c => c.id)).toEqual([2, 3]);
  });

  it('highlights the best price, year and mileage of a comparison', () => {
    const app = TestBed.createComponent(App).componentInstance;
    app.comparison = [1, 2].map(id => ({...newCar(), id, prix: id*1000}));
    app.comparison[0].vehicule = {...app.comparison[0].vehicule, annee: 2018, kilometrage: 90000};
    app.comparison[1].vehicule = {...app.comparison[1].vehicule, annee: 2022, kilometrage: 30000};
    expect(app.best).toEqual({prix: 1000, km: 30000, annee: 2022});
  });

  it('accepts offers from 70 % of a negotiable price only', () => {
    const app = TestBed.createComponent(App).componentInstance;
    expect(app.minOffer({...newCar(), prix: 128000})).toBe(89600);
    expect(app.minOffer({...newCar(), prix: 128000, negociable: false})).toBe(128000);
  });

  it('closes a conversation that is archived or whose listing has left the market', () => {
    const app = TestBed.createComponent(App).componentInstance;
    const thread = {id: 1, annonceTitre: 'BMW M3', statut: 'OUVERTE'};
    expect(app.closed(thread)).toBe(false);
    expect(app.closed({...thread, annonceDisponible: 'INCONNU'})).toBe(false);
    expect(app.closed({...thread, annonceDisponible: 'NON'})).toBe(true);
    expect(app.closed({...thread, statut: 'ARCHIVEE', annonceDisponible: 'OUI'})).toBe(true);
  });

  it('words statuses in French and keeps the hour of a date without a zone', () => {
    expect(label('PUBLIEE')).toBe('Disponible');
    expect(label('COMPLETED')).toBe('Terminé');
    expect(label('NOUVEAU_STATUT')).toBe('NOUVEAU_STATUT');
    expect(when('2027-01-06T08:00:00')).toContain('08:00');
    expect(when('2027-01-06T08:00:00')).toContain('2027');
    expect(when(undefined)).toBe('');
  });

  it('offers the parts screen to everyone and the moderation to an administrator only', () => {
    const app = TestBed.createComponent(App).componentInstance;
    expect(app.tabs).toContain('Pièces');
    expect(app.tabs).not.toContain('Modération');
    app.session.admin = true;
    expect(app.tabs.at(-1)).toBe('Modération');
  });

  it('limits the quantity of a quoted part to its stock', () => {
    const app = TestBed.createComponent(App).componentInstance;
    app.compatible = [{partId: 6, name: 'Filtre à huile sport', price: 29, stock: 18}];
    expect(app.partStock).toBe(1);
    app.partId = 6;
    expect(app.partStock).toBe(18);
    // The quote is sent with a whole quantity between one unit and the stock.
    expect(app.badQuantity).toBe(false);
    for (const quantity of [0, 19, 1.5, null as unknown as number]) {
      app.partQuantity = quantity;
      expect(app.badQuantity).toBe(true);
    }
    app.partId = 0;
    expect(app.badQuantity).toBe(false);
  });

  it('applies the last choice made in a list once the request in progress has ended', async () => {
    const owner = {shell: {session: {token: '', profile: 0, pro: false, admin: false}, busy: true, run: async () => {}},
      waiting: undefined as ReturnType<typeof setTimeout> | undefined};
    const applied: string[] = [];
    whenFree(owner, () => applied.push('first'));
    whenFree(owner, () => applied.push('second'));
    expect(applied).toEqual([]);
    owner.shell.busy = false;
    await new Promise((resolve) => setTimeout(resolve, 250));
    expect(applied).toEqual(['second']);
    whenFree(owner, () => applied.push('third'));
    expect(applied).toEqual(['second', 'third']);
  });

  it('keeps the session after a page reload while the token is valid', async () => {
    sessionStorage.setItem('aw-session', JSON.stringify({access: token(600, ['USER', 'PRO']), id: 'id'}));
    const session = new Session();
    await session.init();
    expect([session.name, session.profile, session.pro, session.admin]).toEqual(['user', 2, true, false]);
    expect(session.role).toBe('Professionnel');
  });

  it('forgets an expired session', async () => {
    sessionStorage.setItem('aw-session', JSON.stringify({access: token(-60), id: 'id'}));
    const session = new Session();
    await session.init();
    expect(session.token).toBe('');
    expect(sessionStorage.getItem('aw-session')).toBeNull();
  });
});

describe('PartsTab', () => {
  const shell = {
    session: {token: 't', profile: 2, pro: false, admin: false},
    busy: false,
    run: async () => {},
  };
  const part = {id: 6, reference: 'FLT-002', nom: 'Filtre à huile sport', categorie: 'ENTRETIEN' as const,
    fabricant: 'Mann', compatibilites: []};
  const offer = {id: 7, pieceId: 6, vendeurId: 101, etat: 'NEUVE' as const, prix: 29.5, stock: 3};

  function tab() {
    const component = TestBed.createComponent(PartsTab).componentInstance;
    component.shell = shell;
    return component;
  }

  it('wants the brand and the model together, and a year only with them', () => {
    const parts = tab();
    expect(parts.incomplete).toBe(false);
    parts.search.marque = 'BMW';
    expect(parts.incomplete).toBe(true);
    parts.search.modele = 'M3';
    parts.search.annee = 2018;
    expect(parts.incomplete).toBe(false);
    parts.search.marque = parts.search.modele = '';
    expect(parts.incomplete).toBe(true);
  });

  it('refuses a year MS4 would not accept', () => {
    const parts = tab();
    expect(parts.badYear).toBe(false);
    for (const [year, bad] of [[2018, false], [1886, false], [18, true], [2101, true], [2018.5, true]] as const) {
      parts.search.annee = year;
      expect(parts.badYear).toBe(bad);
    }
  });

  it('names the vehicles a part fits, universal parts included', () => {
    const parts = tab();
    expect(parts.fit({marque: '*', modele: '*', anneeDebut: 1990, anneeFin: 2035})).toBe('Tous véhicules 1990–2035');
    expect(parts.fit({marque: 'BMW', modele: '*', anneeDebut: 2010, anneeFin: 2030})).toBe('BMW (tous modèles) 2010–2030');
    expect(parts.fit({marque: 'BMW', modele: 'M3', anneeDebut: 2014, anneeFin: 2020})).toBe('BMW M3 2014–2020');
  });

  it('never puts more than the stock of an offer in the basket', () => {
    const parts = tab();
    parts.chosen = {...part, offres: [offer]};
    parts.quantities[offer.id] = 2;
    parts.add(offer);
    parts.quantities[offer.id] = 5;
    parts.add(offer);
    expect(parts.basket.map(line => line.quantity)).toEqual([3]);
    expect([parts.left(offer), parts.units, parts.total]).toEqual([0, 3, 88.5]);
    expect(parts.seller(offer)).toBe('Vendeur n° 101');
    expect(parts.seller({...offer, vendeurId: 2})).toBe('Votre offre');
    parts.remove(parts.basket[0]);
    expect(parts.total).toBe(0);
  });

  it('shows the shipping screen to an administrator only', () => {
    const parts = tab();
    expect(parts.views).toEqual(['Catalogue', 'Mes commandes', 'Vendre']);
    parts.shell = {...shell, session: {...shell.session, admin: true}};
    expect(parts.views.at(-1)).toBe('Expéditions');
  });
});
