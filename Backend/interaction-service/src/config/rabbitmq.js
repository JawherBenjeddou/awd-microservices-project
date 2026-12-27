const amqp = require('amqplib');
const { rabbitmqUrl } = require('./env');

// Shared RabbitMQ connection. Each module passes a setup function that declares its queues and
// starts its consumers on the channel. If RabbitMQ is down at startup, or the connection is lost,
// the service keeps running and reconnects every 5 s; messages wait in their durable queues.
const RETRY_DELAY_MS = 5000;

function startRabbit(setups) {
  let connection = null;
  let stopping = false;

  async function connect() {
    try {
      connection = await amqp.connect(rabbitmqUrl);
      connection.on('error', (error) => console.warn(`[rabbitmq] ${error.message}`));
      connection.on('close', () => {
        if (!stopping) {
          console.warn(`[rabbitmq] connection lost, retrying in ${RETRY_DELAY_MS / 1000} s`);
          setTimeout(connect, RETRY_DELAY_MS);
        }
      });
      const channel = await connection.createChannel();
      await channel.prefetch(10);
      for (const setup of setups) {
        await setup(channel);
      }
      console.log('[rabbitmq] connected, consumers ready');
    } catch (error) {
      console.warn(`[rabbitmq] unreachable (${error.message || error.code}), retrying in ${RETRY_DELAY_MS / 1000} s`);
      setTimeout(connect, RETRY_DELAY_MS);
    }
  }

  connect();

  return {
    async stop() {
      stopping = true;
      if (connection) {
        await connection.close().catch(() => {});
      }
    },
  };
}

module.exports = { startRabbit };
