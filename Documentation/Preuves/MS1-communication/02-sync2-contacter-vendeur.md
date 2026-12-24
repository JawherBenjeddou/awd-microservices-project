# SYNC 2 — Contacter le vendeur (MS1 → MS6 Messagerie)

**Besoin métier :** l'acheteur pose une question au vendeur sur une annonce.

**Fonctionnement :** `POST /api/listings/{id}/contact`. MS1 vérifie que l'annonce est en vente (PUBLIEE ou RESERVEE) et que l'acheteur n'est pas le vendeur, puis appelle MS6 (`POST /api/interactions/messagerie/conversations`) qui ouvre la conversation acheteur/vendeur ou renvoie celle qui existe déjà : un acheteur n'a jamais deux conversations pour la même annonce.

### Premier contact de l'acheteur 12

```bash
curl -X POST "http://localhost:8081/api/listings/1/contact" \
  -H "Content-Type: application/json" \
  -d '{"acheteurId": 12, "message": "Bonjour, la voiture est-elle toujours disponible ?"}'
```

Réponse : **HTTP 200**

```json
{
  "conversationId": 1,
  "nouvelleConversation": true,
  "annonceId": 1,
  "vendeurId": 7,
  "acheteurId": 12,
  "statutConversation": "OUVERTE"
}
```

- OK — Premier contact de l'acheteur 12 → HTTP 200
- OK — Nouvelle conversation créée dans MS6

### Deuxième contact du même acheteur

```bash
curl -X POST "http://localhost:8081/api/listings/1/contact" \
  -H "Content-Type: application/json" \
  -d '{"acheteurId": 12, "message": "Je peux passer samedi ?"}'
```

Réponse : **HTTP 200**

```json
{
  "conversationId": 1,
  "nouvelleConversation": false,
  "annonceId": 1,
  "vendeurId": 7,
  "acheteurId": 12,
  "statutConversation": "OUVERTE"
}
```

- OK — Deuxième contact du même acheteur → HTTP 200
- OK — Même conversation réutilisée

### Le vendeur essaie de se contacter lui-même

```bash
curl -X POST "http://localhost:8081/api/listings/1/contact" \
  -H "Content-Type: application/json" \
  -d '{"acheteurId": 7, "message": "test"}'
```

Réponse : **HTTP 409**

```json
{
  "status": 409,
  "error": "Conflict",
  "message": "Le vendeur ne peut pas etre acheteur de sa propre annonce"
}
```

- OK — Le vendeur essaie de se contacter lui-même → HTTP 409

**Console MS1 : appels OpenFeign vers MS6**

```text
23:35:21.422 DEBUG [MessagerieClient#ouvrirConversation] ---> POST http://interaction-service/api/interactions/messagerie/conversations HTTP/1.1
23:35:21.442 DEBUG [MessagerieClient#ouvrirConversation] <--- HTTP/1.1 201 Created (20ms)
23:35:21.449 DEBUG [MessagerieClient#ouvrirConversation] ---> POST http://interaction-service/api/interactions/messagerie/conversations HTTP/1.1
23:35:21.454 DEBUG [MessagerieClient#ouvrirConversation] <--- HTTP/1.1 200 OK (4ms)
```


## Vérification côté MS6 : messages de la conversation

### Messages vus par l'acheteur 12

```bash
curl -X GET "http://localhost:8086/api/interactions/messagerie/conversations/1/messages?userId=12"
```

Réponse : **HTTP 200**

```json
{
  "conversation": {
    "id": 1,
    "annonceId": 1,
    "annonceTitre": "Renault Clio 5 - tres bon etat",
    "vendeurId": 7,
    "acheteurId": 12,
    "statut": "OUVERTE",
    "dernierMessageLe": "2026-12-10T22:35:21.000Z",
    "creeLe": "2026-12-10T22:35:21.000Z"
  },
  "messages": [
    {
      "id": 1,
      "conversationId": 1,
      "auteurId": 12,
      "type": "TEXTE",
      "contenu": "Bonjour, la voiture est-elle toujours disponible ?",
      "envoyeLe": "2026-12-10T22:35:21.000Z"
    },
    {
      "id": 2,
      "conversationId": 1,
      "auteurId": 12,
      "type": "TEXTE",
      "contenu": "Je peux passer samedi ?",
      "envoyeLe": "2026-12-10T22:35:21.000Z"
    }
  ]
}
```

- OK — Messages vus par l'acheteur 12 → HTTP 200
- OK — Les deux messages de l'acheteur sont enregistrés dans MS6
