const service = require('./messagerie.service');

// Asynchronous side of the Messagerie: MS1 (vehicle-sales-service) publishes its sale events on
// the topic exchange "autoworld.vente"; each event has its own durable queue here. The same
// queues are declared by MS1, so events published while MS6 is stopped wait in RabbitMQ.
const EXCHANGE = 'autoworld.vente';

function montant(value) {
  return Number(value).toLocaleString('en-US', { useGrouping: false, maximumFractionDigits: 2 });
}

function afficher(titre, lignes) {
  console.log('===========================');
  console.log(`   NOUVELLE NOTIFICATION : ${titre}`);
  console.log('===========================');
  lignes.forEach((ligne) => console.log(ligne));
  console.log('===========================');
}

// Async 1 - vente.offre.creee: the seller sees the offer in the conversation with that buyer.
async function offreCreee(evt) {
  const ecart = Number(evt.ecartPourcentage);
  let contenu = `Nouvelle offre de ${montant(evt.montant)} TND (prix affiche ${montant(evt.prixAffiche)} TND, `
    + `${ecart > 0 ? '+' : ''}${ecart} %).`;
  if (evt.message) {
    contenu += ` Message de l'acheteur : "${evt.message}"`;
  }
  const conversation = await service.messageSysteme(
    { annonceId: evt.annonceId, annonceTitre: evt.annonceTitre, vendeurId: evt.vendeurId, acheteurId: evt.acheteurId, contenu },
    { evenementId: evt.evenementId, siArchivee: 'ignorer' },
  );
  afficher('vente.offre.creee', [
    `Annonce #${evt.annonceId} "${evt.annonceTitre}" : offre #${evt.offreId} de l'acheteur ${evt.acheteurId}`,
    contenu,
    conversation ? `-> message ajoute a la conversation #${conversation.id} (vendeur ${evt.vendeurId})` : '-> conversation fermee, ignore',
  ]);
}

// Async 2 - vente.offre.acceptee: every buyer whose offer was refused is told in their conversation.
async function offreAcceptee(evt) {
  const refusees = evt.offresRefusees || [];
  const lignes = [`Annonce #${evt.annonceId} "${evt.annonceTitre}" reservee pour l'acheteur ${evt.acheteurRetenuId} `
    + `(${montant(evt.montantAccepte)} TND)`];
  for (const refusee of refusees) {
    const contenu = `Le vendeur a retenu une autre offre pour "${evt.annonceTitre}". Votre offre de `
      + `${montant(refusee.montant)} TND n'a pas ete retenue.`;
    const conversation = await service.messageSysteme(
      { annonceId: evt.annonceId, annonceTitre: evt.annonceTitre, vendeurId: evt.vendeurId, acheteurId: refusee.acheteurId, contenu },
      { evenementId: `${evt.evenementId}:${refusee.offreId}`, siArchivee: 'ignorer' },
    );
    lignes.push(`-> acheteur ${refusee.acheteurId} prevenu (offre #${refusee.offreId}, conversation #${conversation ? conversation.id : '-'})`);
  }
  if (refusees.length === 0) {
    lignes.push('-> aucune autre offre en attente, personne a prevenir');
  }
  afficher('vente.offre.acceptee', lignes);
}

// Async 3 - vente.annonce.vendue: every conversation about the car gets a last message and is closed.
async function annonceVendue(evt) {
  const acheteurId = Number(evt.acheteurId);
  const fermees = await service.fermerConversationsAnnonce(
    evt.annonceId,
    (conversation) => (Number(conversation.acheteurId) === acheteurId
      ? `Vente conclue au prix de ${montant(evt.prixVente)} TND. Merci d'avoir choisi AutoWorld.`
      : 'Ce vehicule a ete vendu a un autre acheteur. Cette conversation est maintenant fermee.'),
    evt.evenementId,
  );
  afficher('vente.annonce.vendue', [
    `Annonce #${evt.annonceId} "${evt.annonceTitre}" vendue a l'acheteur ${evt.acheteurId} pour ${montant(evt.prixVente)} TND`,
    `-> ${fermees} conversation(s) fermee(s)`,
  ]);
}

const CONSUMERS = [
  { queue: 'messagerie.offre-creee', routingKey: 'vente.offre.creee', handler: offreCreee },
  { queue: 'messagerie.offre-acceptee', routingKey: 'vente.offre.acceptee', handler: offreAcceptee },
  { queue: 'messagerie.annonce-vendue', routingKey: 'vente.annonce.vendue', handler: annonceVendue },
];

// Declares the exchange, the queues and their bindings (same definitions as MS1), then consumes.
// A message is acknowledged once handled. If handling fails (e.g. database down) it is put back
// once; a second failure drops it with an error in the log.
async function setupMessagerieConsumers(channel) {
  await channel.assertExchange(EXCHANGE, 'topic', { durable: true });
  for (const { queue, routingKey, handler } of CONSUMERS) {
    await channel.assertQueue(queue, { durable: true });
    await channel.bindQueue(queue, EXCHANGE, routingKey);
    await channel.consume(queue, async (msg) => {
      if (!msg) return;
      let evt;
      try {
        evt = JSON.parse(msg.content.toString('utf8'));
      } catch (error) {
        console.error(`[messagerie] ${queue} : message illisible, ignore`);
        channel.nack(msg, false, false);
        return;
      }
      try {
        await handler(evt);
        channel.ack(msg);
      } catch (error) {
        const requeue = !msg.fields.redelivered;
        console.error(`[messagerie] ${queue} : echec du traitement (${error.message})${requeue ? ', nouvel essai' : ', abandon'}`);
        channel.nack(msg, false, requeue);
      }
    });
    console.log(`[messagerie] ecoute de la queue ${queue} (${EXCHANGE} / ${routingKey})`);
  }
}

module.exports = { setupMessagerieConsumers };
