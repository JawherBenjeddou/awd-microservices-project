const { Router } = require('express');
const { DataTypes } = require('sequelize');
const { sequelize } = require('../config/db');
const { settle } = require('../config/rabbitmq');

const Notification = sequelize.define('RepairNotification', {
  eventId: { type: DataTypes.UUID, primaryKey: true },
  customerId: { type: DataTypes.UUID, allowNull: false },
  referenceId: { type: DataTypes.UUID, allowNull: false },
  type: { type: DataTypes.STRING(64), allowNull: false },
  message: { type: DataTypes.STRING, allowNull: false },
}, { indexes: [{ fields: ['customerId', 'createdAt'] }] });

const bindings = {
  'ms6.notifications.repair': ['repair.request.status-changed'],
  'ms6.notifications.appointment': ['repair.appointment.cancelled', 'repair.appointment.reminder'],
};
const uuid = /^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i;

function notification(type, event) {
  const { eventId, customerId, scheduledAt, newStatus } = event;
  const status = type === 'repair.request.status-changed';
  const referenceId = status ? event.repairRequestId : event.appointmentId;
  if (![eventId, customerId, referenceId].every(id => uuid.test(id))) throw Error('Invalid identifier');
  if (status && !/^[A-Z_]{1,50}$/.test(newStatus)) throw Error('Invalid status');
  if (!status && (!scheduledAt || !Number.isFinite(Date.parse(scheduledAt)))) throw Error('Invalid date');
  const message = status ? `Réparation : nouveau statut ${newStatus}`
    : type === 'repair.appointment.cancelled' ? `Rendez-vous annulé : ${scheduledAt}`
    : `Rappel de rendez-vous : ${scheduledAt}`;
  return { eventId, customerId, referenceId, type, message };
}

async function setupRepairConsumers(channel) {
  await channel.assertExchange('autoworld.repair', 'topic', { durable: true });
  for (const [queue, keys] of Object.entries(bindings)) {
    await channel.assertQueue(queue, { durable: true });
    for (const key of keys) await channel.bindQueue(queue, 'autoworld.repair', key);
    await channel.consume(queue, async msg => {
      if (!msg) return;
      let row;
      try {
        if (!keys.includes(msg.fields.routingKey)) throw Error('Unknown event');
        row = notification(msg.fields.routingKey, JSON.parse(msg.content.toString('utf8')));
      } catch (error) {
        console.warn('[notifications] invalid message', queue, error.message);
        return settle('notifications', queue, () => channel.reject(msg, false));
      }
      try {
        // An acknowledgement can be lost after INSERT. Redelivery must not duplicate the alert.
        await Notification.findOrCreate({ where: { eventId: row.eventId }, defaults: row });
      } catch (error) {
        console.error('[notifications] storage unavailable', error.name);
        await new Promise(resolve => setTimeout(resolve, 2000));
        return settle('notifications', queue, () => channel.nack(msg, false, true));
      }
      // The connection may have dropped during the INSERT: RabbitMQ then delivers the message again.
      settle('notifications', queue, () => channel.ack(msg));
    });
  }
}

const router = Router();
router.get('/', async (req, res) => {
  // MS3 validates the JWT and supplies the owner. Never trust a customerId from the query.
  const base = process.env.REPAIR_URL || 'http://localhost:8083';
  let identity;
  try {
    identity = await fetch(base + '/api/internal/notification-owner', {
      headers: { Authorization: req.get('Authorization') || '' }, signal: AbortSignal.timeout(4000),
    });
  } catch {
    return res.sendStatus(503);
  }
  if (!identity.ok) return res.sendStatus(identity.status);
  const { customerId } = await identity.json();
  res.json(await Notification.findAll({
    where: { customerId }, attributes: ['eventId', 'referenceId', 'type', 'message', 'createdAt'],
    order: [['createdAt', 'DESC']], limit: 50,
  }));
});

module.exports = { router, setupRepairConsumers };
