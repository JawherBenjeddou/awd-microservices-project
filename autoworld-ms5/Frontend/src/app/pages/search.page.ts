import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api.service';
import { errorMessage } from '../core/errors';
import { ProSummary, SearchParams, TYPE_PRO_LABELS, TYPE_PRO_OPTIONS } from '../core/models';

@Component({
  selector: 'app-search',
  imports: [FormsModule, RouterLink],
  template: `
    <h1>Trouver un professionnel vérifié</h1>

    <section class="card">
      <form class="form search-form" (ngSubmit)="search()">
        <label>Type
          <select name="type" [(ngModel)]="params.type">
            <option value="">Tous</option>
            @for (o of typeOptions; track o.value) { <option [value]="o.value">{{ o.label }}</option> }
          </select>
        </label>
        <label>Ville <input name="ville" [(ngModel)]="params.ville" placeholder="Tunis, Sousse…" /></label>
        <label class="check near">
          <input type="checkbox" name="near" [(ngModel)]="near" (change)="onNearToggle()" /> À proximité
        </label>
        @if (near) {
          <label>Rayon
            <select name="radius" [(ngModel)]="params.radiusKm">
              <option [ngValue]="5">5 km</option>
              <option [ngValue]="10">10 km</option>
              <option [ngValue]="20">20 km</option>
              <option [ngValue]="50">50 km</option>
              <option [ngValue]="100">100 km</option>
            </select>
          </label>
        }
        <button class="btn primary" [disabled]="loading() || (near && params.lat == null)">Rechercher</button>
      </form>
      @if (near) {
        <p class="muted small">
          @if (params.lat != null) { Position : {{ params.lat }}, {{ params.lng }} }
          @else if (locating()) { Localisation en cours… }
          @else { Position indisponible — autorisez la géolocalisation. }
        </p>
      }
    </section>

    @if (error()) { <div class="alert error">{{ error() }}</div> }

    @if (loading()) {
      <p class="muted">Recherche…</p>
    } @else if (searched() && results().length === 0) {
      <div class="card empty">Aucun professionnel vérifié ne correspond à ces critères.</div>
    } @else {
      <div class="grid two">
        @for (r of results(); track r.id) {
          <a class="card result" [routerLink]="['/pros', r.id]">
            <div class="result-head">
              <h3>{{ r.raisonSociale }}</h3>
              <span class="status" data-s="VERIFIE">✔ Vérifié</span>
            </div>
            <p class="muted">{{ typeLabels[r.type] }} · {{ r.ville }}</p>
            <p class="small">{{ r.adresse }}</p>
            <div class="result-foot">
              <span>★ {{ r.noteMoyenne.toFixed(1) }} <span class="muted small">({{ r.nombreAvis }})</span></span>
              @if (r.distanceKm != null) { <span class="pill">{{ r.distanceKm }} km</span> }
            </div>
          </a>
        }
      </div>
    }
  `,
})
export class SearchPage implements OnInit {
  private readonly api = inject(ApiService);

  protected readonly results = signal<ProSummary[]>([]);
  protected readonly loading = signal(false);
  protected readonly searched = signal(false);
  protected readonly locating = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly typeOptions = TYPE_PRO_OPTIONS;
  protected readonly typeLabels = TYPE_PRO_LABELS;
  protected params: SearchParams = { type: '', ville: '', lat: null, lng: null, radiusKm: 20 };
  protected near = false;

  ngOnInit(): void {
    this.search();
  }

  onNearToggle(): void {
    if (!this.near) {
      this.params.lat = null;
      this.params.lng = null;
      return;
    }
    if (!navigator.geolocation) {
      this.error.set('Géolocalisation non supportée par ce navigateur');
      return;
    }
    this.locating.set(true);
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        this.params.lat = +pos.coords.latitude.toFixed(6);
        this.params.lng = +pos.coords.longitude.toFixed(6);
        this.locating.set(false);
        this.search();
      },
      () => {
        this.locating.set(false);
        this.error.set('Position refusée ou indisponible');
      },
    );
  }

  search(): void {
    this.loading.set(true);
    this.error.set(null);
    this.api.searchPros(this.params).subscribe({
      next: (r) => {
        this.results.set(r);
        this.loading.set(false);
        this.searched.set(true);
      },
      error: (e) => {
        this.error.set(errorMessage(e));
        this.loading.set(false);
      },
    });
  }
}
