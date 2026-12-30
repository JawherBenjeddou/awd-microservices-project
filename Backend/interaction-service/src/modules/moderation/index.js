const { Router } = require('express');
const { DataTypes, fn, col } = require('sequelize');
const { sequelize } = require('../../config/db');
const { publish } = require('../../config/rabbitmq');
const { caller, requireProfile, requireAdmin } = require('../../services/identity');
const { HttpError } = require('../../services/httpError');
const { trouverAnnonce } = require('../messagerie/venteClient');
const { notifier } = require('../notifications');

// Modération module (owner: Nader Ayedi). A user reports a listing of MS1; an administrator
// decides. Removing the listing is not a call to MS1: MS6 publishes "ListingRemoved" and each
// service applies it (MS1 withdraws the listing, MS4 deactivates the part offers taken from that
// vehicle, the Notifications module tells the seller).
const EXCHANGE = 'autoworld.events';
const MOTIFS = ['FRAUDE', 'PRIX_ABUSIF', 'CONTENU_INAPPROPRIE', 'DOUBLON', 'VEHICULE_INDISPONIBLE', 'AUTRE'];
const LIBELLES = {
  FRAUDE: 'annonce frauduleuse', PRIX_ABUSIF: 'prix abusif', CONTENU_INAPPROPRIE: 'contenu inapproprié',
  DOUBLON: 'annonce en double', VEHICULE_INDISPONIBLE: 'véhicule indisponible', AUTRE: 'non conforme aux règles',
};
// A listing in one of these statuses of MS1 has already left the market.
const HORS_LIGNE = ['VENDUE', 'RETIREE'];

const Report = sequelize.define('Report', {
  id: { type: DataTypes.INTEGER, autoIncrement: true, primaryKey: true },
  // Listing of MS1, with what the administrator needs to decide without opening it.
  annonceId: { type: DataTypes.BIGINT, allowNull: false },
  annonceTitre: { type: DataTypes.STRING(150), allowNull: false },
  vendeurId: { type: DataTypes.BIGINT, allowNull: false },
  // Profile id (MS5) of the user who reports.
  auteurId: { type: DataTypes.STRING(64), allowNull: false },
  motif: { type: DataTypes.ENUM(...MOTIFS), allowNull: false },
  description: { type: DataTypes.STRING(500), allowNull: true },
  statut: { type: DataTypes.ENUM('EN_ATTENTE', 'ACCEPTE', 'REJETE'), allowNull: false, defaultValue: 'EN_ATTENTE' },
  // Decision of the administrator.
  commentaire: { type: DataTypes.STRING(500), allowNull: true },
  decideParId: { type: DataTypes.STRING(64), allowNull: true },
  decideLe: { type: DataTypes.DATE, allowNull: true },
}, { tableName: 'moderation_report', indexes: [{ fields: ['statut'] }, { fields: ['annonceId'] }, { fields: ['auteurId'] }] });

function vue(r) {
  return {
    id: r.id,
    annonceId: Number(r.annonceId),
    annonceTitre: r.annonceTitre,
    vendeurId: Number(r.vendeurId),
    auteurId: r.auteurId,
    motif: r.motif,
    description: r.description,
    statut: r.statut,
    commentaire: r.commentaire,
    decideLe: r.decideLe,
    creeLe: r.createdAt,
  };
}

async function trouver(id) {
  const report = /^\d+$/.test(id) ? await Report.findByPk(Number(id)) : null;
  if (!report) throw new HttpError(404, `Signalement ${id} introuvable`);
  return report;
}

function texte(value, max) {
  if (value == null || String(value).trim() === '') return null;
  if (typeof value !== 'string' || value.length > max) throw new HttpError(400, `Texte de ${max} caractères au plus`);
  return value.trim();
}

const reports = Router({ caseSensitive: true });

// A user reports a listing. MS6 asks MS1 (with the token of the user) that the listing exists
// and is still on the market, and keeps its title and its seller.
reports.post('/', async (req, res) => {
  const { profileId } = requireProfile(req);
  const { annonceId, motif } = req.body || {};
  if (!Number.isInteger(annonceId) || annonceId < 1 || !MOTIFS.includes(motif)) {
    throw new HttpError(400, `annonceId et motif (${MOTIFS.join(', ')}) sont obligatoires`);
  }
  const description = texte(req.body.description, 500);
  const annonce = await trouverAnnonce(annonceId, req.get('Authorization') || '');
  if (!annonce) throw new HttpError(404, `Annonce ${annonceId} introuvable`);
  if (HORS_LIGNE.includes(annonce.statut)) throw new HttpError(409, "Cette annonce n'est plus en ligne");
  if (String(annonce.vendeurId) === profileId) throw new HttpError(409, 'Vous ne pouvez pas signaler votre propre annonce');
  if (await Report.findOne({ where: { annonceId, auteurId: profileId, statut: 'EN_ATTENTE' } })) {
    throw new HttpError(409, 'Vous avez déjà signalé cette annonce : votre signalement est en cours de traitement');
  }
  const report = await Report.create({ annonceId, annonceTitre: String(annonce.titre).slice(0, 150),
    vendeurId: annonce.vendeurId, auteurId: profileId, motif, description });
  res.status(201).json(vue(report));
});

