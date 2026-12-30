const { HttpError } = require('./httpError');

// Who is calling. MS6 does not read the JWT itself: the Gateway validates it, removes these three
// headers from what the browser sent and writes them from the token.
//   X-Profile-Id  : profile of MS5 (claim "profile_id"), used by MS1, MS2 and MS4
//   X-User-Id     : Keycloak subject, used by MS3 as customer id
//   X-User-Roles  : realm roles, comma separated
function caller(req) {
  const profileId = req.get('X-Profile-Id') || null;
  const userId = req.get('X-User-Id') || null;
  const roles = (req.get('X-User-Roles') || '').split(',').map((role) => role.trim()).filter(Boolean);
  return {
    profileId,
    userId,
    roles,
    admin: roles.includes('ADMIN'),
    // Every identifier an event may have used to name this user.
    identities: [profileId, userId].filter(Boolean),
  };
}

function requireProfile(req) {
  const who = caller(req);
  if (!who.profileId) throw new HttpError(403, 'Profil de l’utilisateur inconnu');
  return who;
}

function requireAdmin(req) {
  const who = caller(req);
  if (!who.admin) throw new HttpError(403, 'Réservé aux administrateurs');
  return who;
}

module.exports = { caller, requireProfile, requireAdmin };
