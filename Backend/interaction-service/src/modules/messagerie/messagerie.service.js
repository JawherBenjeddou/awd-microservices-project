const { Op } = require('sequelize');
const { sequelize } = require('../../config/db');
const { HttpError } = require('../../services/httpError');
const { Conversation, Message, conversationDto, messageDto } = require('./models');
const venteClient = require('./venteClient');

// Listing statuses (MS1) where the car can no longer be discussed.
const ANNONCE_FERMEE = ['VENDUE', 'RETIREE'];
// Listing statuses (MS1) where the car is still on sale.
const ANNONCE_DISPONIBLE = ['PUBLIEE', 'RESERVEE'];

function entierPositif(value, name) {
  const number = Number(value);
  if (!Number.isInteger(number) || number <= 0) {
    throw new HttpError(400, `${name} doit etre un entier positif`);
  }
  return number;
}

function texte(value, name, max) {
  if (typeof value !== 'string' || value.trim() === '') {
    throw new HttpError(400, `${name} est obligatoire`);
  }
  if (value.length > max) {
    throw new HttpError(400, `${name} depasse ${max} caracteres`);
  }
  return value.trim();
}

function contexte(body) {
  const annonceId = entierPositif(body.annonceId, 'annonceId');
  const vendeurId = entierPositif(body.vendeurId, 'vendeurId');
  const acheteurId = entierPositif(body.acheteurId, 'acheteurId');
  const annonceTitre = texte(body.annonceTitre, 'annonceTitre', 150);
  if (vendeurId === acheteurId) {
    throw new HttpError(409, "Le vendeur ne peut pas ouvrir une conversation avec lui-meme");
  }
  return { annonceId, vendeurId, acheteurId, annonceTitre };
}

// The (listing, buyer) conversation, created on first contact.
async function ouvrirOuReprendre({ annonceId, annonceTitre, vendeurId, acheteurId }, transaction) {
  const [conversation, nouvelle] = await Conversation.findOrCreate({
    where: { annonceId, acheteurId },
    defaults: { annonceTitre, vendeurId },
    transaction,
  });
  return { conversation, nouvelle };
}

async function ajouterMessage(conversation, { auteurId, type, contenu, evenementId }, transaction) {
  const message = await Message.create(
    { conversationId: conversation.id, auteurId, type, contenu, evenementId },
    { transaction },
  );
  conversation.dernierMessageLe = message.createdAt;
  await conversation.save({ transaction });
  return message;
}

// Called by MS1 (sync feature 2, "contacter le vendeur"): opens the conversation, or returns the
// existing one, with an optional first message from the buyer.
async function ouvrirConversation(body) {
  const ctx = contexte(body);
  const premierMessage = body.premierMessage ? texte(body.premierMessage, 'premierMessage', 2000) : null;
  return sequelize.transaction(async (transaction) => {
    const { conversation, nouvelle } = await ouvrirOuReprendre(ctx, transaction);
    if (conversation.statut === 'ARCHIVEE') {
      throw new HttpError(409, "Conversation fermee : ce vehicule n'est plus en vente");
    }
    if (premierMessage) {
      await ajouterMessage(conversation, { auteurId: ctx.acheteurId, type: 'TEXTE', contenu: premierMessage }, transaction);
    }
    return { conversation: conversationDto(conversation), nouvelle };
  });
}

// AutoWorld message in the buyer/seller conversation (opened if needed). Used by MS1 (sync
// features 3 and 4) and by the RabbitMQ consumers. evenementId makes a redelivered event harmless.
// Returns null when the conversation is closed and siArchivee is 'ignorer' (consumers).
async function messageSysteme(body, { evenementId = null, siArchivee = 'erreur' } = {}) {
  const ctx = contexte(body);
  const contenu = texte(body.contenu, 'contenu', 2000);
  return sequelize.transaction(async (transaction) => {
    const { conversation } = await ouvrirOuReprendre(ctx, transaction);
    if (evenementId && (await Message.findOne({ where: { evenementId }, transaction }))) {
      console.log(`[messagerie] evenement ${evenementId} deja traite, ignore`);
      return conversationDto(conversation);
    }
    if (conversation.statut === 'ARCHIVEE') {
      if (siArchivee === 'ignorer') {
        return null;
      }
      throw new HttpError(409, "Conversation fermee : ce vehicule n'est plus en vente");
    }
    await ajouterMessage(conversation, { auteurId: null, type: 'SYSTEME', contenu, evenementId }, transaction);
    return conversationDto(conversation);
  });
}

async function trouverConversation(id) {
  const conversation = await Conversation.findByPk(entierPositif(id, 'id'));
  if (!conversation) {
    throw new HttpError(404, `Conversation ${id} introuvable`);
  }
  return conversation;
}

