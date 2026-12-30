const amqp = require('amqplib');
const { rabbitmqUrl, appName } = require('./env');

// Shared RabbitMQ connection. Each module passes a setup function that declares its queues and
// starts its consumers on the channel. If RabbitMQ is down at startup, or the connection is lost,
// the service keeps running and reconnects every 5 s; messages wait in their durable queues.
const RETRY_DELAY_MS = 5000;

// Channel of the current connection, used by publish(); null while RabbitMQ is unreachable.
let current = null;
const declared = new Set();

// Account MS6 connects with. Set as "user-id" on every event: RabbitMQ refuses a message whose
// user-id is not the connected account, so a consumer can trust who published (MS4 checks it).
const brokerUser = decodeURIComponent(new URL(rabbitmqUrl).username || 'guest');

// Publishes one JSON event on a durable topic exchange (declared on first use).
// Returns false, without throwing, when RabbitMQ is down: the HTTP request that caused the
// event has already been saved and must still succeed. "headers" are AMQP headers of the message.
async function publish(exchange, routingKey, payload, headers = {}) {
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
      { contentType: 'application/json', persistent: true, userId: brokerUser, appId: appName, headers });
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

// Declares one durable queue bound to the given routing keys of a topic exchange, and consumes it.
// handler(event, routingKey) is acknowledged once done; if it fails (e.g. database down) the
// message is put back once, and dropped with an error in the log the second time.
async function consume(channel, { label, exchange, queue, keys, handler }) {
  await channel.assertExchange(exchange, 'topic', { durable: true });
  await channel.assertQueue(queue, { durable: true });
  for (const key of keys) {
    await channel.bindQueue(queue, exchange, key);
  }
  await channel.consume(queue, async (msg) => {
    if (!msg) return;
    let evt;
    try {
      evt = JSON.parse(msg.content.toString('utf8'));
    } catch {
      console.error(`[${label}] ${queue} : message illisible, ignore`);
      channel.nack(msg, false, false);
      return;
    }
    try {
      await handler(evt, msg.fields.routingKey);
      channel.ack(msg);
    } catch (error) {
      const requeue = !msg.fields.redelivered;
      console.error(`[${label}] ${queue} : echec du traitement (${error.message})${requeue ? ', nouvel essai' : ', abandon'}`);
      channel.nack(msg, false, requeue);
    }
  });
  console.log(`[${label}] ecoute de la queue ${queue} (${exchange} / ${keys.join(', ')})`);
}

module.exports = { startRabbit, publish, consume };
