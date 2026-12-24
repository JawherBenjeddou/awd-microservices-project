# Jeu de données de la démonstration

Données créées avant les tests : l'historique de garage de deux voitures dans MS3 (réparation) et leurs annonces dans MS1 (vente). Les plaques sont propres à cette exécution.


## Prestations des garages partenaires (MS3)

### Lister les prestations

```bash
curl -X GET "http://localhost:8083/api/garage-services"
```

Réponse : **HTTP 200**

```json
[
  {
    "id": "dc74873e-af5a-445d-88cd-1afb68cac2fa",
    "garageId": "aaaaaaaa-0000-0000-0000-000000000002",
    "name": "Remplacement plaquettes de frein",
    "description": "Remplacement des plaquettes avant et controle du niveau de liquide",
    "basePrice": 420.0,
    "currency": "TND",
    "estimatedDurationMinutes": 90,
    "active": true,
    "categoryId": "f94781cc-4bef-4d37-a9f5-10bd731641fb",
    "categoryName": "Freinage"
  },
  {
    "id": "4ad39b9f-4bb3-4a22-9eb4-73a45ebb81b0",
    "garageId": "aaaaaaaa-0000-0000-0000-000000000001",
    "name": "Vidange complete + filtres",
    "description": "Vidange huile moteur 5W30 et remplacement des trois filtres",
    "basePrice": 350.0,
    "currency": "TND",
    "estimatedDurationMinutes": 60,
    "active": true,
    "categoryId": "ccf04776-7ac3-43a4-a502-35a8b6497f2c",
    "categoryName": "Vidange et filtres"
  }
]
```

- OK — Lister les prestations → HTTP 200

## Historique de garage de la voiture A (Renault Clio 5 2020, 123 TU 1435) dans MS3

### Intervention terminée : Vidange 30 000 km

```bash
curl -X POST "http://localhost:8083/api/repair-requests" \
  -H "Content-Type: application/json" \
  -d '{"customerId": "00000000-0000-0000-0000-000000000007", "garageId": "aaaaaaaa-0000-0000-0000-000000000001", "problemDescription": "Vidange 30 000 km", "urgency": "LOW", "status": "COMPLETED", "quotedPrice": 350, "currency": "TND", "garageServiceId": "4ad39b9f-4bb3-4a22-9eb4-73a45ebb81b0", "vehicle": {"vehicleBrand": "Renault", "vehicleModel": "Clio 5", "vehicleYear": 2020, "licensePlate": "123 TU 1435", "mileageKm": 30000}}'
```

Réponse : **HTTP 201**

```json
{
  "id": "acf520a1-abfd-414d-81e2-5e702f5a5a60",
  "customerId": "00000000-0000-0000-0000-000000000007",
  "garageId": "aaaaaaaa-0000-0000-0000-000000000001",
  "problemDescription": "Vidange 30 000 km",
  "urgency": "LOW",
  "status": "COMPLETED",
  "quotedPrice": 350,
  "currency": "TND",
  "garageComment": null,
  "garageServiceId": "4ad39b9f-4bb3-4a22-9eb4-73a45ebb81b0",
  "garageServiceName": "Vidange complete + filtres",
  "vehicle": {
    "vehicleBrand": "Renault",
    "vehicleModel": "Clio 5",
    "vehicleYear": 2020,
    "licensePlate": "123 TU 1435",
    "mileageKm": 30000
  },
  "createdAt": "2026-12-10T22:35:02.927771Z",
  "updatedAt": "2026-12-10T22:35:02.927771Z"
}
```

- OK — Intervention terminée : Vidange 30 000 km → HTTP 201

### Intervention terminée : Bruit au freinage

```bash
curl -X POST "http://localhost:8083/api/repair-requests" \
  -H "Content-Type: application/json" \
  -d '{"customerId": "00000000-0000-0000-0000-000000000007", "garageId": "aaaaaaaa-0000-0000-0000-000000000001", "problemDescription": "Bruit au freinage", "urgency": "MEDIUM", "status": "COMPLETED", "quotedPrice": 420, "currency": "TND", "garageServiceId": "dc74873e-af5a-445d-88cd-1afb68cac2fa", "vehicle": {"vehicleBrand": "Renault", "vehicleModel": "Clio 5", "vehicleYear": 2020, "licensePlate": "123 TU 1435", "mileageKm": 30000}}'
```

Réponse : **HTTP 201**

```json
{
  "id": "aeabfa55-c6ab-4b6d-9106-7274cba399ce",
  "customerId": "00000000-0000-0000-0000-000000000007",
  "garageId": "aaaaaaaa-0000-0000-0000-000000000001",
  "problemDescription": "Bruit au freinage",
  "urgency": "MEDIUM",
  "status": "COMPLETED",
  "quotedPrice": 420,
  "currency": "TND",
  "garageComment": null,
  "garageServiceId": "dc74873e-af5a-445d-88cd-1afb68cac2fa",
  "garageServiceName": "Remplacement plaquettes de frein",
  "vehicle": {
    "vehicleBrand": "Renault",
    "vehicleModel": "Clio 5",
    "vehicleYear": 2020,
    "licensePlate": "123 TU 1435",
    "mileageKm": 30000
  },
  "createdAt": "2026-12-10T22:35:02.938201Z",
  "updatedAt": "2026-12-10T22:35:02.938201Z"
}
```