function verifierParticipant(conversation, userId) {
  if (userId !== Number(conversation.vendeurId) && userId !== Number(conversation.acheteurId)) {
    throw new HttpError(403, "Seuls l'acheteur et le vendeur participent a cette conversation");
  }
}

// MS6 sync function 1 (MS6 -> MS1): a participant writes a message. Before saving it, MS6 asks
// MS1 whether the listing is still on sale. If it was sold or withdrawn (or deleted), the
// conversation is closed and the message refused: nobody keeps negotiating a car that is gone.
async function envoyerMessage(conversationId, body, authorization) {
  const conversation = await trouverConversation(conversationId);
  const auteurId = entierPositif(body.auteurId, 'auteurId');
  const contenu = texte(body.contenu, 'contenu', 2000);
  verifierParticipant(conversation, auteurId);
  if (conversation.statut === 'ARCHIVEE') {
    throw new HttpError(409, "Conversation fermee : ce vehicule n'est plus en vente");
  }

  const annonce = await venteClient.trouverAnnonce(conversation.annonceId, authorization);
  if (!annonce || ANNONCE_FERMEE.includes(annonce.statut)) {
    conversation.statut = 'ARCHIVEE';
    await conversation.save();
    const statut = annonce ? annonce.statut : 'SUPPRIMEE';
    throw new HttpError(409, `L'annonce n'est plus disponible (statut ${statut}) : conversation fermee`);
  }
  if (annonce.titre !== conversation.annonceTitre) {
    conversation.annonceTitre = annonce.titre;
  }
  const message = await ajouterMessage(conversation, { auteurId, type: 'TEXTE', contenu });
  return messageDto(message);
}

// MS6 sync function 2 (MS6 -> MS1): the inbox of a user. Each conversation comes with the live
// state of its listing read from MS1 (status, price), so the user sees at once which cars are
// still on sale. If MS1 is down the inbox is still returned, with annonce = null and
// annonceDisponible = "INCONNU".
async function boiteDeReception(userIdParam, authorization) {
  const userId = entierPositif(userIdParam, 'userId');
  const conversations = await Conversation.findAll({
    where: { [Op.or]: [{ vendeurId: userId }, { acheteurId: userId }] },
    order: [['dernierMessageLe', 'DESC'], ['id', 'DESC']],
  });

  const annonceIds = [...new Set(conversations.map((c) => Number(c.annonceId)))];
  const annonces = new Map();
  await Promise.all(
    annonceIds.map(async (annonceId) => {
      try {
        annonces.set(annonceId, await venteClient.trouverAnnonce(annonceId, authorization));
      } catch (error) {
        annonces.set(annonceId, undefined);
      }
    }),
  );

  return Promise.all(
    conversations.map(async (conversation) => {
      const dernier = await Message.findOne({ where: { conversationId: conversation.id }, order: [['id', 'DESC']] });
      const annonce = annonces.get(Number(conversation.annonceId));
      let annonceDisponible = 'INCONNU';
      if (annonce !== undefined) {
        annonceDisponible = annonce !== null && ANNONCE_DISPONIBLE.includes(annonce.statut) ? 'OUI' : 'NON';
      }
      return {
        ...conversationDto(conversation),
        role: Number(conversation.vendeurId) === userId ? 'VENDEUR' : 'ACHETEUR',
        dernierMessage: dernier ? messageDto(dernier) : null,
        annonce: annonce ? { id: annonce.id, titre: annonce.titre, prix: annonce.prix, statut: annonce.statut } : null,
        annonceDisponible,
      };
    }),
  );
}

async function messages(conversationId, userIdParam) {
  const conversation = await trouverConversation(conversationId);
  verifierParticipant(conversation, entierPositif(userIdParam, 'userId'));
  const liste = await Message.findAll({ where: { conversationId: conversation.id }, order: [['id', 'ASC']] });
  return { conversation: conversationDto(conversation), messages: liste.map(messageDto) };
}

// Closes every conversation about a listing (async: vente.annonce.vendue).
async function fermerConversationsAnnonce(annonceId, contenuPour, evenementId) {
  const conversations = await Conversation.findAll({ where: { annonceId, statut: 'OUVERTE' } });
  for (const conversation of conversations) {
    await sequelize.transaction(async (transaction) => {
      const id = `${evenementId}:${conversation.id}`;
      if (!(await Message.findOne({ where: { evenementId: id }, transaction }))) {
        await ajouterMessage(
          conversation,
          { auteurId: null, type: 'SYSTEME', contenu: contenuPour(conversation), evenementId: id },
          transaction,
        );
      }
      conversation.statut = 'ARCHIVEE';
      await conversation.save({ transaction });
    });
  }
  return conversations.length;
}

module.exports = {
  ouvrirConversation,
  messageSysteme,
  envoyerMessage,
  boiteDeReception,
  messages,
  fermerConversationsAnnonce,
};
