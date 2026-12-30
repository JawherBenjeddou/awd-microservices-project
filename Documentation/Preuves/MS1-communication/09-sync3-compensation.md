# SYNC 3 — Compensation : MS6 en panne pendant une inspection avant achat

L'inspection avant achat (SYNC 3) écrit dans deux services : MS3 (la demande) puis MS6 (le message au vendeur). Si MS6 ne répond pas, la demande déjà créée dans MS3 est supprimée : aucun garage ne reçoit une inspection dont le vendeur n'est pas informé. Test : on arrête MS6, on demande une inspection, puis on redémarre MS6 et on recommence.

### Annonce D (vendeur 7)

```bash
curl -X POST "http://localhost:8081/api/listings" \
  -H "Content-Type: application/json" \
  -d '{"vendeurId": 7, "titre": "Kia Picanto - citadine", "description": "Annonce de demonstration", "prix": 21000, "negociable": true, "statut": "PUBLIEE", "vehicule": {"marque": "Kia", "modele": "Picanto", "annee": 2022, "kilometrage": 18000, "carburant": "ESSENCE", "immatriculation": "400 TU 2310"}}'
```

Réponse : **HTTP 201**

```json
{
  "id": 5,
  "vendeurId": 7,
  "titre": "Kia Picanto - citadine",
  "description": "Annonce de demonstration",
  "prix": 21000,
  "negociable": true,
  "statut": "PUBLIEE",
  "dateCreation": "2026-12-10T23:35:49",
  "vehicule": {
    "id": 5,
    "marque": "Kia",
    "modele": "Picanto",
    "annee": 2022,
    "kilometrage": 18000,
    "carburant": "ESSENCE",
    "immatriculation": "400 TU 2310"
  },
  "photos": []
}
```

- OK — Annonce D (vendeur 7) → HTTP 201

## 1. Arrêt de MS6

- OK — MS6 arrêté (port 8086 libre)

## 2. Inspection demandée pendant que MS6 est arrêté

### L'acheteur 40 demande une inspection

```bash
curl -X POST "http://localhost:8081/api/listings/5/inspection" \
  -H "Content-Type: application/json" \
  -d '{"acheteurId": 40, "garageServiceId": "4ad39b9f-4bb3-4a22-9eb4-73a45ebb81b0"}'
```

Réponse : **HTTP 503**

```json
{
  "status": 503,
  "error": "Service Unavailable",
  "message": "Le service MS6 Messagerie est indisponible, reessayez plus tard",
  "service": "MS6 Messagerie"
}
```

- OK — L'acheteur 40 demande une inspection → HTTP 503

Nombre de demandes dans MS3 avant : **6**, après : **6**.

- OK — La demande créée dans MS3 a été supprimée (aucune demande orpheline)

**Console MS1 : création dans MS3, échec MS6, suppression dans MS3**

```text
23:35:51.833 DEBUG [ReparationClient#trouverPrestation] ---> GET http://repair-maintenance-service/api/garage-services/4ad39b9f-4bb3-4a22-9eb4-73a45ebb81b0 HTTP/1.1
23:35:51.840 DEBUG [ReparationClient#trouverPrestation] <--- HTTP/1.1 200 (5ms)
23:35:51.841 DEBUG [ReparationClient#creerDemande] ---> POST http://repair-maintenance-service/api/repair-requests HTTP/1.1
23:35:51.851 DEBUG [ReparationClient#creerDemande] <--- HTTP/1.1 201 (9ms)
23:35:51.852 DEBUG [MessagerieClient#envoyerMessageSysteme] ---> POST http://interaction-service/api/interactions/messagerie/conversations/systeme HTTP/1.1
23:35:51.852 DEBUG [MessagerieClient#envoyerMessageSysteme] <--- ERROR ConnectException: Connection refused (0ms)
23:35:51.853 DEBUG [ReparationClient#supprimerDemande] ---> DELETE http://repair-maintenance-service/api/repair-requests/f94bdd36-d5e7-4b09-90bf-74296b78038c HTTP/1.1
23:35:51.860 DEBUG [ReparationClient#supprimerDemande] <--- HTTP/1.1 204 (6ms)
23:35:51.860 WARN  [Compensation] Demande d'inspection f94bdd36-d5e7-4b09-90bf-74296b78038c supprimee dans MS3 : MS6 n'a pas pu prevenir le vendeur
```


## 3. Redémarrage de MS6

- OK — MS6 de nouveau joignable depuis MS1 (via Eureka)

### L'acheteur 40 refait sa demande d'inspection

```bash
curl -X POST "http://localhost:8081/api/listings/5/inspection" \
  -H "Content-Type: application/json" \
  -d '{"acheteurId": 40, "garageServiceId": "4ad39b9f-4bb3-4a22-9eb4-73a45ebb81b0"}'
```

Réponse : **HTTP 201**

```json
{
  "demandeInspectionId": "24981d54-80c0-4331-9449-6597223d3820",
  "statutDemande": "SUBMITTED",
  "garageId": "aaaaaaaa-0000-0000-0000-000000000001",
  "prestation": "Vidange complete + filtres",
  "prixEstime": 350.0,
  "devise": "TND",
  "conversationId": 6
}
```

- OK — L'acheteur 40 refait sa demande d'inspection → HTTP 201
- OK — Cette fois la demande est conservée dans MS3
