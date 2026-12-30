const test = require('node:test');
const assert = require('node:assert/strict');
const app = require('../src/app');
const document = require('../src/openapi');

const METHODS = ['get', 'post', 'put', 'delete', 'patch'];
// Technical routes, outside the business API: health, info, hello and the document itself.
const TECHNICAL = ['GET /v3/api-docs', 'GET /api/interactions/hello', 'GET /health', 'GET /info'];

// Every route Express really serves, sub-routers included: "GET /api/payments/:id".
function routes() {
  const found = [];
  (function walk(stack, base) {
    for (const layer of stack) {
      if (layer.route) {
        for (const method of Object.keys(layer.route.methods)) {
          found.push(`${method.toUpperCase()} ${(base + layer.route.path).replace(/\/$/, '')}`);
        }
      } else if (layer.handle && layer.handle.stack) {
        walk(layer.handle.stack, base + (layer.rawPath || ''));
      }
    }
  })(app.router.stack, '');
  return found;
}
function operations() {
  const found = [];
  for (const [path, item] of Object.entries(document.paths)) {
    for (const method of METHODS) {
      if (item[method]) found.push({ name: `${method.toUpperCase()} ${path.replace(/\{(\w+)\}/g, ':$1')}`, path, item, operation: item[method] });
    }
  }
  return found;
}

test('documents every business route, and nothing that does not exist', () => {
  const served = routes().filter((route) => !TECHNICAL.includes(route)).sort();
  const documented = operations().map((o) => o.name).sort();
  assert.deepEqual(documented, served);
});

test('every operation has a summary, a declared tag and its responses', () => {
  const tags = document.tags.map((tag) => tag.name);
  for (const { name, operation } of operations()) {
    assert.ok(operation.summary, `${name} has no summary`);
    assert.ok(operation.tags.length === 1 && tags.includes(operation.tags[0]), `${name} has an unknown tag`);
    assert.ok(Object.keys(operation.responses).length, `${name} has no response`);
  }
});

test('every path parameter is described', () => {
  for (const { name, path, item, operation } of operations()) {
    const described = [...(item.parameters || []), ...(operation.parameters || [])].filter((p) => p.in === 'path').map((p) => p.name);
    const expected = [...path.matchAll(/\{(\w+)\}/g)].map((match) => match[1]);
    assert.deepEqual(described.sort(), expected.sort(), `${name}: path parameters`);
  }
});

test('every $ref points to a schema of the document', () => {
  const text = JSON.stringify(document);
  for (const [, name] of text.matchAll(/"\$ref":"#\/components\/schemas\/(\w+)"/g)) {
    assert.ok(document.components.schemas[name], `schema ${name} is missing`);
  }
});

test('"Authorize" takes a bearer token, as in the Spring Boot services', () => {
  assert.deepEqual(document.security, [{ keycloak: [] }]);
  assert.equal(document.components.securitySchemes.keycloak.scheme, 'bearer');
});
