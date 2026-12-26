import { Injectable, computed, signal } from '@angular/core';
import Keycloak from 'keycloak-js';
import { environment } from '../../environments/environment';

/** Thin wrapper around keycloak-js (OIDC Authorization Code + PKCE). */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly keycloak = new Keycloak({
    url: environment.keycloak.url,
    realm: environment.keycloak.realm,
    clientId: environment.keycloak.clientId,
  });

  readonly authenticated = signal(false);
  readonly roles = signal<string[]>([]);
  readonly username = signal('');
  readonly fullName = signal('');

  readonly isAdmin = computed(() => this.roles().includes('ADMIN'));
  readonly isPro = computed(() => this.roles().includes('PRO'));

  async init(): Promise<void> {
    const ok = await this.keycloak.init({
      onLoad: 'login-required',
      pkceMethod: 'S256',
      checkLoginIframe: false,
    });
    this.authenticated.set(ok);
    this.refreshClaims();
    this.keycloak.onAuthRefreshSuccess = () => this.refreshClaims();
    this.keycloak.onTokenExpired = () => this.keycloak.updateToken(30).catch(() => this.login());
  }

  /** Returns a valid access token (refreshed if it expires within 30 s). */
  async getToken(): Promise<string | undefined> {
    if (!this.keycloak.authenticated) return undefined;
    try {
      await this.keycloak.updateToken(30);
    } catch {
      await this.login();
    }
    return this.keycloak.token;
  }

  /** Keycloak "sub" claim = keycloakId stored in MS5. */
  get keycloakId(): string | undefined {
    return this.keycloak.subject;
  }

  get email(): string {
    return (this.keycloak.tokenParsed?.['email'] as string) ?? '';
  }

  get givenName(): string {
    return (this.keycloak.tokenParsed?.['given_name'] as string) ?? '';
  }

  get familyName(): string {
    return (this.keycloak.tokenParsed?.['family_name'] as string) ?? '';
  }

  login(): Promise<void> {
    return this.keycloak.login();
  }

  logout(): Promise<void> {
    return this.keycloak.logout({ redirectUri: window.location.origin });
  }

  accountUrl(): string {
    return this.keycloak.createAccountUrl();
  }

  private refreshClaims(): void {
    const t = this.keycloak.tokenParsed as Record<string, any> | undefined;
    this.roles.set(t?.['realm_access']?.['roles'] ?? []);
    this.username.set(t?.['preferred_username'] ?? '');
    this.fullName.set(t?.['name'] ?? t?.['preferred_username'] ?? '');
  }
}
