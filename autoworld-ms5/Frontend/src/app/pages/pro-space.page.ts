import { ChangeDetectorRef, Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { ApiService } from '../core/api.service';
import { errorMessage } from '../core/errors';
import {
  DAYS, DOCUMENT_LABELS, DOCUMENT_OPTIONS, DayOfWeek, Horaire, Pro, ProRequest, PromotionRequest,
  STATUT_LABELS, TYPE_PRO_LABELS, TYPE_PRO_OPTIONS, TypeDocument,
} from '../core/models';
import { ProfileStore } from '../core/profile.store';

interface DayRow { jour: DayOfWeek; label: string; open: boolean; ouverture: string; fermeture: string; }

@Component({
  selector: 'app-pro-space',
  imports: [FormsModule, DatePipe],
  template: `
    @if (loading()) {
      <p class="muted">Chargement…</p>
    } @else if (!pro() || editing()) {
      <!-- ===== Create / edit pro profile ===== -->
      <section class="card narrow">
        <h1>{{ pro() ? 'Modifier mon profil professionnel' : 'Devenir professionnel vérifié' }}</h1>
        @if (!pro()) {
          <p class="muted">Concessionnaires, agences de location, garages et vendeurs de pièces partagent le même profil,
            vérifié par un administrateur à partir de vos justificatifs.</p>
        }
        <form (ngSubmit)="saveProfile()" #f="ngForm" class="form">
          <label>Raison sociale * <input name="raisonSociale" [(ngModel)]="form.raisonSociale" required maxlength="150" /></label>
          <label>Type d'activité *
            <select name="type" [(ngModel)]="form.type" required>
              @for (o of typeOptions; track o.value) { <option [value]="o.value">{{ o.label }}</option> }
            </select>
          </label>
          <label>Description <textarea name="description" [(ngModel)]="form.description" rows="3" maxlength="1000"></textarea></label>
          <div class="row">
            <label>Adresse <input name="adresse" [(ngModel)]="form.adresse" maxlength="255" /></label>
            <label>Ville * <input name="ville" [(ngModel)]="form.ville" required maxlength="80" /></label>
          </div>
          <label>Téléphone <input name="telephone" [(ngModel)]="form.telephone" maxlength="30" /></label>
          <div class="row">
            <label>Latitude <input name="latitude" type="number" step="any" [(ngModel)]="form.latitude" min="-90" max="90" /></label>
            <label>Longitude <input name="longitude" type="number" step="any" [(ngModel)]="form.longitude" min="-180" max="180" /></label>
          </div>
          <button type="button" class="btn ghost small" (click)="useMyPosition()">📍 Utiliser ma position actuelle</button>
          <p class="muted small">La position sert à la recherche « pros à proximité » (PostGIS).</p>
          @if (error()) { <div class="alert error">{{ error() }}</div> }
          <div class="actions">
            <button class="btn primary" [disabled]="f.invalid || saving()">{{ pro() ? 'Enregistrer' : 'Créer mon profil pro' }}</button>
            @if (pro()) { <button type="button" class="btn ghost" (click)="editing.set(false)">Annuler</button> }
          </div>
        </form>
      </section>
    } @else {
      @let p = pro()!;
      <!-- ===== Pro dashboard ===== -->
      <section class="hero">
        <div>
          <h1>{{ p.raisonSociale }}</h1>
          <p class="muted">{{ typeLabels[p.type] }} · {{ p.ville }} · ★ {{ p.noteMoyenne.toFixed(1) }} ({{ p.nombreAvis }} avis)</p>
        </div>
        <div class="hero-side">
          <span class="status big" [attr.data-s]="p.statut">{{ statutLabels[p.statut] }}</span>
          <button class="btn ghost small" (click)="startEdit()">Modifier</button>
        </div>
      </section>

      @switch (p.statut) {
        @case ('EN_ATTENTE') { <div class="alert info">Votre profil est en cours de vérification.
          @if (p.documents.length === 0) { <strong>Déposez au moins un justificatif</strong> pour que l'administrateur puisse le valider. } </div> }
        @case ('REJETE') { <div class="alert error">Profil rejeté : {{ p.motifDecision }}. Déposez un nouveau justificatif pour repasser en vérification.</div> }
        @case ('SUSPENDU') { <div class="alert error">Profil suspendu : {{ p.motifDecision }}</div> }
        @case ('VERIFIE') { <div class="alert success">Profil vérifié ✔ — visible dans la recherche et reconnu par les services Vente et Location.</div> }
      }
      @if (message()) { <div class="alert success">{{ message() }}</div> }
      @if (error()) { <div class="alert error">{{ error() }}</div> }

      <div class="grid two">
        <!-- Documents -->
        <section class="card">
          <h2>Justificatifs</h2>
          @if (p.documents.length === 0) { <p class="muted">Aucun document déposé.</p> }
          <ul class="list">
            @for (d of p.documents; track d.id) {
              <li>
                <div><strong>{{ docLabels[d.type] }}</strong><br /><span class="muted small">{{ d.nomFichier }} · {{ d.dateDepot | date: 'dd/MM/yyyy HH:mm' }}</span></div>
                <button class="btn ghost small" (click)="openDocument(d.fichierUrl)">Voir</button>
              </li>
            }
          </ul>
          <form class="form inline-upload" (ngSubmit)="upload()">
            <select name="docType" [(ngModel)]="docType">
              @for (o of docOptions; track o.value) { <option [value]="o.value">{{ o.label }}</option> }
            </select>
            <input type="file" accept=".pdf,.jpg,.jpeg,.png" (change)="onFile($event)" />
            <button class="btn primary small" [disabled]="!file || uploading()">{{ uploading() ? 'Envoi…' : 'Déposer' }}</button>
          </form>
          <p class="muted small">PDF, JPEG ou PNG · 10 Mo max</p>
        </section>

        <!-- Opening hours -->
        <section class="card">
          <h2>Horaires d'ouverture</h2>
          <table class="hours">
            @for (d of days; track d.jour) {
              <tr>
                <td><label class="check"><input type="checkbox" [(ngModel)]="d.open" [name]="'open-' + d.jour" /> {{ d.label }}</label></td>
                <td><input type="time" [(ngModel)]="d.ouverture" [name]="'o-' + d.jour" [disabled]="!d.open" /></td>
                <td><input type="time" [(ngModel)]="d.fermeture" [name]="'f-' + d.jour" [disabled]="!d.open" /></td>
              </tr>
            }
          </table>
          <button class="btn primary small" (click)="saveHours()">Enregistrer les horaires</button>
        </section>
      </div>

      <!-- Promotions -->
      <section class="card">
        <h2>Promotions</h2>
        <form class="form" (ngSubmit)="addPromo()" #pf="ngForm">
          <div class="row">
            <label>Titre * <input name="titre" [(ngModel)]="promo.titre" required maxlength="120" placeholder="-20% sur la vidange" /></label>
            <label>Remise (%) <input name="pourcentageRemise" type="number" min="1" max="100" [(ngModel)]="promo.pourcentageRemise" /></label>
          </div>
          <div class="row">
            <label>Début * <input name="debut" type="date" [(ngModel)]="promo.debut" required /></label>
            <label>Fin * <input name="fin" type="date" [(ngModel)]="promo.fin" required /></label>
          </div>
          <label>Description <input name="description" [(ngModel)]="promo.description" maxlength="500" /></label>
          <button class="btn primary small" [disabled]="pf.invalid">Publier</button>
        </form>
        <ul class="list">
          @for (pr of p.promotions; track pr.id) {
            <li>
              <div>
                <strong>{{ pr.titre }}</strong> @if (pr.pourcentageRemise) { <span class="pill">-{{ pr.pourcentageRemise }}%</span> }
                @if (pr.enCours) { <span class="pill ok">En cours</span> } @else if (!pr.active) { <span class="pill off">Désactivée</span> }
                <br /><span class="muted small">{{ pr.debut | date: 'dd/MM/yyyy' }} → {{ pr.fin | date: 'dd/MM/yyyy' }} · {{ pr.description }}</span>
              </div>
              <div class="actions">
                <button class="btn ghost small" (click)="togglePromo(pr.id)">{{ pr.active ? 'Désactiver' : 'Activer' }}</button>
                <button class="btn danger small" (click)="deletePromo(pr.id)">Supprimer</button>
              </div>
            </li>
          } @empty {
            <li class="muted">Aucune promotion.</li>
          }
        </ul>
      </section>
    }
  `,
})
export class ProSpacePage implements OnInit {
  private readonly api = inject(ApiService);
  private readonly store = inject(ProfileStore);
  private readonly cdr = inject(ChangeDetectorRef);

  protected readonly pro = signal<Pro | null>(null);
  protected readonly loading = signal(true);
  protected readonly editing = signal(false);
  protected readonly saving = signal(false);
  protected readonly uploading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly message = signal<string | null>(null);

  protected readonly typeOptions = TYPE_PRO_OPTIONS;
  protected readonly docOptions = DOCUMENT_OPTIONS;
  protected readonly typeLabels = TYPE_PRO_LABELS;
  protected readonly statutLabels = STATUT_LABELS;
  protected readonly docLabels = DOCUMENT_LABELS;

  protected form: ProRequest = { raisonSociale: '', type: 'GARAGE', description: '', adresse: '', ville: '', telephone: '', latitude: null, longitude: null };
  protected docType: TypeDocument = 'REGISTRE_COMMERCE';
  protected file: File | null = null;
  protected promo: PromotionRequest = { titre: '', description: '', pourcentageRemise: null, debut: '', fin: '' };
  protected days: DayRow[] = DAYS.map((d) => ({ jour: d.value, label: d.label, open: false, ouverture: '08:00', fermeture: '18:00' }));

  ngOnInit(): void {
    this.api.myPro().subscribe({
      next: (p) => this.setPro(p),
      error: (e: HttpErrorResponse) => {
        if (e.status !== 404) this.error.set(errorMessage(e));
        this.form.ville = this.store.profile()?.ville ?? '';
        this.loading.set(false);
      },
    });
  }

  private setPro(p: Pro): void {
    this.pro.set(p);
    this.loading.set(false);
    this.days = DAYS.map((d) => {
      const h = p.horaires.find((x) => x.jour === d.value);
      return { jour: d.value, label: d.label, open: !!h, ouverture: h?.ouverture.slice(0, 5) ?? '08:00', fermeture: h?.fermeture.slice(0, 5) ?? '18:00' };
    });
  }

  private flash(msg: string): void {
    this.message.set(msg);
    this.error.set(null);
    setTimeout(() => this.message.set(null), 3000);
  }

  private fail(e: unknown): void {
    this.error.set(errorMessage(e));
    this.message.set(null);
  }

  startEdit(): void {
    const p = this.pro()!;
    this.form = { raisonSociale: p.raisonSociale, type: p.type, description: p.description ?? '', adresse: p.adresse ?? '',
      ville: p.ville, telephone: p.telephone ?? '', latitude: p.latitude ?? null, longitude: p.longitude ?? null };
    this.error.set(null);
    this.editing.set(true);
  }

  useMyPosition(): void {
    navigator.geolocation?.getCurrentPosition(
      (pos) => {
        this.form = { ...this.form, latitude: +pos.coords.latitude.toFixed(6), longitude: +pos.coords.longitude.toFixed(6) };
        this.cdr.markForCheck(); // browser callback: tell zoneless Angular to refresh
      },
      () => this.error.set('Position indisponible'),
    );
  }

  saveProfile(): void {
    this.saving.set(true);
    this.error.set(null);
    const current = this.pro();
    const call = current ? this.api.updatePro(current.id, this.form) : this.api.createPro(this.form);
    call.subscribe({
      next: (p) => {
        this.setPro(p);
        this.editing.set(false);
        this.saving.set(false);
        this.store.load(); // typeCompte / profilProId changed
        this.flash(current ? 'Profil professionnel mis à jour' : 'Profil créé — déposez vos justificatifs');
      },
      error: (e) => {
        this.fail(e);
        this.saving.set(false);
      },
    });
  }

  onFile(ev: Event): void {
    this.file = (ev.target as HTMLInputElement).files?.[0] ?? null;
  }

  upload(): void {
    const p = this.pro();
    if (!p || !this.file) return;
    this.uploading.set(true);
    this.api.uploadDocument(p.id, this.docType, this.file).subscribe({
      next: () => {
        this.uploading.set(false);
        this.file = null;
        this.reloadPro('Justificatif déposé');
      },
      error: (e) => {
        this.uploading.set(false);
        this.fail(e);
      },
    });
  }

  openDocument(url: string): void {
    this.api.downloadDocument(url).subscribe({
      next: (blob) => window.open(URL.createObjectURL(blob), '_blank'),
      error: (e) => this.fail(e),
    });
  }

  saveHours(): void {
    const hours: Horaire[] = this.days.filter((d) => d.open).map((d) => ({ jour: d.jour, ouverture: d.ouverture, fermeture: d.fermeture }));
    this.api.setHours(this.pro()!.id, hours).subscribe({
      next: (p) => {
        this.setPro(p);
        this.flash('Horaires enregistrés');
      },
      error: (e) => this.fail(e),
    });
  }

  addPromo(): void {
    this.api.addPromotion(this.pro()!.id, this.promo).subscribe({
      next: () => {
        this.promo = { titre: '', description: '', pourcentageRemise: null, debut: '', fin: '' };
        this.reloadPro('Promotion publiée');
      },
      error: (e) => this.fail(e),
    });
  }

  togglePromo(id: number): void {
    this.api.togglePromotion(this.pro()!.id, id).subscribe({ next: () => this.reloadPro(), error: (e) => this.fail(e) });
  }

  deletePromo(id: number): void {
    if (!confirm('Supprimer cette promotion ?')) return;
    this.api.deletePromotion(this.pro()!.id, id).subscribe({ next: () => this.reloadPro('Promotion supprimée'), error: (e) => this.fail(e) });
  }

  private reloadPro(msg?: string): void {
    this.api.myPro().subscribe({
      next: (p) => {
        this.setPro(p);
        if (msg) this.flash(msg);
      },
      error: (e) => this.fail(e),
    });
  }
}
