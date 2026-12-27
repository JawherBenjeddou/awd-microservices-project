// Authorization Code + PKCE. Both Keycloak and business requests use the same gateway origin.
const issuer = '/realms/autoworld/protocol/openid-connect/';
const client_id = 'autoworld-client';
const redirect_uri = location.origin + '/';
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
    if (!code) return;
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
    const payload = tokens.access_token.split('.')[1].replaceAll('-', '+').replaceAll('_', '/');
    const claims = JSON.parse(atob(payload));
    this.name = claims.preferred_username;
    this.profile = Number(claims.profile_id);
    if (!this.profile) throw Error('Aucun profil AutoWorld associé.');
    this.pro = claims.realm_access.roles.some((r: string) => ['ADMIN', 'PRO'].includes(r));
    this.admin = claims.realm_access.roles.includes('ADMIN');
    this.idToken = tokens.id_token;
    this.token = tokens.access_token;
  }

  logout() {
    location.assign(
      issuer +
        'logout?' +
        new URLSearchParams({
          id_token_hint: this.idToken,
          client_id,
          post_logout_redirect_uri: redirect_uri,
        }),
    );
  }
}
