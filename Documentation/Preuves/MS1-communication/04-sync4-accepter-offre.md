# SYNC 4 — Accepter une offre (MS1 → MS3 + MS6)

**Besoin métier :** le vendeur retient une offre. On ne peut pas promettre une voiture qui est en ce moment au garage, et l'acheteur retenu doit être prévenu tout de suite.

**Fonctionnement :** `PUT /api/listings/{id}/offres/{offreId}/accepter`.
1. MS1 : annonce PUBLIEE, offre EN_ATTENTE ;
2. MS3 : aucune réparation ACCEPTED ou IN_PROGRESS pour ce véhicule ;
3. MS1 : offre ACCEPTEE, autres offres en attente REFUSEE, annonce RESERVEE ;
4. MS6 : message à l'acheteur retenu, dans la transaction (si MS6 échoue, rien n'est enregistré) ;
5. après le commit : événement `vente.offre.acceptee` (partie asynchrone, voir [06-async2-offre-acceptee.md](06-async2-offre-acceptee.md)).

### Le vendeur accepte l'offre de l'acheteur 15

```bash
curl -X PUT "http://localhost:8081/api/listings/1/offres/2/accepter"
```

Réponse : **HTTP 200**

```json
{
  "offre": {
    "id": 2,
    "annonceId": 1,
    "acheteurId": 15,
    "montant": 46000.0,
    "message": null,
    "statut": "ACCEPTEE",
    "dateOffre": "2026-12-10T23:35:21"
  },
  "statutAnnonce": "RESERVEE",
  "offresRefusees": 1,
  "conversationId": 2
}
```

- OK — Le vendeur accepte l'offre de l'acheteur 15 → HTTP 200
- OK — Annonce RESERVEE, 1 autre offre refusée

**Console MS1 : vérification MS3, message MS6, puis publication RabbitMQ**

```text
23:35:24.217 DEBUG [ReparationClient#listerDemandes] ---> GET http://repair-maintenance-service/api/repair-requests HTTP/1.1
23:35:24.223 DEBUG [ReparationClient#listerDemandes] <--- HTTP/1.1 200 (5ms)
23:35:24.228 DEBUG [MessagerieClient#envoyerMessageSysteme] ---> POST http://interaction-service/api/interactions/messagerie/conversations/systeme HTTP/1.1
23:35:24.233 DEBUG [MessagerieClient#envoyerMessageSysteme] <--- HTTP/1.1 201 Created (4ms)
23:35:24.237 INFO  [RabbitMQ] Evenement publie sur autoworld.vente avec la cle vente.offre.acceptee : OffreAccepteeEvent[evenementId=c32138ff-f590-4745-a309-f105b33e5b65, annonceId=1, annonceTitre=Renault Clio 5 - tres bon etat, vendeurId=7, offreAccepteeId=2, acheteurRetenuId=15, montantAccepte=46000.00, offresRefusees=[OffreRefusee[offreId=3, acheteurId=12, montant=45500.00]], dateAcceptation=2026-12-10T23:35:24]
```

### Offres après acceptation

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
    "statut": "ACCEPTEE",
    "dateOffre": "2026-12-10T23:35:21"
  },
  {
    "id": 3,
    "annonceId": 1,
    "acheteurId": 12,
    "montant": 45500.0,
    "message": null,
    "statut": "REFUSEE",
    "dateOffre": "2026-12-10T23:35:21"
  }
]
```

- OK — Offres après acceptation → HTTP 200
- OK — Offre 15 ACCEPTEE, offre 12 REFUSEE

## Vérification côté MS6 : l'acheteur retenu est prévenu (synchrone)

### Messages vus par l'acheteur 15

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
    "statut": "OUVERTE",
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
    }
  ]
}
```

- OK — Messages vus par l'acheteur 15 → HTTP 200
- OK — Message « le vendeur a accepte votre offre »

## Cas refusé : la voiture B est au garage (réparation IN_PROGRESS dans MS3)

### Acheteur 12 : offre de 35 000 sur l'annonce B

```bash
curl -X POST "http://localhost:8081/api/listings/2/offres" \
  -H "Content-Type: application/json" \
  -d '{"acheteurId": 12, "montant": 35000}'
```

Réponse : **HTTP 201**

```json
{
  "id": 4,
  "annonceId": 2,
  "acheteurId": 12,
  "montant": 35000,
  "message": null,
  "statut": "EN_ATTENTE",
  "dateOffre": "2026-12-10T23:35:24"
}
```

- OK — Acheteur 12 : offre de 35 000 sur l'annonce B → HTTP 201

### Le vendeur 9 essaie d'accepter

```bash
curl -X PUT "http://localhost:8081/api/listings/2/offres/4/accepter"
```

Réponse : **HTTP 409**

```json
{
  "status": 409,
  "error": "Conflict",
  "message": "Le vehicule est en reparation (demande MS3 21c7c19d-5c88-4852-beaf-f87ef96ba4b0, statut IN_PROGRESS) : impossible de reserver la vente avant la fin des travaux"
}
```

- OK — Le vendeur 9 essaie d'accepter → HTTP 409

### Annonce B inchangée

```bash
curl -X GET "http://localhost:8081/api/listings/2"
```

Réponse : **HTTP 200**

```json
{
  "id": 2,
  "vendeurId": 9,
  "titre": "Peugeot 208 Allure",
  "description": "Annonce de demonstration",
  "prix": 39000.0,
  "negociable": true,
  "statut": "PUBLIEE",
  "dateCreation": "2026-12-10T23:35:03",
  "vehicule": {
    "id": 2,
    "marque": "Peugeot",
    "modele": "208",
    "annee": 2019,
    "kilometrage": 72000,
    "carburant": "DIESEL",
    "immatriculation": "200 TU 1435"
  },
  "photos": []
}
```

- OK — Annonce B inchangée → HTTP 200
- OK — Annonce B toujours PUBLIEE

### Accepter une offre déjà traitée

```bash
curl -X PUT "http://localhost:8081/api/listings/1/offres/2/accepter"
```

Réponse : **HTTP 409**

```json
{
  "status": 409,
  "error": "Conflict",
  "message": "Seule une annonce publiee peut accepter une offre (statut actuel RESERVEE)"
}
```

- OK — Accepter une offre déjà traitée → HTTP 409
