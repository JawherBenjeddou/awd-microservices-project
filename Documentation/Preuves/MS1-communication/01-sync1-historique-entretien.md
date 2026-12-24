# SYNC 1 — Historique d'entretien et score de fiabilité (MS1 → MS3)

**Besoin métier :** avant d'acheter, l'acheteur veut savoir comment la voiture a été entretenue.

**Fonctionnement :** `GET /api/listings/{id}/historique-entretien`. MS1 appelle MS3 (`GET /api/repair-requests`, client OpenFeign résolu par Eureka), garde les interventions de ce véhicule (même immatriculation, sinon même marque/modèle/année) et calcule un score : 100, −20 par réparation encore ouverte, −15 par intervention urgente (HIGH), −5 par intervention MEDIUM. ≥80 EXCELLENT, ≥60 BON, ≥40 A_SURVEILLER, sinon RISQUE ; aucun historique : INCONNU.

### Voiture A : 3 interventions terminées (LOW, MEDIUM, HIGH)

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

- OK — Voiture A : 3 interventions terminées (LOW, MEDIUM, HIGH) → HTTP 200
- OK — 3 interventions retrouvées par immatriculation
- OK — Score 100 − 15 (HIGH) − 5 (MEDIUM) = 80 → EXCELLENT
- OK — Coût total des interventions terminées = 1970 TND

### Voiture B : réparation HIGH en cours au garage

```bash
curl -X GET "http://localhost:8081/api/listings/2/historique-entretien"
```

Réponse : **HTTP 200**

```json
{
  "annonceId": 2,
  "vehicule": "Peugeot 208 2019",
  "critereRecherche": "IMMATRICULATION",
  "nombreInterventions": 1,
  "interventionsTerminees": 0,
  "interventionsEnCours": 1,
  "interventionsUrgentes": 1,
  "coutTotalEntretien": 0,
  "derniereIntervention": "2026-12-10T22:35:02.947922Z",
  "scoreFiabilite": 65,
  "niveauFiabilite": "BON",
  "recommandation": "Une reparation est encore ouverte : attendez la fin des travaux avant de conclure la vente.",
  "interventions": [
    {
      "id": "21c7c19d-5c88-4852-beaf-f87ef96ba4b0",
      "date": "2026-12-10T22:35:02.947922Z",
      "description": "Fuite de liquide de refroidissement",
      "prestation": null,
      "statut": "IN_PROGRESS",
      "urgence": "HIGH",
      "prix": 900.0,
      "devise": "TND"
    }
  ]
}
```

- OK — Voiture B : réparation HIGH en cours au garage → HTTP 200
- OK — Score 100 − 20 (ouverte) − 15 (HIGH) = 65 → BON, avec alerte réparation en cours

### Annonce inexistante

```bash
curl -X GET "http://localhost:8081/api/listings/999999/historique-entretien"
```

Réponse : **HTTP 404**

```json
{
  "status": 404,
  "error": "Not Found",
  "message": "Listing 999999 not found"
}
```

- OK — Annonce inexistante → HTTP 404

**Console MS1 : appels OpenFeign vers MS3 (nom Eureka, pas d'adresse en dur)**

```text
23:35:21.380 DEBUG [ReparationClient#listerDemandes] ---> GET http://repair-maintenance-service/api/repair-requests HTTP/1.1
23:35:21.388 DEBUG [ReparationClient#listerDemandes] <--- HTTP/1.1 200 (8ms)
23:35:21.394 DEBUG [ReparationClient#listerDemandes] ---> GET http://repair-maintenance-service/api/repair-requests HTTP/1.1
23:35:21.401 DEBUG [ReparationClient#listerDemandes] <--- HTTP/1.1 200 (6ms)
```

