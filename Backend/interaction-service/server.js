const { appName, port } = require('./src/config/env');
const app = require('./src/app');
const { sequelize, ensureDatabase } = require('./src/config/db');
const { createEurekaClient } = require('./src/eureka/eurekaClient');
const { startRabbit } = require('./src/config/rabbitmq');
const { setupMessagerieConsumers } = require('./src/modules/messagerie');
const { setupPaiementsConsumers, preparerTable } = require('./src/modules/paiements/payments');
const { setupNotificationsConsumers } = require('./src/modules/notifications');
const { setupRepairConsumers } = require('./src/modules/repairNotifications');

async function start() {
  try {
    await ensureDatabase();
    // Creates the tables of every module's models if they do not exist yet.
    await sequelize.sync();
    await preparerTable();
    console.log('[db] database ready');
  } catch (error) {
    console.error('[db] initialization failed', error.message);
    process.exit(1);
  }

  const server = app.listen(port, () => {
    console.log(`[http] ${appName} listening on port ${port}`);
  });

  const eureka = createEurekaClient();
  eureka.start((error) => {
    if (error) {
      console.warn(`[eureka] registration failed: ${error.message}`);
    }
  });

  // Asynchronous consumers of the events published by the Spring Boot services.
  const rabbit = startRabbit([setupMessagerieConsumers, setupPaiementsConsumers, setupNotificationsConsumers, setupRepairConsumers]);

  let stopping = false;
  function shutdown(signal) {
    if (stopping) return;
    stopping = true;
    console.log(`[app] ${signal} received, deregistering from Eureka`);
    rabbit.stop();
    eureka.stop(() => {
      server.close(() => {
        sequelize.close().finally(() => process.exit(0));
      });
    });
    // Never hang on shutdown if Eureka or a client connection does not answer.
    setTimeout(() => process.exit(0), 5000).unref();
  }

  process.on('SIGINT', () => shutdown('SIGINT'));
  process.on('SIGTERM', () => shutdown('SIGTERM'));
}

start();
