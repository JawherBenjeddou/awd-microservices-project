const { Router } = require('express');
const { DataTypes, UniqueConstraintError } = require('sequelize');
const { sequelize } = require('../../config/db');
const { consume } = require('../../config/rabbitmq');
const { caller } = require('../../services/identity');
const { HttpError } = require('../../services/httpError');

// Notifications module (owner: Aziz Barhoumi). MS6 listens to the events the other services
// publish on RabbitMQ and turns each one into a notification for the user it concerns. Nothing
// is called synchronously: a service that publishes does not know this module exists.
const Notification = sequelize.define('Notification', {
  id: { type: DataTypes.INTEGER, autoIncrement: true, primaryKey: true },
  // Who reads it: a profile id of MS5 (events of MS1, MS2, MS4) or a Keycloak subject (MS3).
  destinataire: { type: DataTypes.STRING(64), allowNull: false },
  // Routing key of the event, e.g. "vente.annonce.vendue".
  type: { type: DataTypes.STRING(60), allowNull: false },
  titre: { type: DataTypes.STRING(120), allowNull: false },
  message: { type: DataTypes.STRING(600), allowNull: false },
  // Screen of the web client where the user finds what the notification is about.
  ecran: { type: DataTypes.STRING(20), allowNull: true },
  lue: { type: DataTypes.BOOLEAN, allowNull: false, defaultValue: false },
  // Id of the event and of its recipient: a redelivered event does not notify twice.
  evenementId: { type: DataTypes.STRING(160), allowNull: false, unique: true },
}, { tableName: 'notifications_notification', updatedAt: false, indexes: [{ fields: ['destinataire', 'lue'] }] });

function vue(n) {
  return { id: n.id, type: n.type, titre: n.titre, message: n.message, ecran: n.ecran, lue: n.lue, creeLe: n.createdAt };
}

function montant(value) {
  return Number(value).toLocaleString('en-US', { useGrouping: false, maximumFractionDigits: 2 });
}

// "2027-01-06T08:00:00" -> "06/01/2027 à 08:00", as the garage wrote it (no time zone).
function creneau(value) {
  const [date, heure = ''] = String(value || '').split('T');
  const [annee, mois, jour] = date.split('-');
  return jour ? `${jour}/${mois}/${annee}${heure ? ` à ${heure.slice(0, 5)}` : ''}` : 'date inconnue';
}

// Saves one notification. Also used by the Modération module of this service.
async function notifier({ destinataire, type, titre, message, ecran = null, evenementId }) {
  if (destinataire == null || String(destinataire).trim() === '') return null;
  const cible = String(destinataire).trim();
  try {
    const notification = await Notification.create({
      destinataire: cible, type, titre, message: String(message).slice(0, 600), ecran,
      evenementId: `${evenementId}:${cible}`.slice(0, 160),
    });
    console.log(`[notifications] ${type} -> ${cible} : ${titre}`);
    return notification;
  } catch (error) {
    if (error instanceof UniqueConstraintError) {
      console.log(`[notifications] evenement ${evenementId} deja traite pour ${cible}, ignore`);
      return null;
    }
    throw error;
  }
}

// ---- Sale events of MS1 (exchange autoworld.vente) ----
async function vente(evt, cle) {
  const base = { type: cle, evenementId: evt.evenementId };
  if (cle === 'vente.offre.creee') {
    await notifier({ ...base, destinataire: evt.vendeurId, ecran: 'Messages', titre: 'Nouvelle offre',
      message: `Un acheteur propose ${montant(evt.montant)} TND pour « ${evt.annonceTitre} ».` });
  } else if (cle === 'vente.offre.acceptee') {
    await notifier({ ...base, destinataire: evt.acheteurRetenuId, ecran: 'Marché', titre: 'Offre acceptée',
      message: `Le vendeur a accepté votre offre de ${montant(evt.montantAccepte)} TND pour « ${evt.annonceTitre} ».` });
    for (const refusee of evt.offresRefusees || []) {
      await notifier({ ...base, evenementId: `${evt.evenementId}:${refusee.offreId}`, destinataire: refusee.acheteurId,
        ecran: 'Marché', titre: 'Offre non retenue',
        message: `Votre offre de ${montant(refusee.montant)} TND pour « ${evt.annonceTitre} » n’a pas été retenue.` });
    }
  } else if (cle === 'vente.annonce.vendue') {
    await notifier({ ...base, destinataire: evt.acheteurId, ecran: 'Messages', titre: 'Achat confirmé',
      message: `« ${evt.annonceTitre} » est à vous pour ${montant(evt.prixVente)} TND.` });
    await notifier({ ...base, destinataire: evt.vendeurId, ecran: 'Marché', titre: 'Véhicule vendu',
      message: `« ${evt.annonceTitre} » est vendu pour ${montant(evt.prixVente)} TND.` });
  }
}

// ---- Workshop events of MS3 (exchange autoworld.repair) ----
// MS3 names its customer by the Keycloak subject. Only the steps the garage takes are notified.
const ETAPES = {
  QUOTED: ['Devis disponible', (evt) => `Le garage propose un devis${evt.quotedPrice == null ? '' : ` de ${montant(evt.quotedPrice)} ${evt.currency || 'TND'}`}. Acceptez-le ou refusez-le dans Atelier.`],
  IN_PROGRESS: ['Travaux démarrés', () => 'Le garage a commencé les travaux sur votre véhicule.'],
  COMPLETED: ['Réparation terminée', () => 'Votre véhicule est prêt. Vous pouvez publier un avis sur le garage.'],
  CANCELLED: ['Demande annulée', () => 'Votre demande de réparation a été annulée.'],
};

