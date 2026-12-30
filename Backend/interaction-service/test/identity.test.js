const test = require('node:test');
const assert = require('node:assert/strict');
const { caller, requireProfile, requireAdmin } = require('../src/services/identity');

// A request as Express gives it: header names are case-insensitive.
function request(headers) {
  const lower = Object.fromEntries(Object.entries(headers).map(([name, value]) => [name.toLowerCase(), value]));
  return { get: (name) => lower[name.toLowerCase()] };
}

test('reads the profile, the subject and the roles the Gateway wrote', () => {
  const who = caller(request({ 'X-Profile-Id': '2', 'X-User-Id': 'e58c778a', 'X-User-Roles': 'USER, PRO' }));
  assert.deepEqual(who, { profileId: '2', userId: 'e58c778a', roles: ['USER', 'PRO'], admin: false, identities: ['2', 'e58c778a'] });
});

test('knows nobody when the Gateway wrote nothing', () => {
  const who = caller(request({}));
  assert.deepEqual(who, { profileId: null, userId: null, roles: [], admin: false, identities: [] });
});

test('an administrator is someone whose roles contain ADMIN, exactly', () => {
  assert.equal(requireAdmin(request({ 'X-User-Roles': 'USER,ADMIN,PRO' })).admin, true);
  for (const roles of ['USER', 'ADMINISTRATOR', 'admin', '']) {
    assert.throws(() => requireAdmin(request({ 'X-User-Roles': roles })), { status: 403 });
  }
});

test('a profile is required where a module stores who acted', () => {
  assert.equal(requireProfile(request({ 'X-Profile-Id': '7' })).profileId, '7');
  assert.throws(() => requireProfile(request({ 'X-User-Id': 'e58c778a' })), { status: 403 });
});
