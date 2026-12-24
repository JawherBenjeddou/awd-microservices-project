import { TestBed } from '@angular/core/testing';
import { App } from './app';
import { newCar } from './api';

describe('App', () => {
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
});
