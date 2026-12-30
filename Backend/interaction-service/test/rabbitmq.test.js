const test = require('node:test');
const assert = require('node:assert/strict');
const { consume, publish } = require('../src/config/rabbitmq');

// Channel that records what a consumer does with each message.
function fakeChannel() {
  const calls = [];
  let deliver;
  return {
    calls,
    deliver: (message) => deliver(message),
    assertExchange: async (...args) => calls.push(['exchange', ...args]),
    assertQueue: async (...args) => calls.push(['queue', ...args]),
    bindQueue: async (...args) => calls.push(['bind', ...args]),
    consume: async (queue, handler) => { deliver = handler; },
    ack: (message) => calls.push(['ack', message.fields.routingKey]),
    nack: (message, all, requeue) => calls.push(['nack', requeue]),
  };
}
const message = (body, { redelivered = false, routingKey = 'PartOrderShipped' } = {}) =>
  ({ content: Buffer.from(typeof body === 'string' ? body : JSON.stringify(body)), fields: { redelivered, routingKey } });
const quiet = async (run) => {
  const { log, error } = console;
  console.log = console.error = () => {};
  try { return await run(); } finally { console.log = log; console.error = error; }
};

test('declares a durable queue bound to each routing key', () => quiet(async () => {
  const channel = fakeChannel();
  await consume(channel, { label: 't', exchange: 'autoworld.events', queue: 'q', keys: ['a', 'b'], handler: async () => {} });
  assert.deepEqual(channel.calls, [
    ['exchange', 'autoworld.events', 'topic', { durable: true }],
    ['queue', 'q', { durable: true }],
    ['bind', 'q', 'autoworld.events', 'a'],
    ['bind', 'q', 'autoworld.events', 'b'],
  ]);
}));

test('acknowledges a handled event and gives the handler its routing key', () => quiet(async () => {
  const channel = fakeChannel();
  const seen = [];
  await consume(channel, { label: 't', exchange: 'x', queue: 'q', keys: [], handler: async (evt, key) => seen.push([evt, key]) });
  channel.calls.length = 0;
  await channel.deliver(message({ orderId: 5 }));
  assert.deepEqual(seen, [[{ orderId: 5 }, 'PartOrderShipped']]);
  assert.deepEqual(channel.calls, [['ack', 'PartOrderShipped']]);
}));

test('puts a failed event back once, then drops it', () => quiet(async () => {
  const channel = fakeChannel();
  await consume(channel, { label: 't', exchange: 'x', queue: 'q', keys: [], handler: async () => { throw new Error('database down'); } });
  channel.calls.length = 0;
  await channel.deliver(message({}));
  await channel.deliver(message({}, { redelivered: true }));
  assert.deepEqual(channel.calls, [['nack', true], ['nack', false]]);
}));

test('drops a message that is not JSON without calling the handler', () => quiet(async () => {
  const channel = fakeChannel();
  let called = false;
  await consume(channel, { label: 't', exchange: 'x', queue: 'q', keys: [], handler: async () => { called = true; } });
  channel.calls.length = 0;
  await channel.deliver(message('pas du json'));
  assert.equal(called, false);
  assert.deepEqual(channel.calls, [['nack', false]]);
}));

test('goes on when the connection dropped before the acknowledgement', () => quiet(async () => {
  const warn = console.warn;
  console.warn = () => {};
  try {
    const closed = () => { throw new Error('Channel closed'); };
    for (const handler of [async () => {}, async () => { throw new Error('database down'); }]) {
      const channel = Object.assign(fakeChannel(), { ack: closed, nack: closed });
      await consume(channel, { label: 't', exchange: 'x', queue: 'q', keys: [], handler });
      await channel.deliver(message({}));
      await channel.deliver(message('pas du json'));
    }
  } finally { console.warn = warn; }
}));

test('publish answers false instead of failing while RabbitMQ is away', () => quiet(async () => {
  const warn = console.warn;
  console.warn = () => {};
  try {
    assert.equal(await publish('autoworld.events', 'ListingRemoved', { listingId: 1 }), false);
  } finally { console.warn = warn; }
}));