- OK — Intervention terminée : Bruit au freinage → HTTP 201

### Intervention terminée : Embrayage qui patine

```bash
curl -X POST "http://localhost:8083/api/repair-requests" \
  -H "Content-Type: application/json" \
  -d '{"customerId": "00000000-0000-0000-0000-000000000007", "garageId": "aaaaaaaa-0000-0000-0000-000000000001", "problemDescription": "Embrayage qui patine", "urgency": "HIGH", "status": "COMPLETED", "quotedPrice": 1200, "currency": "TND", "garageServiceId": null, "vehicle": {"vehicleBrand": "Renault", "vehicleModel": "Clio 5", "vehicleYear": 2020, "licensePlate": "123 TU 1435", "mileageKm": 30000}}'
```

Réponse : **HTTP 201**

```json
{
  "id": "60d4251c-c1f3-407d-bccf-cd7497c109ba",
  "customerId": "00000000-0000-0000-0000-000000000007",
  "garageId": "aaaaaaaa-0000-0000-0000-000000000001",
  "problemDescription": "Embrayage qui patine",
  "urgency": "HIGH",
  "status": "COMPLETED",
  "quotedPrice": 1200,
  "currency": "TND",
  "garageComment": null,
  "garageServiceId": null,
  "garageServiceName": null,
  "vehicle": {
    "vehicleBrand": "Renault",
    "vehicleModel": "Clio 5",
    "vehicleYear": 2020,
    "licensePlate": "123 TU 1435",
    "mileageKm": 30000
  },
  "createdAt": "2026-12-10T22:35:02.943585Z",
  "updatedAt": "2026-12-10T22:35:02.943585Z"
}
```

- OK — Intervention terminée : Embrayage qui patine → HTTP 201

## Voiture B (Peugeot 208 2019, 200 TU 1435) actuellement au garage dans MS3

### Réparation en cours : fuite de liquide de refroidissement

```bash
curl -X POST "http://localhost:8083/api/repair-requests" \
  -H "Content-Type: application/json" \
  -d '{"customerId": "00000000-0000-0000-0000-000000000009", "garageId": "aaaaaaaa-0000-0000-0000-000000000002", "problemDescription": "Fuite de liquide de refroidissement", "urgency": "HIGH", "status": "IN_PROGRESS", "quotedPrice": 900, "currency": "TND", "vehicle": {"vehicleBrand": "Peugeot", "vehicleModel": "208", "vehicleYear": 2019, "licensePlate": "200 TU 1435", "mileageKm": 72000}}'
```

Réponse : **HTTP 201**

```json
{
  "id": "21c7c19d-5c88-4852-beaf-f87ef96ba4b0",
  "customerId": "00000000-0000-0000-0000-000000000009",
  "garageId": "aaaaaaaa-0000-0000-0000-000000000002",
  "problemDescription": "Fuite de liquide de refroidissement",
  "urgency": "HIGH",
  "status": "IN_PROGRESS",
  "quotedPrice": 900,
  "currency": "TND",
  "garageComment": null,
  "garageServiceId": null,
  "garageServiceName": null,
  "vehicle": {
    "vehicleBrand": "Peugeot",
    "vehicleModel": "208",
    "vehicleYear": 2019,
    "licensePlate": "200 TU 1435",
    "mileageKm": 72000
  },
  "createdAt": "2026-12-10T22:35:02.947922Z",
  "updatedAt": "2026-12-10T22:35:02.947922Z"
}
```

- OK — Réparation en cours : fuite de liquide de refroidissement → HTTP 201

## Annonces dans MS1

### Annonce A (vendeur 7)

```bash
curl -X POST "http://localhost:8081/api/listings" \
  -H "Content-Type: application/json" \
  -d '{"vendeurId": 7, "titre": "Renault Clio 5 - tres bon etat", "description": "Annonce de demonstration", "prix": 48500, "negociable": true, "statut": "PUBLIEE", "vehicule": {"marque": "Renault", "modele": "Clio 5", "annee": 2020, "kilometrage": 61000, "carburant": "ESSENCE", "immatriculation": "123 TU 1435"}}'
```

Réponse : **HTTP 201**

```json
{
  "id": 1,
  "vendeurId": 7,
  "titre": "Renault Clio 5 - tres bon etat",
  "description": "Annonce de demonstration",
  "prix": 48500,
  "negociable": true,
  "statut": "PUBLIEE",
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

- OK — Annonce A (vendeur 7) → HTTP 201

### Annonce B (vendeur 9)

```bash
curl -X POST "http://localhost:8081/api/listings" \
  -H "Content-Type: application/json" \
  -d '{"vendeurId": 9, "titre": "Peugeot 208 Allure", "description": "Annonce de demonstration", "prix": 39000, "negociable": true, "statut": "PUBLIEE", "vehicule": {"marque": "Peugeot", "modele": "208", "annee": 2019, "kilometrage": 72000, "carburant": "DIESEL", "immatriculation": "200 TU 1435"}}'
```

Réponse : **HTTP 201**

```json
{
  "id": 2,
  "vendeurId": 9,
  "titre": "Peugeot 208 Allure",
  "description": "Annonce de demonstration",
  "prix": 39000,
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

- OK — Annonce B (vendeur 9) → HTTP 201
