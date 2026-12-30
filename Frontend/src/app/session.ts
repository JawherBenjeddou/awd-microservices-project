// Authorization Code + PKCE. Both Keycloak and business requests use the same gateway origin.
const issuer = '/realms/autoworld/protocol/openid-connect/';
const client_id = 'autoworld-client';
const redirect_uri = location.origin + '/';
/** sessionStorage key: the tokens live as long as the browser tab, like the PKCE verifier. */
const stored = 'aw-session';
function encode(bytes: Uint8Array) {
  return btoa(String.fromCharCode(...bytes))
    .replaceAll('+', '-')
    .replaceAll('/', '_')
    .replace(/=+$/, '');
}

export class Session {
  token = '';
  name = '';
  profile = 0;
  pro = false;
  admin = false;
  private idToken = '';

  /** Shown next to the name in the header. */
  get role() {
    return this.admin ? 'Administrateur' : this.pro ? 'Professionnel' : 'Particulier';
  }

  async login() {
    const state = crypto.randomUUID();
    const verifier = encode(crypto.getRandomValues(new Uint8Array(48)));
    const hash = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier));
    sessionStorage.setItem('pkce', JSON.stringify({ state, verifier }));
    location.assign(
      issuer +
        'auth?' +
        new URLSearchParams({
          client_id,
          redirect_uri,
          response_type: 'code',
          scope: 'openid',
          state,
          code_challenge: encode(new Uint8Array(hash)),
          code_challenge_method: 'S256',
        }),
    );
  }

  async init() {
    const params = new URLSearchParams(location.search);
    const code = params.get('code');
    if (!code) return this.restore();
    history.replaceState({}, '', '/');
    const saved = JSON.parse(sessionStorage.getItem('pkce') || '{}');
    sessionStorage.removeItem('pkce');
    if (!saved.state || params.get('state') !== saved.state)
      throw Error('Connexion expirée. Réessayez.');
    const reply = await fetch(issuer + 'token', {
      method: 'POST',
      body: new URLSearchParams({
        client_id,
        redirect_uri,
        code,
        code_verifier: saved.verifier,
        grant_type: 'authorization_code',
      }),
    });
    if (!reply.ok) throw Error('Connexion impossible. Réessayez.');
    const tokens = await reply.json();
    if (!this.apply(tokens.access_token, tokens.id_token))
      throw Error('Connexion impossible. Vérifiez l’heure de votre appareil.');
    sessionStorage.setItem(
      stored,
      JSON.stringify({ access: tokens.access_token, id: tokens.id_token }),
    );
  }

  /** Reloading the page keeps the user signed in while the access token is still valid. */
  private restore() {
    try {
      const saved = JSON.parse(sessionStorage.getItem(stored) || 'null');
      if (saved && !this.apply(saved.access, saved.id)) this.clear();
    } catch {
      this.clear();
    }
  }

  /** Reads the identity from the access token. false: the token has expired, nothing is kept. */
  private apply(access: string, id: string) {
    const payload = access.split('.')[1].replaceAll('-', '+').replaceAll('_', '/');
    const claims = JSON.parse(atob(payload));
    if (claims.exp * 1000 <= Date.now()) return false;
    const profile = Number(claims.profile_id);
    if (!profile) throw Error('Aucun profil AutoWorld associé.');
    this.name = claims.preferred_username;
    this.profile = profile;
    this.pro = claims.realm_access.roles.some((r: string) => ['ADMIN', 'PRO'].includes(r));
    this.admin = claims.realm_access.roles.includes('ADMIN');
    this.idToken = id;
    this.token = access;
    return true;
  }

  /** Forgets the tokens: the welcome screen comes back (expired session, or before logout). */
  clear() {
    this.token = '';
    sessionStorage.removeItem(stored);
  }

  logout() {
    const id_token_hint = this.idToken;
    this.clear();
    location.assign(
      issuer +
        'logout?' +
        new URLSearchParams({
          id_token_hint,
          client_id,
          post_logout_redirect_uri: redirect_uri,
        }),
    );
  }
}
