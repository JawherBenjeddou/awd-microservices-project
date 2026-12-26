import { Component, OnInit, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './core/auth.service';
import { ProfileStore } from './core/profile.store';
import { OnboardingComponent } from './pages/onboarding.component';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, OnboardingComponent],
  template: `
    <header class="topbar">
      <a routerLink="/" class="brand">
        <span class="brand-mark">AW</span>
        <span>AutoWorld <small>Profils &amp; pros</small></span>
      </a>
      @if (store.profile()) {
        <nav>
          <a routerLink="/" routerLinkActive="active" [routerLinkActiveOptions]="{ exact: true }">Accueil</a>
          <a routerLink="/vehicules" routerLinkActive="active">Mes véhicules</a>
          <a routerLink="/recherche" routerLinkActive="active">Trouver un pro</a>
          <a routerLink="/espace-pro" routerLinkActive="active">Espace pro</a>
          @if (auth.isAdmin()) {
            <a routerLink="/admin" routerLinkActive="active">Admin</a>
          }
        </nav>
      }
      <div class="user">
        <a routerLink="/profil" class="user-name">{{ auth.fullName() }}</a>
        @for (r of visibleRoles(); track r) {
          <span class="role">{{ r }}</span>
        }
        <button class="btn ghost small" (click)="auth.logout()">Déconnexion</button>
      </div>
    </header>

    <main class="container">
      @if (!store.loaded()) {
        <p class="muted">Chargement…</p>
      } @else if (store.error()) {
        <div class="alert error">{{ store.error() }}</div>
      } @else if (!store.profile()) {
        <app-onboarding />
      } @else {
        <router-outlet />
      }
    </main>

    <footer class="footer">AutoWorld · MS5 Profils &amp; professionnels · AWD 2026-2027</footer>
  `,
})
export class App implements OnInit {
  protected readonly auth = inject(AuthService);
  protected readonly store = inject(ProfileStore);

  ngOnInit(): void {
    this.store.load();
  }

  protected visibleRoles(): string[] {
    return this.auth.roles().filter((r) => ['USER', 'PRO', 'ADMIN'].includes(r));
  }
}
