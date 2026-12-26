import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../core/api.service';
import { errorMessage } from '../core/errors';
import { Vehicle, VehicleRequest } from '../core/models';

const EMPTY: VehicleRequest = { immatriculation: '', vin: '', marque: '', modele: '', annee: null, kilometrage: null };

@Component({
  selector: 'app-vehicles',
  imports: [FormsModule],
  template: `
    <div class="page-head">
      <h1>Mes véhicules</h1>
      @if (!formOpen()) {
        <button class="btn primary" (click)="openNew()">+ Ajouter un véhicule</button>
      }
    </div>

    @if (formOpen()) {
      <section class="card">
        <h2>{{ editingId() ? 'Modifier le véhicule' : 'Nouveau véhicule' }}</h2>
        <form (ngSubmit)="save()" #f="ngForm" class="form">
          <div class="row">
            <label>Immatriculation * <input name="immatriculation" [(ngModel)]="model.immatriculation" required maxlength="20" placeholder="123 TU 4567" /></label>
            <label>VIN <input name="vin" [(ngModel)]="model.vin" maxlength="17" pattern="[A-HJ-NPR-Za-hj-npr-z0-9]{17}" placeholder="17 caractères" /></label>
          </div>
          <div class="row">
            <label>Marque * <input name="marque" [(ngModel)]="model.marque" required maxlength="60" /></label>
            <label>Modèle * <input name="modele" [(ngModel)]="model.modele" required maxlength="60" /></label>
          </div>
          <div class="row">
            <label>Année <input name="annee" type="number" [(ngModel)]="model.annee" min="1950" max="2100" /></label>
            <label>Kilométrage <input name="kilometrage" type="number" [(ngModel)]="model.kilometrage" min="0" /></label>
          </div>
          @if (error()) { <div class="alert error">{{ error() }}</div> }
          <div class="actions">
            <button class="btn primary" [disabled]="f.invalid || saving()">Enregistrer</button>
            <button type="button" class="btn ghost" (click)="closeForm()">Annuler</button>
          </div>
        </form>
      </section>
    }

    @if (loading()) {
      <p class="muted">Chargement…</p>
    } @else if (vehicles().length === 0) {
      <div class="card empty">Aucun véhicule enregistré. Ajoutez-en un pour le retrouver chez les garages AutoWorld.</div>
    } @else {
      <div class="grid two">
        @for (v of vehicles(); track v.id) {
          <article class="card vehicle">
            <div class="plate">{{ v.immatriculation }}</div>
            <h3>{{ v.marque }} {{ v.modele }} @if (v.annee) { <small class="muted">· {{ v.annee }}</small> }</h3>
            <dl class="kv compact">
              <dt>VIN</dt><dd class="mono">{{ v.vin || '—' }}</dd>
              <dt>Kilométrage</dt><dd>{{ v.kilometrage != null ? (v.kilometrage + ' km') : '—' }}</dd>
              <dt>ID (MS3)</dt><dd class="mono">#{{ v.id }}</dd>
            </dl>
            <div class="actions">
              <button class="btn ghost small" (click)="edit(v)">Modifier</button>
              <button class="btn danger small" (click)="remove(v)">Supprimer</button>
            </div>
          </article>
        }
      </div>
    }
  `,
})
export class VehiclesPage implements OnInit {
  private readonly api = inject(ApiService);

  protected readonly vehicles = signal<Vehicle[]>([]);
  protected readonly loading = signal(true);
  protected readonly formOpen = signal(false);
  protected readonly editingId = signal<number | null>(null);
  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);
  protected model: VehicleRequest = { ...EMPTY };

  ngOnInit(): void {
    this.reload();
  }

  reload(): void {
    this.api.myVehicles().subscribe({
      next: (v) => {
        this.vehicles.set(v);
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(errorMessage(e));
        this.loading.set(false);
      },
    });
  }

  openNew(): void {
    this.model = { ...EMPTY };
    this.editingId.set(null);
    this.error.set(null);
    this.formOpen.set(true);
  }

  edit(v: Vehicle): void {
    this.model = { immatriculation: v.immatriculation, vin: v.vin ?? '', marque: v.marque, modele: v.modele, annee: v.annee, kilometrage: v.kilometrage };
    this.editingId.set(v.id);
    this.error.set(null);
    this.formOpen.set(true);
  }

  closeForm(): void {
    this.formOpen.set(false);
  }

  save(): void {
    this.saving.set(true);
    this.error.set(null);
    const body: VehicleRequest = { ...this.model, vin: this.model.vin ? this.model.vin.toUpperCase() : null };
    const id = this.editingId();
    const call = id ? this.api.updateVehicle(id, body) : this.api.addVehicle(body);
    call.subscribe({
      next: () => {
        this.saving.set(false);
        this.formOpen.set(false);
        this.reload();
      },
      error: (e) => {
        this.error.set(errorMessage(e));
        this.saving.set(false);
      },
    });
  }

  remove(v: Vehicle): void {
    if (!confirm(`Supprimer ${v.marque} ${v.modele} (${v.immatriculation}) ?`)) return;
    this.api.deleteVehicle(v.id).subscribe({
      next: () => this.vehicles.update((list) => list.filter((x) => x.id !== v.id)),
      error: (e) => this.error.set(errorMessage(e)),
    });
  }
}
