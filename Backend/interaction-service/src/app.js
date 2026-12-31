const { STATUS_CODES } = require('http');
const express = require('express');
const cors = require('cors');
const messagerie = require('./modules/messagerie');
const notifications = require('./modules/notifications');
const moderation = require('./modules/moderation');
const openapi = require('./openapi');
const { appName, version, description, port } = require('./config/env');
const { isDatabaseUp } = require('./config/db');

const app = express();
// A route is matched as it is written. Express would also answer /api/payments/5/REFUND, a path
// the Gateway does not name: its rules on who may call what describe the lower-case paths.
app.set('case sensitive routing', true);

app.use(cors());
app.use(express.json());
app.use('/api/interactions/notifications', require('./modules/repairNotifications').router);
app.use('/api/reviews', require('./modules/avis/reviews'));
app.use('/api/payments', require('./modules/paiements/payments').router);
app.use('/api/notifications', notifications.router);
app.use('/api/reports', moderation.reports);
app.use('/api/admin', moderation.admin);

// OpenAPI document, read by the Swagger portal of the Gateway (same path as springdoc).
app.get('/v3/api-docs', (req, res) => {
  res.json(openapi);
});

// Shows which instance answered (useful with 2 instances behind the gateway).
app.get('/api/interactions/hello', (req, res) => {
  res.json({ message: `Hello from ${appName} on port ${port}` });
});

// Equivalent of /actuator/health: DOWN (503) when the database is unreachable.
app.get('/health', async (req, res) => {
  if (await isDatabaseUp()) {
    res.status(200).json({ status: 'UP' });
  } else {
    res.status(503).json({ status: 'DOWN' });
  }
});

// Equivalent of /actuator/info.
app.get('/info', (req, res) => {
  res.json({ name: appName, version, description });
});

// Module routes (messagerie, paiements, avis, notifications, moderation)
// are mounted here under /api/interactions/...
app.use('/api/interactions/messagerie', messagerie.router);

// Errors thrown by the modules, with the same JSON shape as the Spring Boot services.
// Express 5 forwards the errors of async handlers here.
// eslint-disable-next-line no-unused-vars
app.use((error, req, res, next) => {
  const status = error.status || (error.type === 'entity.parse.failed' ? 400 : 500);
  if (status >= 500 && status !== 503) {
    console.error(error);
  }
  res.status(status).json({
    status,
    error: STATUS_CODES[status] || 'Error',
    message: status === 500 ? 'Erreur interne' : error.message,
    ...(error.details || {}),
  });
});

module.exports = app;