async function reparation(evt, cle) {
  const etape = ETAPES[evt.newStatus];
  if (!etape) return;
  await notifier({ destinataire: evt.customerId, type: cle, evenementId: evt.eventId, ecran: 'Atelier',
    titre: etape[0], message: etape[1](evt) });
}

async function rendezVous(evt, cle) {
  const rappel = cle === 'repair.appointment.reminder';
  await notifier({ destinataire: evt.customerId, type: cle, evenementId: evt.eventId, ecran: 'Atelier',
    titre: rappel ? 'Rappel de rendez-vous' : 'Rendez-vous annulé',
    message: rappel ? `Votre rendez-vous au garage est prévu le ${creneau(evt.scheduledAt)}.`
      : `Votre rendez-vous du ${creneau(evt.scheduledAt)} est annulé.` });
}

// ---- Platform events (exchange autoworld.events) ----
// PartOrderShipped comes from MS4, damage.reported from MS2, ListingRemoved from the Modération module.
async function commandeExpediee(evt, cle) {
  await notifier({ destinataire: evt.buyerId, type: cle, evenementId: evt.eventId, ecran: 'Pièces',
    titre: 'Commande expédiée',
    message: `Votre commande de pièces n° ${evt.orderId} est en route (suivi ${evt.trackingNumber}).` });
}

async function plateforme(evt, cle) {
  if (cle === 'damage.reported') {
    await notifier({ destinataire: evt.clientId, type: cle, evenementId: `damage-${evt.reservationId}`, ecran: 'Location',
      titre: 'Dommage constaté au retour',
      message: `Réservation n° ${evt.reservationId} : ${evt.dommages || 'dommage signalé par l’agence'}. Si une caution a été versée, elle est retenue.` });
  } else if (cle === 'ListingRemoved') {
    await notifier({ destinataire: evt.vendeurId, type: cle, evenementId: evt.eventId, ecran: 'Marché',
      titre: 'Annonce retirée par la modération',
      // The reason is the administrator's comment: its own final dot is not doubled.
      message: `« ${evt.titre || `Annonce n° ${evt.listingId}`} » a été retirée du marché${
        evt.motif ? ` : ${String(evt.motif).trim().replace(/[.!?\s]+$/, '')}` : ''}.` });
  }
}

// One durable queue per source. The queue of MS4 is also declared by that service, with the same
// name: what it published before this module started was waiting. The events of MS3 are read from
// a queue of this module: the two queues MS3 declares belong to the workshop notifications
// (repairNotifications.js), and a queue read by two consumers would give each event to one of them only.
async function setupNotificationsConsumers(channel) {
  const label = 'notifications';
  await consume(channel, { label, exchange: 'autoworld.vente', queue: 'ms6.notifications.vente',
    keys: ['vente.offre.creee', 'vente.offre.acceptee', 'vente.annonce.vendue'], handler: vente });
  await consume(channel, { label, exchange: 'autoworld.repair', queue: 'ms6.notifications.workshop',
    keys: ['repair.request.status-changed', 'repair.appointment.cancelled', 'repair.appointment.reminder'],
    handler: (evt, cle) => (cle === 'repair.request.status-changed' ? reparation(evt, cle) : rendezVous(evt, cle)) });
  await consume(channel, { label, exchange: 'autoworld.events', queue: 'ms6.notifications.parts',
    keys: ['PartOrderShipped'], handler: commandeExpediee });
  await consume(channel, { label, exchange: 'autoworld.events', queue: 'ms6.notifications.platform',
    keys: ['damage.reported', 'ListingRemoved'], handler: plateforme });
}

// ---- REST: mounted on /api/notifications ----
function destinataires(req) {
  const { identities } = caller(req);
  if (identities.length === 0) throw new HttpError(403, 'Utilisateur inconnu');
  return identities;
}

const router = Router({ caseSensitive: true });

// Notifications of the caller, most recent first. ?nonLues=true keeps the unread ones.
router.get('/', async (req, res) => {
  const where = { destinataire: destinataires(req) };
  if (req.query.nonLues === 'true') where.lue = false;
  const notifications = await Notification.findAll({ where, order: [['id', 'DESC']], limit: 100 });
  res.json(notifications.map(vue));
});

// Badge of the web client.
router.get('/unread-count', async (req, res) => {
  res.json({ nonLues: await Notification.count({ where: { destinataire: destinataires(req), lue: false } }) });
});

router.put('/read-all', async (req, res) => {
  const [modifiees] = await Notification.update({ lue: true }, { where: { destinataire: destinataires(req), lue: false } });
  res.json({ modifiees });
});

router.put('/:id/read', async (req, res) => {
  const notification = /^\d+$/.test(req.params.id)
    ? await Notification.findOne({ where: { id: Number(req.params.id), destinataire: destinataires(req) } }) : null;
  if (!notification) throw new HttpError(404, `Notification ${req.params.id} introuvable`);
  await notification.update({ lue: true });
  res.json(vue(notification));
});

module.exports = { router, setupNotificationsConsumers, notifier };
