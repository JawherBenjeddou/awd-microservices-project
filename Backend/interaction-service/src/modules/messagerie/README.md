# Module Messagerie

Owner: **Jawher Benjeddou**

Buyer/seller conversations about a vehicle listing of MS1 (`vehicle-sales-service`). One
conversation per (listing, buyer). A conversation is `OUVERTE` until the car is sold or withdrawn,
then `ARCHIVEE`: nobody can write any more.

## Communication with the Spring Boot services

| Type | Function | How |
|------|----------|-----|
| Sync, MS6 → MS1 | Send a message | Before saving it, MS6 reads the listing in MS1. Sold, withdrawn or deleted: the conversation is closed and the message refused (409). |
| Sync, MS6 → MS1 | Inbox | Each conversation comes with the live status and price of its listing read from MS1, and `annonceDisponible` (`OUI`, `NON`, or `INCONNU` if MS1 is down). |
| Async, RabbitMQ → MS6 | `vente.offre.creee` | The seller sees the new offer as a system message in the conversation with that buyer. |
| Async, RabbitMQ → MS6 | `vente.offre.acceptee` | Every buyer whose offer was refused gets a system message in their conversation. |
| Async, RabbitMQ → MS6 | `vente.annonce.vendue` | Every conversation about the listing gets a last message and is closed. |

MS1 also calls this module synchronously: to open a conversation ("contacter le vendeur") and to
post system messages (pre-purchase inspection, accepted offer).

MS1 is found in Eureka (`VEHICLE-SALES-SERVICE`, instances used in turn) through
`src/services/serviceDiscovery.js`. Set `VEHICLE_SALES_URL` to call a fixed address instead.

## Endpoints

Base path: `/api/interactions/messagerie`. Errors have the same shape as the Spring services:
`{ "status": 409, "error": "Conflict", "message": "..." }`.

| Method | Path | Body / query | Answer |
|--------|------|--------------|--------|
| POST | `/conversations` | `annonceId`, `annonceTitre`, `vendeurId`, `acheteurId`, `premierMessage` (optional) | 201 new, 200 existing: `{ conversation, nouvelle }` |
| POST | `/conversations/systeme` | `annonceId`, `annonceTitre`, `vendeurId`, `acheteurId`, `contenu` | 201, the conversation |
| GET | `/conversations?userId=12` | | inbox of the user, newest first, with the listing from MS1 |
| GET | `/conversations/{id}/messages?userId=12` | | `{ conversation, messages }`, 403 if not a participant |
| POST | `/conversations/{id}/messages` | `auteurId`, `contenu` | 201 the message; 403 not a participant; 409 conversation closed or car gone; 503 MS1 down |

```bash
curl "http://localhost:8086/api/interactions/messagerie/conversations?userId=12"
curl -X POST http://localhost:8086/api/interactions/messagerie/conversations/1/messages \
  -H "Content-Type: application/json" -d '{"auteurId":7,"contenu":"Oui, toujours disponible."}'
```

## RabbitMQ

Exchange `autoworld.vente` (topic, durable). One durable queue per event, declared here and in MS1
with the same settings:

| Queue | Routing key |
|-------|-------------|
| `messagerie.offre-creee` | `vente.offre.creee` |
| `messagerie.offre-acceptee` | `vente.offre.acceptee` |
| `messagerie.annonce-vendue` | `vente.annonce.vendue` |

- A message is acknowledged once handled. If handling fails (database down, for example) it is put
  back once; a second failure drops it and logs an error.
- Each event has an `evenementId`, stored on the message it creates (unique column), so an event
  delivered twice does not write twice.
- If RabbitMQ is down the service still starts and reconnects every 5 s. Events published in the
  meantime wait in their queues.

The console prints each event it handles:

```
===========================
   NOUVELLE NOTIFICATION : vente.offre.creee
===========================
Annonce #1 "Renault Clio 5 - tres bon etat" : offre #2 de l'acheteur 15
Nouvelle offre de 46000 TND (prix affiche 48500 TND, -5.2 %).
-> message ajoute a la conversation #2 (vendeur 7)
===========================
```

## Tables

Created at startup by `sequelize.sync()` in the `interaction_db` database:

| Table | Columns |
|-------|---------|
| `messagerie_conversation` | `id`, `annonceId`, `annonceTitre`, `vendeurId`, `acheteurId`, `statut` (`OUVERTE`/`ARCHIVEE`), `dernierMessageLe`, timestamps; unique (`annonceId`, `acheteurId`) |
| `messagerie_message` | `id`, `conversationId`, `auteurId` (null = AutoWorld), `type` (`TEXTE`/`SYSTEME`), `contenu`, `evenementId` (unique), `createdAt` |

## Files

```
index.js                  exports the router and the RabbitMQ setup
models.js                 Conversation and Message (Sequelize)
messagerie.routes.js      Express routes
messagerie.service.js     business rules
messagerie.consumers.js   RabbitMQ consumers
venteClient.js            calls to MS1 (GET /api/listings/{id})
```
