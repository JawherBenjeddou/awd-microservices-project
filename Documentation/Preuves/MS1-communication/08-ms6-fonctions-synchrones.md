# MS6 Messagerie — fonctions synchrones vers MS1 (partie groupe)

Le microservice partagé MS6 est écrit en **Node.js + Express** (technologie différente des microservices Spring). Il trouve MS1 dans Eureka (`VEHICLE-SALES-SERVICE`) et l'appelle en HTTP.

- **Envoyer un message** `POST /api/interactions/messagerie/conversations/{id}/messages` : avant d'enregistrer le message, MS6 demande à MS1 si l'annonce est toujours en vente. Si elle est vendue, retirée ou supprimée, la conversation est fermée et le message refusé (409).
- **Boîte de réception** `GET /api/interactions/messagerie/conversations?userId=` : chaque conversation est enrichie avec l'état réel de l'annonce lu dans MS1 (statut, prix) et un indicateur `annonceDisponible`.

Les deux fonctions asynchrones de MS6 sont les consommateurs RabbitMQ des fichiers 05, 06 et 07.

### Annonce C (vendeur 7)

```bash
curl -X POST "http://localhost:8081/api/listings" \
  -H "Content-Type: application/json" \
  -d '{"vendeurId": 7, "titre": "Dacia Logan - faible kilometrage", "description": "Annonce de demonstration", "prix": 24000, "negociable": true, "statut": "PUBLIEE", "vehicule": {"marque": "Dacia", "modele": "Logan", "annee": 2021, "kilometrage": 25000, "carburant": "GPL", "immatriculation": "300 TU 1527"}}'
```

Réponse : **HTTP 201**

```json
{
  "id": 3,
  "vendeurId": 7,
  "titre": "Dacia Logan - faible kilometrage",
  "description": "Annonce de demonstration",
  "prix": 24000,
  "negociable": true,
  "statut": "PUBLIEE",
  "dateCreation": "2026-12-10T23:35:25",
  "vehicule": {
    "id": 3,
    "marque": "Dacia",
    "modele": "Logan",
    "annee": 2021,
    "kilometrage": 25000,
    "carburant": "GPL",
    "immatriculation": "300 TU 1527"
  },
  "photos": []
}
```

- OK — Annonce C (vendeur 7) → HTTP 201

### L'acheteur 30 contacte le vendeur (via MS1)

```bash
curl -X POST "http://localhost:8081/api/listings/3/contact" \
  -H "Content-Type: application/json" \
  -d '{"acheteurId": 30, "message": "Bonjour, est-elle encore sous garantie ?"}'
```

Réponse : **HTTP 200**

```json
{
  "conversationId": 4,
  "nouvelleConversation": true,
  "annonceId": 3,
  "vendeurId": 7,
  "acheteurId": 30,
  "statutConversation": "OUVERTE"
}
```

- OK — L'acheteur 30 contacte le vendeur (via MS1) → HTTP 200

## Fonction 1 : envoyer un message (MS6 → MS1)

### Le vendeur 7 répond (annonce PUBLIEE dans MS1)

```bash
curl -X POST "http://localhost:8086/api/interactions/messagerie/conversations/4/messages" \
  -H "Content-Type: application/json" \
  -d '{"auteurId": 7, "contenu": "Oui, jusqu'en 2027."}'
```

Réponse : **HTTP 201**

```json
{
  "id": 13,
  "conversationId": 4,
  "auteurId": 7,
  "type": "TEXTE",
  "contenu": "Oui, jusqu'en 2027.",
  "envoyeLe": "2026-12-10T22:35:25.946Z"
}
```

- OK — Le vendeur 7 répond (annonce PUBLIEE dans MS1) → HTTP 201

### Un utilisateur extérieur essaie d'écrire

```bash
curl -X POST "http://localhost:8086/api/interactions/messagerie/conversations/4/messages" \
  -H "Content-Type: application/json" \
  -d '{"auteurId": 99, "contenu": "Spam"}'
```

Réponse : **HTTP 403**

```json
{
  "status": 403,
  "error": "Forbidden",
  "message": "Seuls l'acheteur et le vendeur participent a cette conversation"
}
```

- OK — Un utilisateur extérieur essaie d'écrire → HTTP 403

### Le vendeur retire l'annonce C dans MS1

```bash
curl -X PUT "http://localhost:8081/api/listings/3" \
  -H "Content-Type: application/json" \
  -d '{"vendeurId": 7, "titre": "Dacia Logan - faible kilometrage", "description": "Annonce de demonstration", "prix": 24000, "negociable": true, "statut": "RETIREE", "vehicule": {"marque": "Dacia", "modele": "Logan", "annee": 2021, "kilometrage": 25000, "carburant": "GPL", "immatriculation": null}}'
```

Réponse : **HTTP 200**

```json
{
  "id": 3,
  "vendeurId": 7,
  "titre": "Dacia Logan - faible kilometrage",
  "description": "Annonce de demonstration",
  "prix": 24000,
  "negociable": true,
  "statut": "RETIREE",
  "dateCreation": "2026-12-10T23:35:25",
  "vehicule": {
    "id": 3,
    "marque": "Dacia",
    "modele": "Logan",
    "annee": 2021,
    "kilometrage": 25000,
    "carburant": "GPL",
    "immatriculation": null
  },
  "photos": []
}
```

- OK — Le vendeur retire l'annonce C dans MS1 → HTTP 200

### L'acheteur 30 écrit à nouveau

```bash
curl -X POST "http://localhost:8086/api/interactions/messagerie/conversations/4/messages" \
  -H "Content-Type: application/json" \
  -d '{"auteurId": 30, "contenu": "Toujours disponible ?"}'
```

Réponse : **HTTP 409**

