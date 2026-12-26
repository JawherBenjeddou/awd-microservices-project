import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api.service';
import { AuthService } from '../core/auth.service';
import { Pro, STATUT_LABELS, TYPE_PRO_LABELS } from '../core/models';
import { ProfileStore } from '../core/profile.store';

@Component({
  selector: 'app-home',
  imports: [RouterLink],
  template: `
    @if (store.profile(); as p) {
      <section class="hero">
        <div>
          <h1>Bonjour {{ p.prenom }} 👋</h1>
          <p class="muted">Acheter, louer, réparer, équiper : un seul compte AutoWorld.</p>
        </div>
        <span class="badge" [class.pro]="p.typeCompte === 'PROFESSIONNEL'">
          {{ p.typeCompte === 'PROFESSIONNEL' ? 'Compte professionnel' : 'Compte particulier' }}
        </span>
      </section>

      <div class="grid three">
        <a class="card tile" routerLink="/vehicules">
          <span class="tile-num">{{ vehicleCount() ?? '–' }}</span>
          <span class="tile-label">Mes véhicules</span>
          <span class="muted small">Immatriculation, VIN, kilométrage</span>
        </a>
        <a class="card tile" routerLink="/recherche">
          <span class="tile-num">🔎</span>
          <span class="tile-label">Trouver un professionnel</span>
          <span class="muted small">Par type, ville ou à proximité</span>
        </a>
        <a class="card tile" routerLink="/espace-pro">
          @if (pro(); as pr) {
            <span class="status" [attr.data-s]="pr.statut">{{ statutLabels[pr.statut] }}</span>
            <span class="tile-label">{{ pr.raisonSociale }}</span>
            <span class="muted small">{{ typeLabels[pr.type] }}</span>
          } @else {
            <span class="tile-num">🏢</span>
            <span class="tile-label">Espace pro</span>
            <span class="muted small">Créer mon profil professionnel</span>
          }
        </a>
      </div>

      @if (auth.isAdmin()) {
        <a class="card admin-cta" routerLink="/admin">
          <strong>Administration</strong> · vérifier les professionnels en attente →
        </a>
      }

      <section class="card">
        <h2>Mon profil</h2>
        <dl class="kv">
          <dt>Nom</dt><dd>{{ p.prenom }} {{ p.nom }}</dd>
          <dt>Email</dt><dd>{{ p.email }}</dd>
          <dt>Ville</dt><dd>{{ p.ville || '—' }}</dd>
          <dt>Téléphone</dt><dd>{{ p.telephone || '—' }}</dd>
          <dt>Identifiant Keycloak</dt><dd class="mono">{{ p.keycloakId }}</dd>
        </dl>
        <a class="btn ghost" routerLink="/profil">Modifier</a>
      </section>
    }
  `,
})
export class HomePage implements OnInit {
  protected readonly store = inject(ProfileStore);
  protected readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);

  protected readonly vehicleCount = signal<number | null>(null);
  protected readonly pro = signal<Pro | null>(null);
  protected readonly typeLabels = TYPE_PRO_LABELS;
  protected readonly statutLabels = STATUT_LABELS;

  ngOnInit(): void {
    this.api.myVehicles().subscribe({ next: (v) => this.vehicleCount.set(v.length) });
    if (this.store.profile()?.profilProId) {
      this.api.myPro().subscribe({ next: (p) => this.pro.set(p) });
    }
  }
}
