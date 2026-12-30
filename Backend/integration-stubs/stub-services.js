#!/usr/bin/env node
/*
 * Stubs externes des contrats MS4 / MS5 / MS6 tant que ces microservices n'exposent pas d'API.
 * Aucune dependance npm : lancer `node stub-services.js`.
 *   MS4 spare-parts : http://localhost:18084
 *   MS5 profiles    : http://localhost:18085 (+ POST /simulate/garage-status pour A1)
 *   MS6 avis        : http://localhost:18086
 */
const http = require('http');
const { randomUUID } = require('crypto');

const RABBIT_MGMT = process.env.RABBIT_MGMT_URL || 'http://localhost:15672';
const RABBIT_USER = process.env.RABBIT_USER || 'autoworld';
const RABBIT_PASS = process.env.RABBIT_PASS || 'autoworld';
const PROFILES_EXCHANGE = 'autoworld.profiles';

const sendJson = (res, status, body) => {
  res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8' });
  res.end(JSON.stringify(body));
};

const readJson = (req) =>
  new Promise((resolve) => {
    let raw = '';
    req.on('data', (chunk) => { raw += chunk; });
    req.on('end', () => resolve(raw ? JSON.parse(raw) : {}));
  });

const PARTS = [
  { partId: 101, name: 'Plaquettes de frein avant', price: 120.0, stock: 10 },
  { partId: 102, name: 'Filtre a huile', price: 35.5, stock: 25 },
  { partId: 103, name: 'Amortisseur avant', price: 210.0, stock: 3 },
  { partId: 104, name: 'Batterie 70Ah', price: 180.0, stock: 0 },
];

const start = (port, name, handler) => {
  http
    .createServer(async (req, res) => {
      const auth = req.headers.authorization;
      console.log(`[stub] ${req.method} ${req.url} auth=${auth ? auth.split(' ')[0] + ' recu' : 'absent'}`);
      try {
        await handler(req, res);
      } catch (error) {
        sendJson(res, 500, { error: error.message });
      }
    })
    .listen(port, () => console.log(`[stub] ${name} sur http://localhost:${port}`));
};

// --- MS4 spare-parts-service ---
start(Number(process.env.STUB_PARTS_PORT || 18084), 'MS4 spare-parts', async (req, res) => {
  const url = new URL(req.url, 'http://localhost');
  if (req.method === 'GET' && url.pathname === '/api/parts/compatible') {
    return sendJson(res, 200, {
      items: PARTS,
      vehicle: {
        marque: url.searchParams.get('marque'),
        modele: url.searchParams.get('modele'),
        annee: url.searchParams.get('annee'),
      },
    });
  }
  if (req.method === 'POST' && url.pathname === '/api/parts/availability') {
    const body = await readJson(req);
    const lines = (body.items || []).map((item) => {
      const part = PARTS.find((candidate) => candidate.partId === item.partId);
      const unitPrice = part ? part.price : 0;
      const stock = part ? part.stock : 0;
      const quantity = item.quantity || 0;
      return {
        partId: item.partId,
        name: part ? part.name : 'Inconnue',
        unitPrice,
        quantity,
        stock,
        lineTotal: Number((unitPrice * quantity).toFixed(2)),
        available: stock >= quantity,
      };
    });
    const allAvailable = lines.every((line) => line.available);
    const total = Number(lines.reduce((sum, line) => sum + line.lineTotal, 0).toFixed(2));
    return sendJson(res, 200, { allAvailable, total, lines });
  }
  if (url.pathname === '/health') {
    return sendJson(res, 200, { status: 'UP', service: 'stub-spare-parts' });
  }
  return sendJson(res, 404, { error: 'route inconnue', path: url.pathname });
});

// --- MS5 profiles-professionals-service ---
start(Number(process.env.STUB_PROFILES_PORT || 18085), 'MS5 profiles', async (req, res) => {
  const url = new URL(req.url, 'http://localhost');
  const profile = url.pathname.match(/^\/api\/business-profiles\/([0-9a-fA-F-]{36})$/);
  if (req.method === 'GET' && profile) {
    return sendJson(res, 200, {
      id: profile[1],
      name: 'Garage Stub ' + profile[1].slice(0, 4),
      type: 'GARAGE',
      status: 'ACTIVE',
      verified: true,
      city: 'Tunis',
    });
  }
  if (req.method === 'POST' && url.pathname === '/simulate/garage-status') {
    const garageId = url.searchParams.get('garageId');
    const status = (url.searchParams.get('status') || 'SUSPENDED').toUpperCase();
    if (!garageId) {
      return sendJson(res, 400, { error: 'garageId est obligatoire' });
    }
    const event = {
      eventId: randomUUID(),
      businessId: garageId,
      businessType: 'GARAGE',
      status,
      occurredAt: new Date().toISOString(),
    };
    const auth = Buffer.from(`${RABBIT_USER}:${RABBIT_PASS}`).toString('base64');
    const response = await fetch(
      `${RABBIT_MGMT}/api/exchanges/%2F/${PROFILES_EXCHANGE}/publish`,
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Authorization: `Basic ${auth}` },
        body: JSON.stringify({
          properties: {},
          routing_key: 'business.status.changed',
          payload: JSON.stringify(event),
          payload_encoding: 'string',
        }),
      },
    );
    if (!response.ok) {
      const detail = await response.text();
      return sendJson(res, 502, { error: 'publication RabbitMQ impossible', detail });
    }
    return sendJson(res, 202, {
      published: true,
      exchange: PROFILES_EXCHANGE,
      routingKey: 'business.status.changed',
      event,
    });
  }
  if (url.pathname === '/health') {
    return sendJson(res, 200, { status: 'UP', service: 'stub-profiles' });
  }
  return sendJson(res, 404, { error: 'route inconnue', path: url.pathname });
});

// --- MS6 interaction-service (avis) ---
start(Number(process.env.STUB_REVIEWS_PORT || 18086), 'MS6 avis', async (req, res) => {
  const url = new URL(req.url, 'http://localhost');
  const summary = url.pathname.match(/^\/api\/reviews\/garages\/([0-9a-fA-F-]{36})\/summary$/);
  if (req.method === 'GET' && summary) {
    const garageId = summary[1];
    const lowRated = garageId.startsWith('3333');
    return sendJson(
      res,
      200,
      lowRated
        ? { garageId, count: 4, averageRating: 2.5 }
        : { garageId, count: 12, averageRating: 4.3 },
    );
  }
  if (url.pathname === '/health') {
    return sendJson(res, 200, { status: 'UP', service: 'stub-reviews' });
  }
  return sendJson(res, 404, { error: 'route inconnue', path: url.pathname });
});
