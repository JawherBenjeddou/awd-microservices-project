const { Router } = require('express');
const { randomUUID } = require('crypto');
const { DataTypes } = require('sequelize');
const { sequelize } = require('../../config/db');
const { publish } = require('../../config/rabbitmq');
const { resolveServiceUrl } = require('../../services/serviceDiscovery');

// Paiements module (owner: Jihen Bjaoui). MS2 (vehicle-rental-service) opens one payment per
// booking with OpenFeign; the customer pays it from the web client; MS2 learns it through the
// RabbitMQ event "payment.completed". The payment is simulated: no bank is called.
const EXCHANGE = 'autoworld.events';

const Payment = sequelize.define('Payment', {
  id: { type: DataTypes.INTEGER, autoIncrement: true, primaryKey: true },
  // Booking of MS2. Not unique: a new payment is opened if an older one is already closed.
  reservationId: { type: DataTypes.BIGINT, allowNull: false },
  // Profile id (MS5) of the customer, as MS2 stores it on the booking.
  clientId: { type: DataTypes.STRING(64), allowNull: false },
  montantLocation: { type: DataTypes.DECIMAL(12, 2), allowNull: false },
  caution: { type: DataTypes.DECIMAL(12, 2), allowNull: false, defaultValue: 0 },
  description: { type: DataTypes.STRING(255), allowNull: true },
  statut: { type: DataTypes.ENUM('PENDING', 'COMPLETED', 'REFUNDED', 'CANCELLED'), allowNull: false, defaultValue: 'PENDING' },
  // The deposit is held with the payment and kept when MS2 reports damages at check-out.
  cautionStatut: { type: DataTypes.ENUM('NON_BLOQUEE', 'BLOQUEE', 'RETENUE', 'LIBEREE'), allowNull: false, defaultValue: 'NON_BLOQUEE' },
  motifRetenue: { type: DataTypes.STRING(1000), allowNull: true },
  methode: { type: DataTypes.ENUM('CARTE', 'E_DINAR', 'VIREMENT'), allowNull: true },
  reference: { type: DataTypes.STRING(40), allowNull: true },
  payeLe: { type: DataTypes.DATE, allowNull: true },
}, { tableName: 'paiements_payment', indexes: [{ fields: ['clientId'] }, { fields: ['reservationId'] }] });

function erreur(status, message) {
  return Object.assign(new Error(message), { status });
}

function vue(p) {
  const montantLocation = Number(p.montantLocation);
  const caution = Number(p.caution);
  return {
    paiementId: p.id,
    reservationId: Number(p.reservationId),
    clientId: p.clientId,
    montantLocation,
    caution,
    total: Number((montantLocation + caution).toFixed(2)),
    description: p.description,
    statut: p.statut,
    cautionStatut: p.cautionStatut,
    motifRetenue: p.motifRetenue,
    methode: p.methode,
    reference: p.reference,
    payeLe: p.payeLe,
    creeLe: p.createdAt,
  };
}

async function trouver(id) {
  const payment = /^\d+$/.test(id) ? await Payment.findByPk(Number(id)) : null;
  if (!payment) throw erreur(404, `Paiement ${id} introuvable`);
  return payment;
}

// The Gateway writes X-Profile-Id from the token of the caller; MS2 calls MS6 directly, without it.
function exigerProprietaire(req, payment) {
  const profil = req.get('X-Profile-Id');
  if (!profil || profil !== payment.clientId) throw erreur(403, 'Ce paiement appartient à un autre client');
}

// MS6 -> MS2: reads the booking with the customer's token. MS2 is found in Eureka and its instances
// are used in turn, so a second attempt reaches the other one when the first has just stopped.
async function lireReservation(id, authorization) {
  for (let essai = 1; ; essai++) {
    try {
      const url = resolveServiceUrl('VEHICLE-RENTAL-SERVICE', process.env.RENTAL_URL);
      const response = await fetch(`${url}/api/bookings/${id}`, {
        headers: { Authorization: authorization }, signal: AbortSignal.timeout(2500),
      });
      if (response.status < 500) return response;
    } catch (error) {
      console.warn(`[paiements] MS2 injoignable (essai ${essai}) : ${error.message}`);
    }
    if (essai === 2) throw erreur(503, 'Le service de location est indisponible : paiement non débité, réessayez');
  }
}

const router = Router();

// MS2 -> MS6 (OpenFeign): opens the payment of a booking. Body: PaymentRequest of MS2.
router.post('/', async (req, res) => {
  const { reservationId, clientId, montantLocation, caution = 0, description = null } = req.body || {};
  const montant = Number(montantLocation);
  const depot = Number(caution);
  if (!Number.isInteger(reservationId) || reservationId < 1 || clientId == null || String(clientId).trim() === ''
      || !Number.isFinite(montant) || montant <= 0 || !Number.isFinite(depot) || depot < 0) {
    throw erreur(400, 'reservationId, clientId et montantLocation (> 0) sont obligatoires');
  }
  // MS2 repeats the call when MS6 did not answer in time: the payment still waiting for this
  // booking and this customer is returned instead of opening a second one.
  const client = String(clientId).trim();
  const ouvert = await Payment.findOne({ where: { reservationId, clientId: client, statut: 'PENDING' } });
  const payment = ouvert || await Payment.create({ reservationId, clientId: client, montantLocation: montant,
    caution: depot, description: description == null ? null : String(description).slice(0, 255) });
  res.status(ouvert ? 200 : 201).json({ paiementId: payment.id });
});

