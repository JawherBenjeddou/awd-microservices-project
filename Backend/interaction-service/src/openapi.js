const { version } = require('./config/env');

// OpenAPI document of MS6, served on /v3/api-docs like springdoc does for the Spring Boot services.
// The Gateway lists it in its Swagger portal. The server is "/": "Try it out" calls the routes of
// the Gateway, which validates the token and writes the identity headers MS6 trusts.
const json = (schema) => ({ content: { 'application/json': { schema } } });
const ref = (name) => ({ $ref: `#/components/schemas/${name}` });
const list = (name) => ({ type: 'array', items: ref(name) });
const ok = (description, schema) => ({ description, ...(schema ? json(schema) : {}) });
const error = (description) => ({ description, ...json(ref('Erreur')) });
const id = (description, format = 'integer') => ({
  name: 'id', in: 'path', required: true, description, schema: format === 'uuid' ? { type: 'string', format } : { type: format },
});
const body = (schema) => ({ required: true, ...json(schema) });
const text = (maxLength) => ({ type: 'string', maxLength });
const date = { type: 'string', format: 'date-time' };
const amount = { type: 'number', example: 285.0 };

const INTERNE = 'Appel interne entre microservices (OpenFeign) : la Gateway le refuse à un navigateur (403).';

module.exports = {
  openapi: '3.0.1',
  info: {
    title: 'AutoWorld - Interactions (MS6)',
    version,
    description: [
      'API REST du microservice partagé MS6 (Node.js, Express, Sequelize, RabbitMQ) : messagerie, paiements simulés,',
      'avis, notifications, signalements, modération et statistiques.',
      'Authorize : coller un jeton d\'accès Keycloak du realm autoworld. La Gateway le valide et transmet à MS6',
      'le profil, le sujet et les rôles de l\'appelant.',
      'Equipe : Jawher BENJEDDOU (messagerie), Jihen BJAOUI (paiements), Azmi GHABI (avis et notifications de l\'atelier),',
      'Aziz BARHOUMI (notifications), Nader AYEDI (modération).',
    ].join('\n'),
  },
  servers: [{ url: '/', description: 'Origine de la documentation (Gateway)' }],
  security: [{ keycloak: [] }],
  tags: [
    { name: 'Messagerie', description: 'Conversations entre un acheteur et un vendeur à propos d\'une annonce de MS1' },
    { name: 'Paiements', description: 'Paiement simulé d\'une réservation de MS2 ou d\'une commande de pièces de MS4' },
    { name: 'Avis', description: 'Avis sur un garage après un rendez-vous terminé de MS3' },
    { name: 'Notifications', description: 'Notifications créées à partir des événements RabbitMQ des autres services' },
    { name: 'Notifications de l\'atelier', description: 'Événements RabbitMQ de MS3 gardés pour le client : statut d\'une réparation, rappel et annulation d\'un rendez-vous' },
    { name: 'Modération', description: 'Signalement d\'une annonce, décision de l\'administrateur et statistiques' },
  ],
  paths: {
    '/api/interactions/messagerie/conversations': {
      get: {
        tags: ['Messagerie'], summary: 'Lister mes conversations',
        description: 'Chaque conversation porte le rôle de l\'appelant et l\'état actuel de l\'annonce, lu dans MS1.',
        responses: { 200: ok('Conversations de l\'appelant', list('Conversation')), 400: error('Profil absent du jeton') },
      },
      post: {
        tags: ['Messagerie'], summary: 'Ouvrir une conversation (appelé par MS1)', description: INTERNE,
        requestBody: body({
          type: 'object', required: ['annonceId', 'annonceTitre', 'vendeurId', 'acheteurId'],
          properties: { annonceId: { type: 'integer' }, annonceTitre: text(150), vendeurId: { type: 'integer' },
            acheteurId: { type: 'integer' }, premierMessage: text(2000) },
        }),
        responses: { 201: ok('Conversation créée'), 200: ok('Conversation existante'), 403: error('Appel venu d\'un navigateur'),
          409: error('Conversation fermée : le véhicule n\'est plus en vente') },
      },
    },
    '/api/interactions/messagerie/conversations/systeme': {
      post: {
        tags: ['Messagerie'], summary: 'Écrire un message système dans une conversation (appelé par MS1)',
        description: 'Appel interne de MS1 (OpenFeign), pour une inspection demandée ou une offre acceptée. '
          + 'La Gateway n\'expose pas ce chemin : un navigateur reçoit 404.',
        requestBody: body({
          type: 'object', required: ['annonceId', 'annonceTitre', 'vendeurId', 'acheteurId', 'contenu'],
          properties: { annonceId: { type: 'integer' }, annonceTitre: text(150), vendeurId: { type: 'integer' },
            acheteurId: { type: 'integer' }, contenu: text(2000) },
        }),
        responses: { 201: ok('Message ajouté ; la conversation est renvoyée', ref('Conversation')),
          400: error('Champ manquant ou invalide'), 409: error('Conversation fermée : le véhicule n\'est plus en vente') },
      },
    },
    '/api/interactions/messagerie/conversations/{id}/messages': {
      parameters: [id('Identifiant de la conversation')],
      get: {
        tags: ['Messagerie'], summary: 'Lire les messages d\'une conversation',
        responses: { 200: ok('Conversation et ses messages'), 403: error('L\'appelant ne participe pas à la conversation'),
          404: error('Conversation introuvable') },
      },
      post: {
        tags: ['Messagerie'], summary: 'Écrire dans une conversation',
        description: 'MS6 demande à MS1 si l\'annonce est encore en vente : sinon la conversation est archivée et le message refusé.',
        requestBody: body({ type: 'object', required: ['contenu'], properties: { contenu: text(2000) } }),
        responses: { 201: ok('Message enregistré', ref('Message')), 403: error('L\'appelant ne participe pas à la conversation'),
          409: error('Conversation archivée'), 503: error('MS1 indisponible') },
      },
    },
    '/api/payments': {
      get: {
        tags: ['Paiements'], summary: 'Lister mes paiements',
        responses: { 200: ok('Paiements de l\'appelant, les plus récents d\'abord', list('Paiement')), 403: error('Profil inconnu') },
      },
      post: {
        tags: ['Paiements'], summary: 'Ouvrir un paiement (appelé par MS2 et MS4)',
        description: `${INTERNE} MS2 envoie reservationId, montantLocation et caution ; MS4 envoie commandeId et montant. `
          + 'Répéter l\'appel rend le paiement encore en attente.',
        requestBody: body({
          type: 'object', required: ['clientId'],
          properties: { reservationId: { type: 'integer' }, montantLocation: amount, caution: amount,
            commandeId: { type: 'integer' }, montant: amount, clientId: { type: 'string' }, description: text(255) },
        }),
        responses: { 201: ok('Paiement ouvert'), 200: ok('Paiement déjà ouvert'), 400: error('Champs obligatoires absents'),
          403: error('Appel venu d\'un navigateur') },
      },
    },
    '/api/payments/{id}': {
      parameters: [id('Identifiant du paiement')],
      get: {
        tags: ['Paiements'], summary: 'Consulter un paiement',
        responses: { 200: ok('Paiement', ref('Paiement')), 403: error('Paiement d\'un autre client'), 404: error('Paiement introuvable') },
      },
    },
    '/api/payments/{id}/pay': {
      parameters: [id('Identifiant du paiement')],
      post: {
        tags: ['Paiements'], summary: 'Payer',
        description: 'MS6 vérifie auprès de MS2 ou de MS4, avec le jeton du client, que la réservation ou la commande attend '
          + 'encore son paiement, puis publie payment.completed (MS2) ou PaymentCompleted (MS4) sur RabbitMQ.',
        requestBody: body({ type: 'object', properties: { methode: { type: 'string', enum: ['CARTE', 'E_DINAR', 'VIREMENT'] } } }),
        responses: { 200: ok('Paiement réglé', ref('Paiement')), 400: error('Méthode inconnue'), 403: error('Paiement d\'un autre client'),
          404: error('Paiement introuvable'), 409: error('Réservation ou commande annulée, ou paiement clos'),
          503: error('MS2 ou MS4 indisponible : rien n\'est débité') },
      },
    },
    '/api/payments/{id}/refund': {
      parameters: [id('Identifiant du paiement')],
      post: {
        tags: ['Paiements'], summary: 'Rembourser ou fermer un paiement (appelé par MS2 et MS4)', description: INTERNE,
        responses: { 200: ok('Paiement remboursé s\'il était réglé, fermé sinon'), 403: error('Appel venu d\'un navigateur'),
          404: error('Paiement introuvable') },
      },
    },
    '/api/reviews': {
      post: {
        tags: ['Avis'], summary: 'Publier un avis sur un garage',
        description: 'MS6 demande à MS3 que le rendez-vous est terminé et appartient à l\'appelant, puis publie review.posted : '
          + 'MS5 recalcule la note du professionnel.',
        requestBody: body({
          type: 'object', required: ['appointmentId', 'rating'],
          properties: { appointmentId: { type: 'string', format: 'uuid' }, rating: { type: 'integer', minimum: 1, maximum: 5 },
            comment: text(500) },
        }),
        responses: { 201: ok('Avis enregistré'), 400: ok('Note ou rendez-vous invalide'), 403: ok('Rendez-vous d\'un autre client'),
          409: error('Avis déjà publié pour ce rendez-vous'), 503: ok('MS3 indisponible') },
      },
    },
    '/api/reviews/garages/{id}': {
      parameters: [id('Identifiant public du garage (MS5)', 'uuid')],
      get: { tags: ['Avis'], summary: 'Lire les avis d\'un garage', responses: { 200: ok('Cinquante avis les plus récents', list('Avis')) } },
    },
    '/api/reviews/garages/{id}/summary': {
      parameters: [id('Identifiant public du garage (MS5)', 'uuid')],
      get: {
        tags: ['Avis'], summary: 'Nombre d\'avis et note moyenne d\'un garage (lu par MS3)',
        responses: { 200: ok('Synthèse', { type: 'object', properties: { garageId: { type: 'string' }, count: { type: 'integer' },
          averageRating: { type: 'number', nullable: true } } }) },
      },
    },
    '/api/notifications': {
      get: {
        tags: ['Notifications'], summary: 'Lister mes notifications',
        parameters: [{ name: 'nonLues', in: 'query', description: 'true : seulement les notifications non lues', schema: { type: 'boolean' } }],
        responses: { 200: ok('Cent notifications les plus récentes', list('Notification')), 403: error('Utilisateur inconnu') },
      },
    },
    '/api/notifications/unread-count': {
      get: {
        tags: ['Notifications'], summary: 'Compter mes notifications non lues',
        responses: { 200: ok('Compteur', { type: 'object', properties: { nonLues: { type: 'integer' } } }) },
      },
    },
    '/api/notifications/read-all': {
      put: {
        tags: ['Notifications'], summary: 'Marquer toutes mes notifications comme lues',
        responses: { 200: ok('Nombre de notifications modifiées', { type: 'object', properties: { modifiees: { type: 'integer' } } }) },
      },
    },
    '/api/notifications/{id}/read': {
      parameters: [id('Identifiant de la notification')],
      put: {
        tags: ['Notifications'], summary: 'Marquer une notification comme lue',
        responses: { 200: ok('Notification lue', ref('Notification')), 404: error('Notification introuvable ou d\'un autre utilisateur') },
      },
    },
    '/api/interactions/notifications': {
      get: {
        tags: ['Notifications de l\'atelier'], summary: 'Lister mes notifications de l\'atelier',
        description: 'MS6 demande à MS3, avec le jeton de l\'appelant, quel client il est : l\'identifiant ne vient jamais de la requête. '
          + 'Chaque événement de MS3 est enregistré une seule fois, sous son eventId.',
        responses: { 200: ok('Cinquante notifications les plus récentes', list('NotificationAtelier')),
          401: { description: 'Jeton refusé par MS3' }, 503: { description: 'MS3 indisponible' } },
      },
    },
    '/api/reports': {
      post: {
        tags: ['Modération'], summary: 'Signaler une annonce',
        description: 'MS6 lit l\'annonce dans MS1 avec le jeton de l\'appelant : elle doit exister, être en ligne et appartenir à un autre vendeur.',
        requestBody: body({
          type: 'object', required: ['annonceId', 'motif'],
          properties: { annonceId: { type: 'integer', example: 1 }, motif: ref('Motif'), description: text(500) },
        }),
        responses: { 201: ok('Signalement enregistré', ref('Signalement')), 400: error('Annonce ou motif absent'),
          404: error('Annonce introuvable'), 409: error('Annonce hors ligne, annonce de l\'appelant ou signalement déjà en cours'),
          503: error('MS1 indisponible') },
      },
      get: {
        tags: ['Modération'], summary: 'Lister les signalements',
        description: 'L\'administrateur voit tous les signalements ; un utilisateur voit les siens.',
        parameters: [{ name: 'statut', in: 'query', schema: { type: 'string', enum: ['EN_ATTENTE', 'ACCEPTE', 'REJETE'] } }],
        responses: { 200: ok('Signalements, les plus récents d\'abord', list('Signalement')) },
      },
    },
    '/api/reports/{id}/decision': {
      parameters: [id('Identifiant du signalement')],
      put: {
        tags: ['Modération'], summary: 'Décider d\'un signalement (ADMIN)',
        description: 'RETIRER publie ListingRemoved sur RabbitMQ : MS1 retire l\'annonce, MS4 désactive les offres de pièces '
          + 'liées, le vendeur est notifié. Tous les signalements ouverts sur l\'annonce sont clos.',
        requestBody: body({
          type: 'object', required: ['decision'],
          properties: { decision: { type: 'string', enum: ['RETIRER', 'REJETER'] }, commentaire: text(500) },
        }),
        responses: { 200: ok('Décision enregistrée', ref('Signalement')), 400: error('Décision inconnue'),
          403: error('Réservé aux administrateurs'), 404: error('Signalement introuvable'), 409: error('Signalement déjà traité'),
          503: error('RabbitMQ indisponible : rien n\'est enregistré') },
      },
    },
    '/api/admin/stats': {
      get: {
        tags: ['Modération'], summary: 'Statistiques du service partagé (ADMIN)',
        responses: { 200: ok('Compteurs par module', { type: 'object' }), 403: error('Réservé aux administrateurs') },
      },
    },
  },
  components: {
    securitySchemes: { keycloak: { type: 'http', scheme: 'bearer', bearerFormat: 'JWT' } },
    schemas: {
      Erreur: {
        type: 'object',
        properties: { status: { type: 'integer', example: 409 }, error: { type: 'string', example: 'Conflict' }, message: { type: 'string' } },
      },
      Conversation: {
        type: 'object',
        properties: { id: { type: 'integer' }, annonceId: { type: 'integer' }, annonceTitre: { type: 'string' },
          vendeurId: { type: 'integer' }, acheteurId: { type: 'integer' }, statut: { type: 'string', enum: ['OUVERTE', 'ARCHIVEE'] },
          role: { type: 'string', enum: ['VENDEUR', 'ACHETEUR'] }, annonceDisponible: { type: 'string', enum: ['OUI', 'NON', 'INCONNU'] },
          dernierMessageLe: date },
      },
      Message: {
        type: 'object',
        properties: { id: { type: 'integer' }, conversationId: { type: 'integer' }, auteurId: { type: 'integer', nullable: true },
          type: { type: 'string', enum: ['TEXTE', 'SYSTEME'] }, contenu: { type: 'string' }, envoyeLe: date },
      },
      Paiement: {
        type: 'object',
        properties: { paiementId: { type: 'integer' }, objet: { type: 'string', enum: ['LOCATION', 'PIECES'] },
          reservationId: { type: 'integer', nullable: true }, commandeId: { type: 'integer', nullable: true },
          clientId: { type: 'string' }, montantLocation: amount, caution: amount, total: amount,
          statut: { type: 'string', enum: ['PENDING', 'COMPLETED', 'REFUNDED', 'CANCELLED'] },
          cautionStatut: { type: 'string', enum: ['NON_BLOQUEE', 'BLOQUEE', 'RETENUE', 'LIBEREE'] },
          methode: { type: 'string', enum: ['CARTE', 'E_DINAR', 'VIREMENT'], nullable: true }, reference: { type: 'string', nullable: true },
          payeLe: { ...date, nullable: true }, creeLe: date },
      },
      Avis: { type: 'object', properties: { rating: { type: 'integer' }, comment: { type: 'string' }, createdAt: date } },
      Notification: {
        type: 'object',
        properties: { id: { type: 'integer' }, type: { type: 'string', example: 'vente.annonce.vendue' }, titre: { type: 'string' },
          message: { type: 'string' }, ecran: { type: 'string', nullable: true, example: 'Messages' }, lue: { type: 'boolean' }, creeLe: date },
      },
      NotificationAtelier: {
        type: 'object',
        properties: { eventId: { type: 'string', format: 'uuid' },
          referenceId: { type: 'string', format: 'uuid', description: 'Demande de réparation ou rendez-vous de MS3' },
          type: { type: 'string', enum: ['repair.request.status-changed', 'repair.appointment.cancelled', 'repair.appointment.reminder'] },
          message: { type: 'string' }, createdAt: date },
      },
      Motif: { type: 'string', enum: ['FRAUDE', 'PRIX_ABUSIF', 'CONTENU_INAPPROPRIE', 'DOUBLON', 'VEHICULE_INDISPONIBLE', 'AUTRE'] },
      Signalement: {
        type: 'object',
        properties: { id: { type: 'integer' }, annonceId: { type: 'integer' }, annonceTitre: { type: 'string' },
          vendeurId: { type: 'integer' }, auteurId: { type: 'string' }, motif: ref('Motif'), description: { type: 'string', nullable: true },
          statut: { type: 'string', enum: ['EN_ATTENTE', 'ACCEPTE', 'REJETE'] }, commentaire: { type: 'string', nullable: true },
          decideLe: { ...date, nullable: true }, creeLe: date },
      },
    },
  },
};
