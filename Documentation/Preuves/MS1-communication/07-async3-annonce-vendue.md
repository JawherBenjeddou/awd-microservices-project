# ASYNC 3 — Vente confirmée → conversations fermées (RabbitMQ → MS6)

**Besoin métier :** une fois la voiture vendue, l'acheteur reçoit la confirmation et les autres contacts sont informés ; personne ne continue à négocier une voiture vendue.

**Fonctionnement :** `PUT /api/listings/{id}/vente`. L'annonce doit être RESERVEE (une offre acceptée) ; elle passe VENDUE au prix de l'offre. Après le commit, MS1 publie `vente.annonce.vendue`. MS6 consomme `messagerie.annonce-vendue`, écrit un dernier message dans chaque conversation de l'annonce et les passe ARCHIVEE.

### Le vendeur confirme la vente de l'annonce A

```bash
curl -X PUT "http://localhost:8081/api/listings/1/vente"
```

Réponse : **HTTP 200**

```json
{
  "id": 1,
  "vendeurId": 7,
  "titre": "Renault Clio 5 - tres bon etat",
  "description": "Annonce de demonstration",
  "prix": 48500.0,
  "negociable": true,
  "statut": "VENDUE",
  "dateCreation": "2026-12-10T23:35:02",
  "vehicule": {
    "id": 1,
    "marque": "Renault",
    "modele": "Clio 5",
    "annee": 2020,
    "kilometrage": 61000,
    "carburant": "ESSENCE",
    "immatriculation": "123 TU 1435"
  },
  "photos": []
}
```

- OK — Le vendeur confirme la vente de l'annonce A → HTTP 200
- OK — Annonce VENDUE

**Console MS1 : publication**

```text
23:35:24.841 INFO  [RabbitMQ] Evenement publie sur autoworld.vente avec la cle vente.annonce.vendue : AnnonceVendueEvent[evenementId=d991b1a2-87e2-4803-93c0-b4901795d6f5, annonceId=1, annonceTitre=Renault Clio 5 - tres bon etat, vendeurId=7, acheteurId=15, prixVente=46000.00, dateVente=2026-12-10T23:35:24]
```

**Console MS6 : consommation**

```text
===========================
   NOUVELLE NOTIFICATION : vente.annonce.vendue
===========================
Annonce #1 "Renault Clio 5 - tres bon etat" vendue a l'acheteur 15 pour 46000 TND
-> 2 conversation(s) fermee(s)
===========================
```

- OK — MS6 a consommé vente.annonce.vendue

### Conversation de l'acheteur 15 après la vente

```bash
curl -X GET "http://localhost:8086/api/interactions/messagerie/conversations/2/messages?userId=15"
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
    "statut": "ARCHIVEE",
    "dernierMessageLe": "2026-12-10T22:35:24.000Z",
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
    },
    {
      "id": 7,
      "conversationId": 2,
      "auteurId": null,
      "type": "SYSTEME",
      "contenu": "Bonne nouvelle : le vendeur a accepte votre offre de 46000 TND pour \"Renault Clio 5 - tres bon etat\". L'annonce est reservee pour vous : convenez ici du rendez-vous de remise du vehicule.",
      "envoyeLe": "2026-12-10T22:35:24.000Z"
    },
    {
      "id": 11,
      "conversationId": 2,
      "auteurId": null,
      "type": "SYSTEME",
      "contenu": "Vente conclue au prix de 46000 TND. Merci d'avoir choisi AutoWorld.",
      "envoyeLe": "2026-12-10T22:35:24.000Z"
    }
  ]
}
```

- OK — Conversation de l'acheteur 15 après la vente → HTTP 200
- OK — Conversation 15 ARCHIVEE avec le message « Vente conclue »

### Conversation de l'acheteur 12 après la vente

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
    "statut": "ARCHIVEE",
    "dernierMessageLe": "2026-12-10T22:35:24.000Z",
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
    },
    {
      "id": 3,
      "conversationId": 1,
      "auteurId": null,
      "type": "SYSTEME",
      "contenu": "L'acheteur a demande une inspection avant achat : Remplacement plaquettes de frein (420 TND) chez un garage partenaire. Reference MS3 : a9d49510-6d53-4491-80e9-665de2840cab. Merci de convenir d'un rendez-vous pour presenter le vehicule.",
      "envoyeLe": "2026-12-10T22:35:21.000Z"
    },
    {
      "id": 4,
      "conversationId": 1,
      "auteurId": null,
      "type": "SYSTEME",
      "contenu": "Nouvelle offre de 45000 TND (prix affiche 48500 TND, -7.2 %). Message de l'acheteur : \"Paiement comptant\"",
      "envoyeLe": "2026-12-10T22:35:21.000Z"
    },
    {
      "id": 6,
      "conversationId": 1,
      "auteurId": null,
      "type": "SYSTEME",
      "contenu": "Nouvelle offre de 45500 TND (prix affiche 48500 TND, -6.2 %).",
      "envoyeLe": "2026-12-10T22:35:21.000Z"
    },
    {
      "id": 8,
      "conversationId": 1,
      "auteurId": null,
      "type": "SYSTEME",
      "contenu": "Le vendeur a retenu une autre offre pour \"Renault Clio 5 - tres bon etat\". Votre offre de 45500 TND n'a pas ete retenue.",
      "envoyeLe": "2026-12-10T22:35:24.000Z"
    },
    {
      "id": 10,
      "conversationId": 1,
      "auteurId": null,
      "type": "SYSTEME",
      "contenu": "Ce vehicule a ete vendu a un autre acheteur. Cette conversation est maintenant fermee.",
      "envoyeLe": "2026-12-10T22:35:24.000Z"
    }
  ]
}
```

- OK — Conversation de l'acheteur 12 après la vente → HTTP 200
- OK — Conversation 12 ARCHIVEE avec le message « vendu a un autre acheteur »

## Cas d'erreur

### Vendre l'annonce B qui n'a aucune offre acceptée

```bash
curl -X PUT "http://localhost:8081/api/listings/2/vente"
```

Réponse : **HTTP 409**

```json
{
  "status": 409,
  "error": "Conflict",
  "message": "Seule une annonce reservee peut etre vendue (statut actuel PUBLIEE) : acceptez d'abord une offre"
}
```

- OK — Vendre l'annonce B qui n'a aucune offre acceptée → HTTP 409

### Passer une annonce VENDUE par le PUT classique

```bash
curl -X PUT "http://localhost:8081/api/listings/2" \
  -H "Content-Type: application/json" \
  -d '{"vendeurId": 9, "titre": "Peugeot 208 Allure", "description": "Annonce de demonstration", "prix": 39000, "negociable": true, "statut": "VENDUE", "vehicule": {"marque": "Peugeot", "modele": "208", "annee": 2019, "kilometrage": 72000, "carburant": "DIESEL", "immatriculation": "200 TU 1435"}}'
```

Réponse : **HTTP 409**

```json
{
  "status": 409,
  "error": "Conflict",
  "message": "Le statut VENDUE ne se modifie pas par PUT : acceptez une offre (RESERVEE) puis confirmez la vente (VENDUE)"
}
```

- OK — Passer une annonce VENDUE par le PUT classique → HTTP 409
