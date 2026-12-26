import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../core/api.service';
import { AuthService } from '../core/auth.service';
import { errorMessage } from '../core/errors';
import { ProfileStore } from '../core/profile.store';

@Component({
  selector: 'app-profile',
  imports: [FormsModule],
  template: `
    <section class="card narrow">
      <h1>Mon profil</h1>
      <p class="muted small">Identifiant, mot de passe et rôles sont gérés par Keycloak :
        <a [href]="auth.accountUrl()" target="_blank" rel="noopener">gérer mon compte</a>.</p>
      <form (ngSubmit)="save()" #f="ngForm" class="form">
        <div class="row">
          <label>Prénom <input name="prenom" [(ngModel)]="model.prenom" required maxlength="80" /></label>
          <label>Nom <input name="nom" [(ngModel)]="model.nom" required maxlength="80" /></label>
        </div>
        <label>Email <input [value]="store.profile()?.email" disabled /></label>
        <div class="row">
          <label>Ville <input name="ville" [(ngModel)]="model.ville" maxlength="80" /></label>
          <label>Téléphone <input name="telephone" [(ngModel)]="model.telephone" maxlength="30" /></label>
        </div>
        @if (message()) { <div class="alert success">{{ message() }}</div> }
        @if (error()) { <div class="alert error">{{ error() }}</div> }
        <button class="btn primary" [disabled]="f.invalid || saving()">Enregistrer</button>
      </form>
    </section>
  `,
})
export class ProfilePage {
  protected readonly store = inject(ProfileStore);
  protected readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);

  protected readonly saving = signal(false);
  protected readonly message = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);

  protected model = {
    nom: this.store.profile()?.nom ?? '',
    prenom: this.store.profile()?.prenom ?? '',
    ville: this.store.profile()?.ville ?? '',
    telephone: this.store.profile()?.telephone ?? '',
  };

  save(): void {
    this.saving.set(true);
    this.message.set(null);
    this.error.set(null);
    this.api.updateMyProfile(this.model).subscribe({
      next: (p) => {
        this.store.set(p);
        this.message.set('Profil mis à jour');
        this.saving.set(false);
      },
      error: (e) => {
        this.error.set(errorMessage(e));
        this.saving.set(false);
      },
    });
  }
}
