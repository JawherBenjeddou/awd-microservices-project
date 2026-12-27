# ASYNC 1 — Nouvelle offre → notification du vendeur (RabbitMQ → MS6)

**Besoin métier :** quand un acheteur fait une offre, le vendeur la voit dans la conversation, sans que l'acheteur attende MS6.

**Fonctionnement :** `POST /api/listings/{id}/offres`. Règles MS1 : annonce PUBLIEE, acheteur ≠ vendeur, offre ≤ prix affiché, ≥ 70 % du prix si négociable, égale au prix sinon ; une seule offre en attente par acheteur (la nouvelle remplace l'ancienne, qui passe EXPIREE). Après le commit, MS1 publie l'événement `vente.offre.creee` sur l'exchange `autoworld.vente`. MS6 le consomme depuis la queue `messagerie.offre-creee` et ajoute un message AutoWorld dans la conversation.

### Acheteur 12 : offre de 45 000

```bash
curl -X POST "http://localhost:8081/api/listings/1/offres" \
  -H "Content-Type: application/json" \
  -d '{"acheteurId": 12, "montant": 45000, "message": "Paiement comptant"}'
```

Réponse : **HTTP 201**

```json
{
  "id": 1,
  "annonceId": 1,
  "acheteurId": 12,
  "montant": 45000,
  "message": "Paiement comptant",
  "statut": "EN_ATTENTE",
  "dateOffre": "2026-12-10T23:35:21"
}
```

- OK — Acheteur 12 : offre de 45 000 → HTTP 201

### Acheteur 15 : offre de 46 000

```bash
curl -X POST "http://localhost:8081/api/listings/1/offres" \
  -H "Content-Type: application/json" \
  -d '{"acheteurId": 15, "montant": 46000}'
```

Réponse : **HTTP 201**

```json
{
  "id": 2,
  "annonceId": 1,
  "acheteurId": 15,
  "montant": 46000,
  "message": null,
  "statut": "EN_ATTENTE",
  "dateOffre": "2026-12-10T23:35:21"
}
```

- OK — Acheteur 15 : offre de 46 000 → HTTP 201

### Acheteur 20 : offre de 30 000 (moins de 70 % de 48 500)

```bash
curl -X POST "http://localhost:8081/api/listings/1/offres" \
  -H "Content-Type: application/json" \
  -d '{"acheteurId": 20, "montant": 30000}'
```

Réponse : **HTTP 409**

```json
{
  "status": 409,
  "error": "Conflict",
  "message": "Offre trop basse : le minimum est 70 % du prix affiche, soit 33950"
}
```

- OK — Acheteur 20 : offre de 30 000 (moins de 70 % de 48 500) → HTTP 409

### Acheteur 20 : offre au-dessus du prix

```bash
curl -X POST "http://localhost:8081/api/listings/1/offres" \
  -H "Content-Type: application/json" \
  -d '{"acheteurId": 20, "montant": 50000}'
```

Réponse : **HTTP 409**

```json
{
  "status": 409,
  "error": "Conflict",
  "message": "L'offre (50000) depasse le prix affiche (48500)"
}
```

- OK — Acheteur 20 : offre au-dessus du prix → HTTP 409

### Acheteur 12 : nouvelle offre de 45 500 (remplace la précédente)

```bash
curl -X POST "http://localhost:8081/api/listings/1/offres" \
  -H "Content-Type: application/json" \
  -d '{"acheteurId": 12, "montant": 45500}'
```

Réponse : **HTTP 201**

```json
{
  "id": 3,
  "annonceId": 1,
  "acheteurId": 12,
  "montant": 45500,
  "message": null,
  "statut": "EN_ATTENTE",
  "dateOffre": "2026-12-10T23:35:21"
}
```

- OK — Acheteur 12 : nouvelle offre de 45 500 (remplace la précédente) → HTTP 201

### Offres de l'annonce

```bash
curl -X GET "http://localhost:8081/api/listings/1/offres"
```

Réponse : **HTTP 200**

```json
[
  {
    "id": 1,
    "annonceId": 1,
    "acheteurId": 12,
    "montant": 45000.0,
    "message": "Paiement comptant",
    "statut": "EXPIREE",
    "dateOffre": "2026-12-10T23:35:21"
  },
  {
    "id": 2,
    "annonceId": 1,
    "acheteurId": 15,
    "montant": 46000.0,
    "message": null,
    "statut": "EN_ATTENTE",
    "dateOffre": "2026-12-10T23:35:21"
  },
  {
    "id": 3,
    "annonceId": 1,
    "acheteurId": 12,
    "montant": 45500.0,
    "message": null,
    "statut": "EN_ATTENTE",
    "dateOffre": "2026-12-10T23:35:21"
  }
]
```

- OK — Offres de l'annonce → HTTP 200
- OK — La première offre de l'acheteur 12 est EXPIREE

**Console MS1 : publication des événements après commit**

```text
23:35:21.594 INFO  [RabbitMQ] Evenement publie sur autoworld.vente avec la cle vente.offre.creee : OffreCreeeEvent[evenementId=3a41abc7-843f-43e9-8154-fdad133d7409, offreId=1, annonceId=1, annonceTitre=Renault Clio 5 - tres bon etat, prixAffiche=48500.00, vendeurId=7, acheteurId=12, montant=45000, ecartPourcentage=-7.2, message=Paiement comptant, dateOffre=2026-12-10T23:35:21]
23:35:21.604 INFO  [RabbitMQ] Evenement publie sur autoworld.vente avec la cle vente.offre.creee : OffreCreeeEvent[evenementId=156d848d-71a1-423f-8495-3b8ee3562fff, offreId=2, annonceId=1, annonceTitre=Renault Clio 5 - tres bon etat, prixAffiche=48500.00, vendeurId=7, acheteurId=15, montant=46000, ecartPourcentage=-5.2, message=null, dateOffre=2026-12-10T23:35:21]
23:35:21.624 INFO  [RabbitMQ] Evenement publie sur autoworld.vente avec la cle vente.offre.creee : OffreCreeeEvent[evenementId=97cbe4bb-2948-4c5b-8927-683691a1d7f3, offreId=3, annonceId=1, annonceTitre=Renault Clio 5 - tres bon etat, prixAffiche=48500.00, vendeurId=7, acheteurId=12, montant=45500, ecartPourcentage=-6.2, message=null, dateOffre=2026-12-10T23:35:21]
```

**Console MS6 : consommation des événements**

```text
===========================
   NOUVELLE NOTIFICATION : vente.offre.creee
===========================
Annonce #1 "Renault Clio 5 - tres bon etat" : offre #1 de l'acheteur 12
Nouvelle offre de 45000 TND (prix affiche 48500 TND, -7.2 %). Message de l'acheteur : "Paiement comptant"
-> message ajoute a la conversation #1 (vendeur 7)
===========================
===========================
   NOUVELLE NOTIFICATION : vente.offre.creee
===========================
Annonce #1 "Renault Clio 5 - tres bon etat" : offre #2 de l'acheteur 15
Nouvelle offre de 46000 TND (prix affiche 48500 TND, -5.2 %).
-> message ajoute a la conversation #2 (vendeur 7)
===========================
===========================
   NOUVELLE NOTIFICATION : vente.offre.creee
===========================
Annonce #1 "Renault Clio 5 - tres bon etat" : offre #3 de l'acheteur 12
Nouvelle offre de 45500 TND (prix affiche 48500 TND, -6.2 %).
-> message ajoute a la conversation #1 (vendeur 7)
===========================
```

- OK — MS6 a reçu les 3 offres valides

## Vérification côté MS6 : conversation acheteur 15 / vendeur (ouverte par l'événement)

### Messages vus par le vendeur 7

```bash
curl -X GET "http://localhost:8086/api/interactions/messagerie/conversations/2/messages?userId=7"
```

Réponse : **HTTP 200**

```json
{
  "conversation": {
    "id": 2,
    "annonceId": 1,
    "annonceTitre": "Renault Clio 5 - tres bon etat",
    "vendeurId": 7,
    "acheteurId": 15,
    "statut": "OUVERTE",
    "dernierMessageLe": "2026-12-10T22:35:21.000Z",
    "creeLe": "2026-12-10T22:35:21.000Z"
  },
  "messages": [
    {
      "id": 5,
      "conversationId": 2,
      "auteurId": null,
      "type": "SYSTEME",
      "contenu": "Nouvelle offre de 46000 TND (prix affiche 48500 TND, -5.2 %).",
      "envoyeLe": "2026-12-10T22:35:21.000Z"
    }
  ]
}
```

- OK — Messages vus par le vendeur 7 → HTTP 200
- OK — Message SYSTEME « Nouvelle offre de 46000 TND »
