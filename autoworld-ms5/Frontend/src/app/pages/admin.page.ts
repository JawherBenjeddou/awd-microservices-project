import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../core/api.service';
import { errorMessage } from '../core/errors';
import { DOCUMENT_LABELS, Pro, StatutVerification, TYPE_PRO_LABELS } from '../core/models';

/** Admin: verify pros (PUT /api/pros/{id}/verification → publishes ProfessionalVerified). */
@Component({
  selector: 'app-admin',
  imports: [FormsModule, DatePipe],
  template: `
    <div class="page-head">
      <h1>Vérification des professionnels</h1>
      <button class="btn ghost" (click)="load()">Actualiser</button>
    </div>
    @if (message()) { <div class="alert success">{{ message() }}</div> }
    @if (error()) { <div class="alert error">{{ error() }}</div> }

    @if (loading()) {
      <p class="muted">Chargement…</p>
    } @else if (pending().length === 0) {
      <div class="card empty">Aucun professionnel en attente 🎉</div>
    } @else {
      @for (p of pending(); track p.id) {
        <article class="card admin-item">
          <div class="result-head">
            <div>
              <h3>{{ p.raisonSociale }}</h3>
              <p class="muted">{{ typeLabels[p.type] }} · {{ p.ville }} · demandé le {{ p.createdAt | date: 'dd/MM/yyyy' }}</p>
            </div>
            <span class="status" data-s="EN_ATTENTE">En attente</span>
          </div>
          @if (p.description) { <p class="small">{{ p.description }}</p> }

          <h4>Justificatifs ({{ p.documents.length }})</h4>
          @if (p.documents.length === 0) { <p class="muted small">Aucun document : la vérification sera refusée par le service.</p> }
          <ul class="list">
            @for (d of p.documents; track d.id) {
              <li>
                <span><strong>{{ docLabels[d.type] }}</strong> · <span class="muted small">{{ d.nomFichier }}</span></span>
                <button class="btn ghost small" (click)="openDocument(d.fichierUrl)">Ouvrir</button>
              </li>
            }
          </ul>

          <div class="decision">
            <input [(ngModel)]="motifs[p.id]" [name]="'motif-' + p.id" placeholder="Motif (obligatoire pour un rejet)" />
            <button class="btn success" [disabled]="p.documents.length === 0" (click)="decide(p, 'VERIFIE')">✔ Vérifier</button>
            <button class="btn danger" (click)="decide(p, 'REJETE')">✖ Rejeter</button>
          </div>
        </article>
      }
    }

    <section class="card">
      <h2>Suspendre / réactiver un pro</h2>
      <p class="muted small">Par identifiant de profil pro (VERIFIE → SUSPENDU, SUSPENDU → VERIFIE).</p>
      <div class="decision">
        <input type="number" [(ngModel)]="manualId" name="manualId" placeholder="ID pro" />
        <input [(ngModel)]="manualMotif" name="manualMotif" placeholder="Motif (obligatoire pour suspendre)" />
        <button class="btn danger" [disabled]="!manualId" (click)="decideById('SUSPENDU')">Suspendre</button>
        <button class="btn success" [disabled]="!manualId" (click)="decideById('VERIFIE')">Réactiver</button>
      </div>
    </section>
  `,
})
export class AdminPage implements OnInit {
  private readonly api = inject(ApiService);

  protected readonly pending = signal<Pro[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);
  protected readonly message = signal<string | null>(null);
  protected readonly typeLabels = TYPE_PRO_LABELS;
  protected readonly docLabels = DOCUMENT_LABELS;
  protected motifs: Record<number, string> = {};
  protected manualId: number | null = null;
  protected manualMotif = '';

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.api.pendingPros().subscribe({
      next: (list) => {
        this.pending.set(list);
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(errorMessage(e));
        this.loading.set(false);
      },
    });
  }

  decide(p: Pro, statut: StatutVerification): void {
    this.send(p.id, statut, this.motifs[p.id], () => this.pending.update((l) => l.filter((x) => x.id !== p.id)));
  }

  decideById(statut: StatutVerification): void {
    if (this.manualId) this.send(this.manualId, statut, this.manualMotif, () => this.load());
  }

  private send(id: number, statut: StatutVerification, motif: string | undefined, after: () => void): void {
    this.error.set(null);
    this.api.decide(id, statut, motif || undefined).subscribe({
      next: (p) => {
        this.message.set(`${p.raisonSociale} → ${statut}`);
        after();
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  openDocument(url: string): void {
    this.api.downloadDocument(url).subscribe({
      next: (blob) => window.open(URL.createObjectURL(blob), '_blank'),
      error: (e) => this.error.set(errorMessage(e)),
    });
  }
}
