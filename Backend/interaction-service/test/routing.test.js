const test = require('node:test');
const assert = require('node:assert/strict');
const http = require('node:http');
const app = require('../src/app');

// The Gateway decides who may call a path, and names the paths in lower case. MS6 must not answer
// the same route under another spelling, or a rule such as "refund is for MS2 and MS4" is bypassed.
test('answers a route only as it is written', async (t) => {
  const server = http.createServer(app).listen(0);
  t.after(() => server.close());
  const { port } = server.address();
  const status = async (method, path) => (await fetch(`http://localhost:${port}${path}`, { method })).status;

  assert.equal(await status('GET', '/api/interactions/hello'), 200);
  // None of these reaches a handler: no database is needed to answer 404.
  for (const [method, path] of [
    ['GET', '/api/interactions/HELLO'],
    ['POST', '/api/payments/1/REFUND'],
    ['POST', '/api/payments/1/Refund/'],
    ['POST', '/api/PAYMENTS/1/refund'],
    ['POST', '/api/Payments'],
    ['PUT', '/api/reports/1/DECISION'],
    ['GET', '/api/admin/STATS'],
    ['GET', '/API/notifications'],
    ['GET', '/api/reviews/GARAGES/1/summary'],
    ['POST', '/api/interactions/messagerie/CONVERSATIONS'],
    ['POST', '/api/interactions/messagerie/conversations/SYSTEME'],
  ]) {
    assert.equal(await status(method, path), 404, `${method} ${path}`);
  }
});
