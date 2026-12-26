import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../core/api.service';
import { AuthService } from '../core/auth.service';
import { errorMessage } from '../core/errors';
import { CreateProfileRequest } from '../core/models';
import { ProfileStore } from '../core/profile.store';

/** First login: the Keycloak account exists, the MS5 business profile does not yet. */
@Component({
  selector: 'app-onboarding',
  imports: [FormsModule],
  template: `
    <section class="card narrow">
      <h1>Bienvenue sur AutoWorld</h1>
      <p class="muted">Votre compte est créé. Complétez votre profil pour accéder à vos véhicules et aux professionnels.</p>

      <form (ngSubmit)="submit()" #f="ngForm" class="form">
        <div class="row">
          <label>Prénom <input name="prenom" [(ngModel)]="model.prenom" required maxlength="80" /></label>
          <label>Nom <input name="nom" [(ngModel)]="model.nom" required maxlength="80" /></label>
        </div>
        <label>Email <input name="email" type="email" [(ngModel)]="model.email" required /></label>
        <div class="row">
          <label>Ville <input name="ville" [(ngModel)]="model.ville" maxlength="80" /></label>
          <label>Téléphone <input name="telephone" [(ngModel)]="model.telephone" maxlength="30" /></label>
        </div>
        <fieldset class="choice">
          <legend>Type de compte</legend>
          <label><input type="radio" name="typeCompte" value="PARTICULIER" [(ngModel)]="model.typeCompte" /> Particulier</label>
          <label><input type="radio" name="typeCompte" value="PROFESSIONNEL" [(ngModel)]="model.typeCompte" /> Professionnel
            <small class="muted">(concessionnaire, agence, garage, pièces)</small></label>
        </fieldset>
        @if (error()) { <div class="alert error">{{ error() }}</div> }
        <button class="btn primary" [disabled]="f.invalid || saving()">{{ saving() ? 'Création…' : 'Créer mon profil' }}</button>
      </form>
    </section>
  `,
})
export class OnboardingComponent {
  private readonly api = inject(ApiService);
  private readonly auth = inject(AuthService);
  private readonly store = inject(ProfileStore);

  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);

  protected model: CreateProfileRequest = {
    prenom: this.auth.givenName,
    nom: this.auth.familyName,
    email: this.auth.email,
    ville: '',
    telephone: '',
    typeCompte: this.auth.isPro() ? 'PROFESSIONNEL' : 'PARTICULIER',
  };

  submit(): void {
    this.saving.set(true);
    this.error.set(null);
    this.api.createProfile(this.model).subscribe({
      next: (p) => this.store.set(p),
      error: (e) => {
        this.error.set(errorMessage(e));
        this.saving.set(false);
      },
    });
  }
}