// The administrator sees every report (?statut=EN_ATTENTE to keep the open ones); a user sees their own.
reports.get('/', async (req, res) => {
  const who = caller(req);
  const where = {};
  if (!who.admin) where.auteurId = requireProfile(req).profileId;
  if (req.query.statut) {
    if (!['EN_ATTENTE', 'ACCEPTE', 'REJETE'].includes(req.query.statut)) {
      throw new HttpError(400, 'statut : EN_ATTENTE, ACCEPTE ou REJETE');
    }
    where.statut = req.query.statut;
  }
  const liste = await Report.findAll({ where, order: [['id', 'DESC']], limit: 200 });
  res.json(liste.map(vue));
});

// Decision of an administrator: RETIRER withdraws the listing from the platform, REJETER keeps it.
reports.put('/:id/decision', async (req, res) => {
  const admin = requireAdmin(req);
  const { decision } = req.body || {};
  if (!['RETIRER', 'REJETER'].includes(decision)) throw new HttpError(400, 'decision : RETIRER ou REJETER');
  const commentaire = texte(req.body.commentaire, 500);
  const { id, annonceId } = await trouver(req.params.id);
  const decide = { commentaire, decideParId: admin.profileId || admin.userId, decideLe: new Date() };

  // The open reports of the listing are locked, always in the same order, until the decision is
  // saved: a second administrator deciding at the same moment waits, then finds the report handled.
  const clos = await sequelize.transaction(async (transaction) => {
    const ouverts = await Report.findAll({ where: { annonceId, statut: 'EN_ATTENTE' }, order: [['id', 'ASC']],
      transaction, lock: transaction.LOCK.UPDATE });
    const report = ouverts.find((ouvert) => ouvert.id === id);
    if (!report) throw new HttpError(409, 'Ce signalement a déjà été traité');

    if (decision === 'REJETER') {
      await report.update({ ...decide, statut: 'REJETE' }, { transaction });
      return [report];
    }
    // Published before the decision is saved: without RabbitMQ the listing would stay on the market,
    // so nothing is saved and the administrator tries again. The event id is the same on a retry.
    const publie = await publish(EXCHANGE, 'ListingRemoved', {
      eventId: `report-${report.id}`, version: 1, listingId: Number(report.annonceId),
      vendeurId: Number(report.vendeurId), titre: report.annonceTitre,
      motif: commentaire || LIBELLES[report.motif], occurredAt: new Date().toISOString(),
    }, { 'x-actor-sub': admin.userId || `profil-${admin.profileId}` });
    if (!publie) throw new HttpError(503, 'RabbitMQ est indisponible : décision non enregistrée, réessayez');
    // Every open report about this listing is answered by the same decision.
    for (const ouvert of ouverts) {
      await ouvert.update({ ...decide, statut: 'ACCEPTE' }, { transaction });
    }
    return ouverts;
  });

  // Told once the decision is saved.
  for (const report of clos) {
    await notifier({ destinataire: report.auteurId, type: 'moderation.signalement', ecran: 'Marché',
      evenementId: `report-${report.id}`, ...(decision === 'REJETER'
        ? { titre: 'Signalement examiné', message: `Après vérification, « ${report.annonceTitre} » reste en ligne.` }
        : { titre: 'Signalement accepté',
          message: `« ${report.annonceTitre} » a été retirée du marché. Merci de votre vigilance.` }) });
  }
  const report = clos.find((ferme) => ferme.id === id);
  res.json(decision === 'REJETER' ? vue(report)
    : { ...vue(report), signalementsClos: clos.length, evenementPublie: true });
});

// ---- Statistics of the shared service, for the administrator. Mounted on /api/admin. ----
// Each module owns its tables; this reads them through the models registered on the connection.
async function compter(model, where = {}) {
  return sequelize.models[model].count({ where });
}

const admin = Router({ caseSensitive: true });

admin.get('/stats', async (req, res) => {
  requireAdmin(req);
  const { Review, Payment } = sequelize.models;
  const [avis, encaisse] = await Promise.all([
    Review.findOne({ attributes: [[fn('COUNT', col('rating')), 'total'], [fn('AVG', col('rating')), 'moyenne']], raw: true }),
    Payment.findOne({ where: { statut: 'COMPLETED' },
      attributes: [[fn('SUM', col('montantLocation')), 'montant']], raw: true }),
  ]);
  res.json({
    messagerie: {
      conversations: await compter('Conversation'),
      ouvertes: await compter('Conversation', { statut: 'OUVERTE' }),
      messages: await compter('Message'),
    },
    paiements: {
      total: await compter('Payment'),
      enAttente: await compter('Payment', { statut: 'PENDING' }),
      payes: await compter('Payment', { statut: 'COMPLETED' }),
      rembourses: await compter('Payment', { statut: 'REFUNDED' }),
      annules: await compter('Payment', { statut: 'CANCELLED' }),
      locations: await compter('Payment', { objet: 'LOCATION' }),
      commandesDePieces: await compter('Payment', { objet: 'PIECES' }),
      montantEncaisse: Number(Number(encaisse.montant || 0).toFixed(2)),
    },
    avis: {
      total: Number(avis.total),
      noteMoyenne: avis.moyenne == null ? null : Number(Number(avis.moyenne).toFixed(2)),
    },
    notifications: {
      total: await compter('Notification'),
      nonLues: await compter('Notification', { lue: false }),
    },
    signalements: {
      total: await compter('Report'),
      enAttente: await compter('Report', { statut: 'EN_ATTENTE' }),
      acceptes: await compter('Report', { statut: 'ACCEPTE' }),
      rejetes: await compter('Report', { statut: 'REJETE' }),
    },
  });
});

module.exports = { reports, admin };
