const amqp = require('amqplib');
const { rabbitmqUrl, appName } = require('./env');

// Shared RabbitMQ connection. Each module passes a setup function that declares its queues and
// starts its consumers on the channel. If RabbitMQ is down at startup, or the connection is lost,
// the service keeps running and reconnects every 5 s; messages wait in their durable queues.
const RETRY_DELAY_MS = 5000;
// How long publish() waits for the broker to confirm an event before answering false.
const CONFIRM_TIMEOUT_MS = 5000;

// Channel of the current connection, used by publish(); null while RabbitMQ is unreachable.
let current = null;
const declared = new Set();

// Account MS6 connects with. Set as "user-id" on every event: RabbitMQ refuses a message whose
// user-id is not the connected account, so a consumer can trust who published (MS4 checks it).
const brokerUser = decodeURIComponent(new URL(rabbitmqUrl).username || 'guest');

// Publishes one JSON event on a durable topic exchange (declared on first use) and waits for the
// broker to confirm it: an event written to a connection that has just dropped is not reported as
// published. Returns false, without throwing, when RabbitMQ is down or does not confirm: the caller
// decides whether its HTTP request can still succeed. "headers" are AMQP headers of the message.
async function publish(exchange, routingKey, payload, headers = {}) {
  const channel = current;
  if (!channel) {
    console.warn(`[rabbitmq] not connected, ${routingKey} not published`);
    return false;
  }
  try {
    if (!declared.has(exchange)) {
      await channel.assertExchange(exchange, 'topic', { durable: true });
      declared.add(exchange);
    }
    await new Promise((resolve, reject) => {
      const timer = setTimeout(() => reject(new Error('no confirmation from RabbitMQ')), CONFIRM_TIMEOUT_MS);
      channel.publish(exchange, routingKey, Buffer.from(JSON.stringify(payload)),
        { contentType: 'application/json', persistent: true, userId: brokerUser, appId: appName, headers },
        (error) => {
          clearTimeout(timer);
          if (error) reject(error); else resolve();
        });
    });
    return true;
  } catch (error) {
    console.warn(`[rabbitmq] ${routingKey} not published: ${error.message}`);
    return false;
  }
}

function startRabbit(setups) {
  let connection = null;
  let stopping = false;

  // Closing a connection makes it emit "close", which schedules the next attempt.
  const drop = (opened) => Promise.resolve().then(() => opened.close()).catch(() => {});

  async function connect() {
    let opened;
    try {
      opened = await amqp.connect(rabbitmqUrl);
    } catch (error) {
      console.warn(`[rabbitmq] unreachable (${error.message || error.code}), retrying in ${RETRY_DELAY_MS / 1000} s`);
      setTimeout(connect, RETRY_DELAY_MS);
      return;
    }
    connection = opened;
    opened.on('error', (error) => console.warn(`[rabbitmq] ${error.message}`));
    opened.on('close', () => {
      current = null;
      declared.clear();
      if (!stopping) {
        console.warn(`[rabbitmq] connection lost, retrying in ${RETRY_DELAY_MS / 1000} s`);
        setTimeout(connect, RETRY_DELAY_MS);
      }
    });
    try {
      // A confirm channel: publish() learns from the broker that each event was taken.
      const channel = await opened.createConfirmChannel();
      // Without a listener an error of the channel would stop the process. A channel closed by the
      // broker would leave the consumers stopped: the connection is dropped and opened again.
      channel.on('error', (error) => console.warn(`[rabbitmq] channel: ${error.message}`));
      channel.on('close', () => drop(opened));
      await channel.prefetch(10);
      for (const setup of setups) {
        await setup(channel);
      }
      current = channel;
      console.log('[rabbitmq] connected, consumers ready');
    } catch (error) {
      console.warn(`[rabbitmq] consumers not started (${error.message || error.code})`);
      drop(opened);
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

// ack and nack throw when the connection dropped while the handler was working. The broker then
// delivers the message again by itself: there is nothing left to answer, and the process goes on.
function settle(label, queue, answer) {
  try {
    answer();
  } catch (error) {
    console.warn(`[${label}] ${queue} : accuse de reception impossible (${error.message})`);
  }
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
      settle(label, queue, () => channel.nack(msg, false, false));
      return;
    }
    let failure = null;
    try {
      await handler(evt, msg.fields.routingKey);
    } catch (error) {
      failure = error;
    }
    if (!failure) {
      settle(label, queue, () => channel.ack(msg));
      return;
    }
    const requeue = !msg.fields.redelivered;
    console.error(`[${label}] ${queue} : echec du traitement (${failure.message})${requeue ? ', nouvel essai' : ', abandon'}`);
    settle(label, queue, () => channel.nack(msg, false, requeue));
  });
  console.log(`[${label}] ecoute de la queue ${queue} (${exchange} / ${keys.join(', ')})`);
}

module.exports = { startRabbit, publish, consume, settle };
