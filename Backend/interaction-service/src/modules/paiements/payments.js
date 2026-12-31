const { Router } = require('express');
const { randomUUID } = require('crypto');
const { DataTypes } = require('sequelize');
const { sequelize } = require('../../config/db');
const { publish, consume } = require('../../config/rabbitmq');
const { resolveServiceUrl } = require('../../services/serviceDiscovery');

// Paiements module (owner: Jihen Bjaoui). MS2 (vehicle-rental-service) opens one payment per
// booking with OpenFeign; the customer pays it from the web client; MS2 learns it through the
// RabbitMQ event "payment.completed". The payment is simulated: no bank is called.
// MS4 (spare-parts-service) pays its parts orders the same way: objet = PIECES, and the event is
// "PaymentCompleted", the contract its consumer reads.
const EXCHANGE = 'autoworld.events';
const MS4 = 'SPARE-PARTS-SERVICE';

const Payment = sequelize.define('Payment', {
  id: { type: DataTypes.INTEGER, autoIncrement: true, primaryKey: true },
  // What is paid: a booking of MS2 (LOCATION) or a parts order of MS4 (PIECES).
  objet: { type: DataTypes.ENUM('LOCATION', 'PIECES'), allowNull: false, defaultValue: 'LOCATION' },
  // Booking of MS2. Not unique: a new payment is opened if an older one is already closed.
  reservationId: { type: DataTypes.BIGINT, allowNull: true },
  // Parts order of MS4, when objet = PIECES.
  commandeId: { type: DataTypes.BIGINT, allowNull: true },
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

// sequelize.sync() creates a missing table but never alters one: a database created before parts
// orders could be paid receives its two columns here. Called once at startup, after sync().
async function preparerTable() {
  const table = sequelize.getQueryInterface();
  const colonnes = await table.describeTable(Payment.tableName);
  if (!colonnes.objet) {
    await table.addColumn(Payment.tableName, 'objet',
      { type: DataTypes.ENUM('LOCATION', 'PIECES'), allowNull: false, defaultValue: 'LOCATION' });
  }
  if (!colonnes.commandeId) {
    await table.addColumn(Payment.tableName, 'commandeId', { type: DataTypes.BIGINT, allowNull: true });
  }
  // Checked on its own: a start interrupted after the column above was added still ends here.
  if (colonnes.reservationId.allowNull === false) {
    await table.changeColumn(Payment.tableName, 'reservationId', { type: DataTypes.BIGINT, allowNull: true });
  }
}

// Changes a payment only if it still has the status that was read. Two requests on the same payment
// (the customer pays while the order is being cancelled) cannot both win: the second one changes
// nothing and gets false. The payment then holds what the database contains.
async function passer(payment, depuis, valeurs) {
  const [modifies] = await Payment.update(valeurs, { where: { id: payment.id, statut: depuis } });
  await payment.reload();
  return modifies === 1;
}

// The booking or the order no longer waits for its payment. Cancelled: the payment is closed.
// Otherwise it may have been paid a moment ago by another request of the same customer (a double
// click): true tells the caller to answer with the payment already stored, as it does when the
// second request is read after the first one has ended.
async function dejaRegle(payment, annule) {
  if (annule) {
    await passer(payment, 'PENDING', { statut: 'CANCELLED' });
    return false;
  }
  await payment.reload();
  return payment.statut === 'COMPLETED';
}

function erreur(status, message) {
  return Object.assign(new Error(message), { status });
}

function vue(p) {
  const montantLocation = Number(p.montantLocation);
  const caution = Number(p.caution);
  return {
    paiementId: p.id,
    objet: p.objet,
    reservationId: p.reservationId == null ? null : Number(p.reservationId),
    commandeId: p.commandeId == null ? null : Number(p.commandeId),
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

// MS6 -> MS4, with the token of the customer: the order must still wait for its payment.
async function verifierCommande(payment, authorization) {
  const indisponible = () => erreur(503, 'Le service des pièces est indisponible : paiement non débité, réessayez');
  let order;
  try {
    const url = resolveServiceUrl(MS4, process.env.PARTS_URL);
    order = await fetch(`${url}/api/parts-orders/${payment.commandeId}`, {
      headers: { Authorization: authorization || '' }, signal: AbortSignal.timeout(4000),
    });
  } catch {
    throw indisponible();
  }
  if (order.status >= 500) throw indisponible();
  const statutCommande = order.ok ? (await order.json()).statut : null;
  if (statutCommande !== 'EN_ATTENTE_PAIEMENT') {
    if (await dejaRegle(payment, statutCommande === 'ANNULEE')) return;
    throw erreur(409, "Cette commande n'attend plus de paiement");
  }
}

// MS4 -> MS6 (OpenFeign): opens the payment of a parts order. Body: {commandeId, clientId, montant}.
async function ouvrirPourCommande(body, res) {
  const { commandeId, clientId, description = null } = body;
  const montant = Number(body.montant);
  if (!Number.isInteger(commandeId) || commandeId < 1 || clientId == null || String(clientId).trim() === ''
      || !Number.isFinite(montant) || montant <= 0) {
    throw erreur(400, 'commandeId, clientId et montant (> 0) sont obligatoires');
  }
  // Same rule as for a booking: a repeated call returns the payment that is still waiting.
  const client = String(clientId).trim();
  const ouvert = await Payment.findOne({ where: { objet: 'PIECES', commandeId, clientId: client, statut: 'PENDING' } });
  const payment = ouvert || await Payment.create({ objet: 'PIECES', commandeId, clientId: client,
    montantLocation: montant, caution: 0, description: description == null ? null : String(description).slice(0, 255) });
  res.status(ouvert ? 200 : 201).json({ paiementId: payment.id, statut: payment.statut });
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

// The Gateway names these paths in lower case to keep "refund" for MS2 and MS4: they are matched as written.
const router = Router({ caseSensitive: true });

// MS2 -> MS6 (OpenFeign): opens the payment of a booking. Body: PaymentRequest of MS2.
// MS4 -> MS6 (OpenFeign): a body with "commandeId" opens the payment of a parts order.
router.post('/', async (req, res) => {
  if (req.body && req.body.commandeId !== undefined) return ouvrirPourCommande(req.body, res);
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
  const clos = () => erreur(409, payment.objet === 'PIECES'
    ? 'Ce paiement est clos : la commande a été annulée'
    : 'Ce paiement est clos : la réservation a été annulée');
  if (payment.statut === 'REFUNDED' || payment.statut === 'CANCELLED') throw clos();
  if (payment.statut === 'PENDING') {
    const methode = (req.body && req.body.methode) || 'CARTE';
    if (!['CARTE', 'E_DINAR', 'VIREMENT'].includes(methode)) {
      throw erreur(400, 'methode : CARTE, E_DINAR ou VIREMENT');
    }
    if (payment.objet === 'PIECES') {
      await verifierCommande(payment, req.get('Authorization'));
    } else {
      const booking = await lireReservation(payment.reservationId, req.get('Authorization') || '');
      const statutReservation = booking.ok ? (await booking.json()).statut : null;
      if (statutReservation !== 'EN_ATTENTE_PAIEMENT' && !(await dejaRegle(payment, statutReservation === 'ANNULEE'))) {
        throw erreur(409, "Cette réservation n'attend plus de paiement");
      }
    }
    const paye = await passer(payment, 'PENDING', { statut: 'COMPLETED',
      cautionStatut: Number(payment.caution) > 0 ? 'BLOQUEE' : 'NON_BLOQUEE',
      methode, reference: `PAY-${randomUUID().slice(0, 8).toUpperCase()}`, payeLe: new Date() });
    // Closed in the meantime by a cancellation: nothing is debited. Paid in the meantime by the
    // same customer (double click): the payment already stored is the answer.
    if (!paye && payment.statut !== 'COMPLETED') throw clos();
  }
  // Also sent again when an already paid payment is paid twice: MS2 ignores the duplicate, and a
  // confirmation lost while RabbitMQ was down is recovered this way.
  // A parts order: MS4 reads {eventId, version, orderId, paymentId, amount} and wants to know who paid.
  const publie = payment.objet === 'PIECES'
    ? await publish(EXCHANGE, 'PaymentCompleted',
      { eventId: `payment-${payment.id}`, version: 1, orderId: Number(payment.commandeId), paymentId: payment.id,
        amount: Number(payment.montantLocation), occurredAt: new Date().toISOString() },
      { 'x-actor-sub': req.get('X-User-Id') || `profil-${payment.clientId}` })
    : await publish(EXCHANGE, 'payment.completed',
      { reservationId: Number(payment.reservationId), paiementId: payment.id, occurredAt: new Date().toISOString() });
  res.json({ ...vue(payment), confirmationEnvoyee: publie });
});

// MS2 -> MS6 (OpenFeign): the booking was cancelled. A paid payment is refunded with its deposit,
// an unpaid one is closed. Calling it twice gives the same answer.
router.post('/:id/refund', async (req, res) => {
  const payment = await trouver(req.params.id);
  // A second look when the customer paid between the read and the write: the payment is then refunded.
  for (let essai = 0; essai < 2; essai += 1) {
    if (payment.statut === 'COMPLETED') {
      if (await passer(payment, 'COMPLETED',
        { statut: 'REFUNDED', cautionStatut: Number(payment.caution) > 0 ? 'LIBEREE' : 'NON_BLOQUEE' })) break;
    } else if (payment.statut === 'PENDING') {
      if (await passer(payment, 'PENDING', { statut: 'CANCELLED' })) break;
    } else {
      break;
    }
  }
  if (payment.statut === 'PENDING' || payment.statut === 'COMPLETED') {
    throw erreur(409, 'Paiement modifié au même moment : réessayez');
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
  await consume(channel, { label: 'paiements', exchange: EXCHANGE, queue: 'paiements.damage-reported',
    keys: ['damage.reported'], handler: dommageSignale });
}

module.exports = { router, setupPaiementsConsumers, preparerTable };
