const test = require('node:test');
const assert = require('node:assert/strict');
const { setupRepairConsumers } = require('../src/modules/repairNotifications');

// Channel that records what the consumers of the workshop notifications declare and answer.
function fakeChannel({ closed = false } = {}) {
  const calls = [];
  const deliver = {};
  const answer = (name) => (...args) => {
    if (closed) throw new Error('Channel closed');
    calls.push([name, ...args.slice(1)]);
  };
  return {
    calls,
    deliver,
    assertExchange: async (...args) => calls.push(['exchange', ...args]),
    assertQueue: async (...args) => calls.push(['queue', ...args]),
    bindQueue: async (...args) => calls.push(['bind', ...args]),
    consume: async (queue, handler) => { deliver[queue] = handler; },
    ack: answer('ack'),
    nack: answer('nack'),
    reject: answer('reject'),
  };
}
const message = (routingKey, body) => ({ content: Buffer.from(JSON.stringify(body)), fields: { routingKey } });
const quiet = async (run) => {
  const { warn, error } = console;
  console.warn = console.error = () => {};
  try { return await run(); } finally { console.warn = warn; console.error = error; }
};

test('reads the two queues MS3 declares, bound to its three events', async () => {
  const channel = fakeChannel();
  await setupRepairConsumers(channel);
  assert.deepEqual(channel.calls, [
    ['exchange', 'autoworld.repair', 'topic', { durable: true }],
    ['queue', 'ms6.notifications.repair', { durable: true }],
    ['bind', 'ms6.notifications.repair', 'autoworld.repair', 'repair.request.status-changed'],
    ['queue', 'ms6.notifications.appointment', { durable: true }],
    ['bind', 'ms6.notifications.appointment', 'autoworld.repair', 'repair.appointment.cancelled'],
    ['bind', 'ms6.notifications.appointment', 'autoworld.repair', 'repair.appointment.reminder'],
  ]);
});

test('rejects an event without valid identifiers, and does not put it back', () => quiet(async () => {
  const channel = fakeChannel();
  await setupRepairConsumers(channel);
  channel.calls.length = 0;
  await channel.deliver['ms6.notifications.repair'](
    message('repair.request.status-changed', { eventId: 'not-a-uuid', customerId: '1', repairRequestId: '2', newStatus: 'QUOTED' }));
  assert.deepEqual(channel.calls, [['reject', false]]);
}));

test('keeps running when the connection dropped before the answer', () => quiet(async () => {
  const channel = fakeChannel({ closed: true });
  await setupRepairConsumers(channel);
  // Without a guard the rejected promise of this callback would stop the whole service.
  await channel.deliver['ms6.notifications.appointment'](message('repair.appointment.reminder', { eventId: 'x' }));
}));
