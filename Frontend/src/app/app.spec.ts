import { TestBed } from '@angular/core/testing';
import { App } from './app';
import { label, newCar, when } from './api';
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
