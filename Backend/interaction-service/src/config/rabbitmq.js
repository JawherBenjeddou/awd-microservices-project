const amqp = require('amqplib');
const { rabbitmqUrl } = require('./env');

// Shared RabbitMQ connection. Each module passes a setup function that declares its queues and
// starts its consumers on the channel. If RabbitMQ is down at startup, or the connection is lost,
// the service keeps running and reconnects every 5 s; messages wait in their durable queues.
const RETRY_DELAY_MS = 5000;

// Channel of the current connection, used by publish(); null while RabbitMQ is unreachable.
let current = null;
const declared = new Set();

// Publishes one JSON event on a durable topic exchange (declared on first use).
// Returns false, without throwing, when RabbitMQ is down: the HTTP request that caused the
// event has already been saved and must still succeed.
async function publish(exchange, routingKey, payload) {
  if (!current) {
    console.warn(`[rabbitmq] not connected, ${routingKey} not published`);
    return false;
  }
  try {
    if (!declared.has(exchange)) {
      await current.assertExchange(exchange, 'topic', { durable: true });
      declared.add(exchange);
    }
    current.publish(exchange, routingKey, Buffer.from(JSON.stringify(payload)),
      { contentType: 'application/json', persistent: true });
    return true;
  } catch (error) {
    console.warn(`[rabbitmq] ${routingKey} not published: ${error.message}`);
    return false;
  }
}

function startRabbit(setups) {
  let connection = null;
  let stopping = false;

  async function connect() {
    try {
      connection = await amqp.connect(rabbitmqUrl);
      connection.on('error', (error) => console.warn(`[rabbitmq] ${error.message}`));
      connection.on('close', () => {
        if (!stopping) {
          current = null;
          declared.clear();
          console.warn(`[rabbitmq] connection lost, retrying in ${RETRY_DELAY_MS / 1000} s`);
          setTimeout(connect, RETRY_DELAY_MS);
        }
      });
      const channel = await connection.createChannel();
      await channel.prefetch(10);
      for (const setup of setups) {
        await setup(channel);
      }
      current = channel;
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

module.exports = { startRabbit, publish };