```json
{
  "status": 409,
  "error": "Conflict",
  "message": "L'annonce n'est plus disponible (statut RETIREE) : conversation fermee"
}
```

- OK — L'acheteur 30 écrit à nouveau → HTTP 409

### Conversation après le refus

```bash
curl -X GET "http://localhost:8086/api/interactions/messagerie/conversations/4/messages?userId=30"
```

Réponse : **HTTP 200**

```json
{
  "conversation": {
    "id": 4,
    "annonceId": 3,
    "annonceTitre": "Dacia Logan - faible kilometrage",
    "vendeurId": 7,
    "acheteurId": 30,
    "statut": "ARCHIVEE",
    "dernierMessageLe": "2026-12-10T22:35:25.000Z",
    "creeLe": "2026-12-10T22:35:25.000Z"
  },
  "messages": [
    {
      "id": 12,
      "conversationId": 4,
      "auteurId": 30,
      "type": "TEXTE",
      "contenu": "Bonjour, est-elle encore sous garantie ?",
      "envoyeLe": "2026-12-10T22:35:25.000Z"
    },
    {
      "id": 13,
      "conversationId": 4,
      "auteurId": 7,
      "type": "TEXTE",
      "contenu": "Oui, jusqu'en 2027.",
      "envoyeLe": "2026-12-10T22:35:25.000Z"
    }
  ]
}
```

- OK — Conversation après le refus → HTTP 200
- OK — Conversation fermée (ARCHIVEE) par MS6 après lecture du statut RETIREE dans MS1

**Console MS6 : appels synchrones vers MS1 (résolu par Eureka)**

```text
[sync] MS6 -> MS1 GET http://127.0.0.1:8081/api/listings/3 : 200
[sync] MS6 -> MS1 GET http://127.0.0.1:8081/api/listings/3 : 200
```


## Fonction 2 : boîte de réception enrichie par MS1 (MS6 → MS1)

### Boîte de réception de l'acheteur 12

```bash
curl -X GET "http://localhost:8086/api/interactions/messagerie/conversations?userId=12"
```

Réponse : **HTTP 200**

```json
[
  {
    "id": 3,
    "annonceId": 2,
    "annonceTitre": "Peugeot 208 Allure",
    "vendeurId": 9,
    "acheteurId": 12,
    "statut": "OUVERTE",
    "dernierMessageLe": "2026-12-10T22:35:24.000Z",
    "creeLe": "2026-12-10T22:35:24.000Z",
    "role": "ACHETEUR",
    "dernierMessage": {
      "id": 9,
      "conversationId": 3,
      "auteurId": null,
      "type": "SYSTEME",
      "contenu": "Nouvelle offre de 35000 TND (prix affiche 39000 TND, -10.3 %).",
      "envoyeLe": "2026-12-10T22:35:24.000Z"
    },
    "annonce": {
      "id": 2,
      "titre": "Peugeot 208 Allure",
      "prix": 39000,
      "statut": "PUBLIEE"
    },
    "annonceDisponible": "OUI"
  },
  {
    "id": 1,
    "annonceId": 1,
    "annonceTitre": "Renault Clio 5 - tres bon etat",
    "vendeurId": 7,
    "acheteurId": 12,
    "statut": "ARCHIVEE",
    "dernierMessageLe": "2026-12-10T22:35:24.000Z",
    "creeLe": "2026-12-10T22:35:21.000Z",
    "role": "ACHETEUR",
    "dernierMessage": {
      "id": 10,
      "conversationId": 1,
      "auteurId": null,
      "type": "SYSTEME",
      "contenu": "Ce vehicule a ete vendu a un autre acheteur. Cette conversation est maintenant fermee.",
      "envoyeLe": "2026-12-10T22:35:24.000Z"
    },
    "annonce": {
      "id": 1,
      "titre": "Renault Clio 5 - tres bon etat",
      "prix": 48500,
      "statut": "VENDUE"
    },
    "annonceDisponible": "NON"
  }
]
```

- OK — Boîte de réception de l'acheteur 12 → HTTP 200
- OK — Statut affiché = statut réel lu dans MS1 (annonce B : PUBLIEE → OUI, annonce A : VENDUE → NON)

### Boîte de réception de l'acheteur 30

```bash
curl -X GET "http://localhost:8086/api/interactions/messagerie/conversations?userId=30"
```

Réponse : **HTTP 200**

```json
[
  {
    "id": 4,
    "annonceId": 3,
    "annonceTitre": "Dacia Logan - faible kilometrage",
    "vendeurId": 7,
    "acheteurId": 30,
    "statut": "ARCHIVEE",
    "dernierMessageLe": "2026-12-10T22:35:25.000Z",
    "creeLe": "2026-12-10T22:35:25.000Z",
    "role": "ACHETEUR",
    "dernierMessage": {
      "id": 13,
      "conversationId": 4,
      "auteurId": 7,
      "type": "TEXTE",
      "contenu": "Oui, jusqu'en 2027.",
      "envoyeLe": "2026-12-10T22:35:25.000Z"
    },
    "annonce": {
      "id": 3,
      "titre": "Dacia Logan - faible kilometrage",
      "prix": 24000,
      "statut": "RETIREE"
    },
    "annonceDisponible": "NON"
  }
]
```

- OK — Boîte de réception de l'acheteur 30 → HTTP 200
- OK — Annonce C retirée : statut RETIREE, annonceDisponible NON

**Console MS6**

```text
[sync] MS6 -> MS1 GET http://127.0.0.1:8081/api/listings/1 : 200
[sync] MS6 -> MS1 GET http://127.0.0.1:8081/api/listings/2 : 200
[sync] MS6 -> MS1 GET http://127.0.0.1:8081/api/listings/3 : 200
```