// Payments of the connected customer, most recent first.
router.get('/', async (req, res) => {
  const profil = req.get('X-Profile-Id');
  if (!profil) throw erreur(403, 'Profil du client inconnu');
  const payments = await Payment.findAll({ where: { clientId: profil }, order: [['id', 'DESC']], limit: 100 });
  res.json(payments.map(vue));
});

// MS2 -> MS6 (OpenFeign): status of a payment; also read by its customer through the Gateway.
router.get('/:id', async (req, res) => {
  const payment = await trouver(req.params.id);
  if (req.get('X-Profile-Id')) exigerProprietaire(req, payment);
  res.json(vue(payment));
});

// The customer pays. MS6 first asks MS2 (with the customer's token) that the booking still waits
// for its payment, then publishes "payment.completed": MS2 confirms the booking when it consumes it.
router.post('/:id/pay', async (req, res) => {
  const payment = await trouver(req.params.id);
  exigerProprietaire(req, payment);
  if (payment.statut === 'REFUNDED' || payment.statut === 'CANCELLED') {
    throw erreur(409, 'Ce paiement est clos : la réservation a été annulée');
  }
  if (payment.statut === 'PENDING') {
    const methode = (req.body && req.body.methode) || 'CARTE';
    if (!['CARTE', 'E_DINAR', 'VIREMENT'].includes(methode)) {
      throw erreur(400, 'methode : CARTE, E_DINAR ou VIREMENT');
    }
    const booking = await lireReservation(payment.reservationId, req.get('Authorization') || '');
    const statutReservation = booking.ok ? (await booking.json()).statut : null;
    if (statutReservation !== 'EN_ATTENTE_PAIEMENT') {
      if (statutReservation === 'ANNULEE') await payment.update({ statut: 'CANCELLED' });
      throw erreur(409, "Cette réservation n'attend plus de paiement");
    }
    await payment.update({ statut: 'COMPLETED', cautionStatut: Number(payment.caution) > 0 ? 'BLOQUEE' : 'NON_BLOQUEE',
      methode, reference: `PAY-${randomUUID().slice(0, 8).toUpperCase()}`, payeLe: new Date() });
  }
  // Also sent again when an already paid payment is paid twice: MS2 ignores the duplicate, and a
  // confirmation lost while RabbitMQ was down is recovered this way.
  const publie = await publish(EXCHANGE, 'payment.completed',
    { reservationId: Number(payment.reservationId), paiementId: payment.id, occurredAt: new Date().toISOString() });
  res.json({ ...vue(payment), confirmationEnvoyee: publie });
});

// MS2 -> MS6 (OpenFeign): the booking was cancelled. A paid payment is refunded with its deposit,
// an unpaid one is closed. Calling it twice gives the same answer.
router.post('/:id/refund', async (req, res) => {
  const payment = await trouver(req.params.id);
  if (payment.statut === 'COMPLETED') {
    await payment.update({ statut: 'REFUNDED', cautionStatut: Number(payment.caution) > 0 ? 'LIBEREE' : 'NON_BLOQUEE' });
  } else if (payment.statut === 'PENDING') {
    await payment.update({ statut: 'CANCELLED' });
  }
  res.json({ paiementId: payment.id, statut: payment.statut });
});

// Async - damage.reported (MS2, check-out with damages): the deposit of the booking is kept.
async function dommageSignale(evt) {
  const payment = await Payment.findOne({
    where: { reservationId: evt.reservationId, clientId: String(evt.clientId), statut: 'COMPLETED' },
    order: [['id', 'DESC']],
  });
  const retenue = payment && Number(payment.caution) > 0;
  if (retenue) {
    await payment.update({ cautionStatut: 'RETENUE', motifRetenue: String(evt.dommages || '').slice(0, 1000) });
  }
  console.log('===========================');
  console.log('   NOUVELLE NOTIFICATION : damage.reported');
  console.log('===========================');
  console.log(`Reservation #${evt.reservationId} (vehicule #${evt.vehiculeId}, agence ${evt.agenceId}, client ${evt.clientId})`);
  console.log(`Dommages : ${evt.dommages}`);
  console.log(retenue ? `-> caution de ${Number(payment.caution)} TND retenue (paiement #${payment.id})`
    : '-> aucune caution a retenir pour cette reservation');
  console.log('===========================');
}

// Same exchange as MS2 and MS5 (topic, durable). The queue is durable: an event published while
// MS6 is stopped waits in RabbitMQ. A failed handling is retried once, then dropped.
async function setupPaiementsConsumers(channel) {
  const queue = 'paiements.damage-reported';
  await channel.assertExchange(EXCHANGE, 'topic', { durable: true });
  await channel.assertQueue(queue, { durable: true });
  await channel.bindQueue(queue, EXCHANGE, 'damage.reported');
  await channel.consume(queue, async (msg) => {
    if (!msg) return;
    let evt;
    try {
      evt = JSON.parse(msg.content.toString('utf8'));
    } catch {
      console.error(`[paiements] ${queue} : message illisible, ignore`);
      channel.nack(msg, false, false);
      return;
    }
    try {
      await dommageSignale(evt);
      channel.ack(msg);
    } catch (error) {
      const requeue = !msg.fields.redelivered;
      console.error(`[paiements] ${queue} : echec du traitement (${error.message})${requeue ? ', nouvel essai' : ', abandon'}`);
      channel.nack(msg, false, requeue);
    }
  });
  console.log(`[paiements] ecoute de la queue ${queue} (${EXCHANGE} / damage.reported)`);
}

module.exports = { router, setupPaiementsConsumers };
