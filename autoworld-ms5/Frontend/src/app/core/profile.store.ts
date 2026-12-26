import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { ApiService } from './api.service';
import { Profile } from './models';

/** Current user's MS5 profile, shared by every page. null = not created yet. */
@Injectable({ providedIn: 'root' })
export class ProfileStore {
  private readonly api = inject(ApiService);

  readonly profile = signal<Profile | null>(null);
  readonly loaded = signal(false);
  readonly error = signal<string | null>(null);

  load(): void {
    this.api.myProfile().subscribe({
      next: (p) => {
        this.profile.set(p);
        this.error.set(null);
        this.loaded.set(true);
      },
      error: (e: HttpErrorResponse) => {
        this.profile.set(null);
        this.error.set(e.status === 404 ? null : `Impossible de charger le profil (HTTP ${e.status})`);
        this.loaded.set(true);
      },
    });
  }

  set(p: Profile): void {
    this.profile.set(p);
  }
}
