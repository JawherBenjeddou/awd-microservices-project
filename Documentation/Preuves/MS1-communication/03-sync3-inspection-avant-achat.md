# SYNC 3 — Inspection avant achat (MS1 → MS3 + MS6)

**Besoin métier :** l'acheteur fait contrôler la voiture par un garage partenaire avant de s'engager, et le vendeur doit le savoir pour présenter le véhicule.

**Fonctionnement :** `POST /api/listings/{id}/inspection`.
1. MS3 `GET /api/garage-services/{id}` : la prestation choisie doit exister et être active ;
2. MS3 `POST /api/repair-requests` : demande d'inspection avec le véhicule de l'annonce ;
3. MS6 `POST /api/interactions/messagerie/conversations/systeme` : message AutoWorld au vendeur avec la référence MS3.

Si l'étape 3 échoue, la demande de l'étape 2 est supprimée dans MS3 (compensation, voir [09-sync3-compensation.md](09-sync3-compensation.md)). L'inspection n'entre pas dans le score de fiabilité (ce n'est pas une réparation).

### L'acheteur 12 demande un contrôle des freins

```bash
curl -X POST "http://localhost:8081/api/listings/1/inspection" \
  -H "Content-Type: application/json" \
  -d '{"acheteurId": 12, "garageServiceId": "dc74873e-af5a-445d-88cd-1afb68cac2fa", "commentaire": "Verifier aussi l'embrayage"}'
```

Réponse : **HTTP 201**

```json
{
  "demandeInspectionId": "a9d49510-6d53-4491-80e9-665de2840cab",
  "statutDemande": "SUBMITTED",
  "garageId": "aaaaaaaa-0000-0000-0000-000000000002",
  "prestation": "Remplacement plaquettes de frein",
  "prixEstime": 420.0,
  "devise": "TND",
  "conversationId": 1
}
```

- OK — L'acheteur 12 demande un contrôle des freins → HTTP 201

**Console MS1 : 2 appels à MS3 puis 1 appel à MS6**

```text
23:35:21.469 DEBUG [ReparationClient#trouverPrestation] ---> GET http://repair-maintenance-service/api/garage-services/dc74873e-af5a-445d-88cd-1afb68cac2fa HTTP/1.1
23:35:21.473 DEBUG [ReparationClient#trouverPrestation] <--- HTTP/1.1 200 (4ms)
23:35:21.475 DEBUG [ReparationClient#creerDemande] ---> POST http://repair-maintenance-service/api/repair-requests HTTP/1.1
23:35:21.482 DEBUG [ReparationClient#creerDemande] <--- HTTP/1.1 201 (6ms)
23:35:21.483 DEBUG [MessagerieClient#envoyerMessageSysteme] ---> POST http://interaction-service/api/interactions/messagerie/conversations/systeme HTTP/1.1
23:35:21.488 DEBUG [MessagerieClient#envoyerMessageSysteme] <--- HTTP/1.1 201 Created (5ms)
```


## Vérification côté MS3 : la demande existe

### Demande d'inspection créée dans MS3

```bash
curl -X GET "http://localhost:8083/api/repair-requests/a9d49510-6d53-4491-80e9-665de2840cab"
```

Réponse : **HTTP 200**

```json
{
  "id": "a9d49510-6d53-4491-80e9-665de2840cab",
  "customerId": "00000000-0000-0000-0000-00000000000c",
  "garageId": "aaaaaaaa-0000-0000-0000-000000000002",
  "problemDescription": "Inspection avant achat - annonce #1 (Renault Clio 5 - tres bon etat) : Verifier aussi l'embrayage",
  "urgency": "LOW",
  "status": "SUBMITTED",
  "quotedPrice": null,
  "currency": null,
  "garageComment": null,
  "garageServiceId": "dc74873e-af5a-445d-88cd-1afb68cac2fa",
  "garageServiceName": "Remplacement plaquettes de frein",
  "vehicle": {
    "vehicleBrand": "Renault",
    "vehicleModel": "Clio 5",
    "vehicleYear": 2020,
    "licensePlate": "123 TU 1435",
    "mileageKm": 61000
  },
  "createdAt": "2026-12-10T22:35:21.480208Z",
  "updatedAt": "2026-12-10T22:35:21.480208Z"
}
```

- OK — Demande d'inspection créée dans MS3 → HTTP 200
- OK — Demande LOW pour l'acheteur 12, avec la plaque de la voiture A

## Vérification côté MS6 : le vendeur est prévenu

### Messages de la conversation (vus par le vendeur 7)

```bash
curl -X GET "http://localhost:8086/api/interactions/messagerie/conversations/1/messages?userId=7"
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
    },
    {
      "id": 3,
      "conversationId": 1,
      "auteurId": null,
      "type": "SYSTEME",
      "contenu": "L'acheteur a demande une inspection avant achat : Remplacement plaquettes de frein (420 TND) chez un garage partenaire. Reference MS3 : a9d49510-6d53-4491-80e9-665de2840cab. Merci de convenir d'un rendez-vous pour presenter le vehicule.",
      "envoyeLe": "2026-12-10T22:35:21.000Z"
    }
  ]
}
```

- OK — Messages de la conversation (vus par le vendeur 7) → HTTP 200
- OK — Message SYSTEME contenant la référence MS3

## Le score ne change pas

### Historique de la voiture A après l'inspection

```bash
curl -X GET "http://localhost:8081/api/listings/1/historique-entretien"
```

Réponse : **HTTP 200**

```json
{
  "annonceId": 1,
  "vehicule": "Renault Clio 5 2020",
  "critereRecherche": "IMMATRICULATION",
  "nombreInterventions": 3,
  "interventionsTerminees": 3,
  "interventionsEnCours": 0,
  "interventionsUrgentes": 1,
  "coutTotalEntretien": 1970.0,
  "derniereIntervention": "2026-12-10T22:35:02.943585Z",
  "scoreFiabilite": 80,
  "niveauFiabilite": "EXCELLENT",
  "recommandation": "Vehicule bien entretenu, historique rassurant.",
  "interventions": [
    {
      "id": "a9d49510-6d53-4491-80e9-665de2840cab",
      "date": "2026-12-10T22:35:21.480208Z",
      "description": "Inspection avant achat - annonce #1 (Renault Clio 5 - tres bon etat) : Verifier aussi l'embrayage",
      "prestation": "Remplacement plaquettes de frein",
      "statut": "SUBMITTED",
      "urgence": "LOW",
      "prix": null,
      "devise": null
    },
    {
      "id": "60d4251c-c1f3-407d-bccf-cd7497c109ba",
      "date": "2026-12-10T22:35:02.943585Z",
      "description": "Embrayage qui patine",
      "prestation": null,
      "statut": "COMPLETED",
      "urgence": "HIGH",
      "prix": 1200.0,
      "devise": "TND"
    },
    {
      "id": "aeabfa55-c6ab-4b6d-9106-7274cba399ce",
      "date": "2026-12-10T22:35:02.938201Z",
      "description": "Bruit au freinage",
      "prestation": "Remplacement plaquettes de frein",
      "statut": "COMPLETED",
      "urgence": "MEDIUM",
      "prix": 420.0,
      "devise": "TND"
    },
    {
      "id": "acf520a1-abfd-414d-81e2-5e702f5a5a60",
      "date": "2026-12-10T22:35:02.927771Z",
      "description": "Vidange 30 000 km",
      "prestation": "Vidange complete + filtres",
      "statut": "COMPLETED",
      "urgence": "LOW",
      "prix": 350.0,
      "devise": "TND"
    }
  ]
}
```

- OK — Historique de la voiture A après l'inspection → HTTP 200
- OK — Inspection listée mais score toujours 80

## Cas d'erreur

### Prestation inconnue dans MS3

```bash
curl -X POST "http://localhost:8081/api/listings/1/inspection" \
  -H "Content-Type: application/json" \
  -d '{"acheteurId": 12, "garageServiceId": "11111111-2222-3333-4444-555555555555"}'
```

Réponse : **HTTP 404**

```json
{
  "status": 404,
  "error": "Not Found",
  "message": "Prestation 11111111-2222-3333-4444-555555555555 introuvable dans MS3"
}
```

- OK — Prestation inconnue dans MS3 → HTTP 404
