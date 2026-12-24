const { DataTypes } = require('sequelize');
const { sequelize } = require('../../config/db');

// One conversation per (listing, buyer): the buyer and the seller talk about one car.
const Conversation = sequelize.define(
  'Conversation',
  {
    id: { type: DataTypes.INTEGER, autoIncrement: true, primaryKey: true },
    annonceId: { type: DataTypes.BIGINT, allowNull: false },
    annonceTitre: { type: DataTypes.STRING(150), allowNull: false },
    vendeurId: { type: DataTypes.BIGINT, allowNull: false },
    acheteurId: { type: DataTypes.BIGINT, allowNull: false },
    // ARCHIVEE: the car was sold or withdrawn, nobody can write any more.
    statut: { type: DataTypes.ENUM('OUVERTE', 'ARCHIVEE'), allowNull: false, defaultValue: 'OUVERTE' },
    dernierMessageLe: { type: DataTypes.DATE, allowNull: true },
  },
  {
    tableName: 'messagerie_conversation',
    indexes: [{ unique: true, fields: ['annonceId', 'acheteurId'] }],
  },
);

const Message = sequelize.define(
  'Message',
  {
    id: { type: DataTypes.INTEGER, autoIncrement: true, primaryKey: true },
    // null for a SYSTEME message written by AutoWorld.
    auteurId: { type: DataTypes.BIGINT, allowNull: true },
    type: { type: DataTypes.ENUM('TEXTE', 'SYSTEME'), allowNull: false, defaultValue: 'TEXTE' },
    contenu: { type: DataTypes.TEXT, allowNull: false },
    // Id of the RabbitMQ event that produced this message: a redelivered event is ignored.
    evenementId: { type: DataTypes.STRING(80), allowNull: true, unique: true },
  },
  {
    tableName: 'messagerie_message',
    updatedAt: false,
  },
);

Conversation.hasMany(Message, { as: 'messages', foreignKey: { name: 'conversationId', allowNull: false }, onDelete: 'CASCADE' });
Message.belongsTo(Conversation, { foreignKey: { name: 'conversationId', allowNull: false } });

// MySQL BIGINT can come back as a string: always expose numbers.
function conversationDto(conversation) {
  return {
    id: conversation.id,
    annonceId: Number(conversation.annonceId),
    annonceTitre: conversation.annonceTitre,
    vendeurId: Number(conversation.vendeurId),
    acheteurId: Number(conversation.acheteurId),
    statut: conversation.statut,
    dernierMessageLe: conversation.dernierMessageLe,
    creeLe: conversation.createdAt,
  };
}

function messageDto(message) {
  return {
    id: message.id,
    conversationId: message.conversationId,
    auteurId: message.auteurId === null ? null : Number(message.auteurId),
    type: message.type,
    contenu: message.contenu,
    envoyeLe: message.createdAt,
  };
}

module.exports = { Conversation, Message, conversationDto, messageDto };
