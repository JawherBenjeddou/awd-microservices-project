# AutoWorld · MS5 Profils & professionnels

Responsable : **Nader Ayedi** · Spring Boot 3.4 / Spring Cloud 2024.0 / Java 21 · Angular 21 · PostgreSQL 16 + PostGIS · Keycloak 26 · RabbitMQ

Identité dans **Keycloak**, profil métier dans **MS5** (lien : `keycloakId` = claim `sub` du JWT).

```
autoworld-ms5/
├─ Backend/
│  ├─ config-server/     :8888  configuration centralisée (lit config-repo/)
│  ├─ eureka-server/     :8761  annuaire des services
│  ├─ api-gateway/       :8080  entrée unique, vérification du JWT, route lb://profile-service
│  └─ profile-service/   :8085  MS5 (PostgreSQL + PostGIS, RabbitMQ, Swagger)
├─ config-repo/          application.yml, eureka-server.yml, api-gateway.yml, profile-service.yml
├─ Frontend/             Angular 21 (keycloak-js, signals, standalone)
├─ keycloak/             autoworld-realm.json (importé au démarrage)
├─ docker/postgres/      création de la base keycloak
└─ docker-compose.yml
```

## Démarrage

### Option A : tout en Docker
```bash
docker compose up -d --build
```
Premier lancement : ~3-5 min (téléchargement Maven + npm). Ordre géré par Compose + retry du client Config.

### Option B : infra en Docker, code depuis l'IDE (recommandé pour développer)
```bash
docker compose up -d postgres keycloak rabbitmq
```
Puis lancer dans cet ordre (IntelliJ ou `mvn spring-boot:run` dans chaque dossier) :
1. `Backend/config-server` (cherche `config-repo/` relativement au dossier de lancement)
2. `Backend/eureka-server`
3. `Backend/profile-service`
4. `Backend/api-gateway`
5. `cd Frontend && npm install && npm start`

## URLs

| Service | URL |
|---|---|
| Application Angular | http://localhost:4200 |
| API Gateway | http://localhost:8080 |
| Swagger MS5 | http://localhost:8085/swagger-ui.html (Authorize → `keycloak`, client `autoworld-frontend`) |
| Eureka | http://localhost:8761 |
| Config MS5 | http://localhost:8888/profile-service/default |
| Keycloak admin | http://localhost:8180 (admin / admin) |
| RabbitMQ | http://localhost:15672 (autoworld / autoworld) |

## Comptes de test (realm `autoworld`)

| Login | Mot de passe | Rôles |
|---|---|---|
| client1 | client1 | USER |
| pro1 | pro1 | USER, PRO |
| admin1 | admin1 | USER, ADMIN |

L'inscription libre est activée : chaque nouveau compte reçoit le rôle `USER`.

## API MS5 (slide 15)

| HTTP | Endpoint | Rôle | Codes |
|---|---|---|---|
| POST | /api/profiles | Créer son profil | 201, 400, 409 |
| GET | /api/profiles/me | Mon profil | 200, 401, 404 |
| POST | /api/my-vehicles | Ajouter un véhicule | 201, 400, 409 |
| GET | /api/my-vehicles/{id} | Véhicule client (MS3) | 200, 404 |
| POST | /api/pros | Créer un profil pro | 201, 400, 409 |
| POST | /api/pros/{id}/documents | Déposer un justificatif (multipart `type` + `file`) | 201, 400, 404 |
| PUT | /api/pros/{id}/verification | Vérifier un pro (ADMIN) | 200, 400, 403, 404 |
| GET | /api/pros/search?type=&ville=&lat=&lng=&radiusKm= | Pros par type, ville, proximité (public) | 200, 400 |
| GET | /api/pros/{id}/verified | Statut vérifié (MS1, MS2, public) | 200, 404 |

Endpoints complémentaires pour le front : `PUT /api/profiles/me`, `GET|PUT|DELETE /api/my-vehicles…`,
`GET /api/pros/me`, `GET /api/pros/pending` (ADMIN), `GET|PUT /api/pros/{id}`,
`GET /api/pros/{id}/documents/{docId}/file`, `PUT /api/pros/{id}/hours`,
`POST|GET /api/pros/{id}/promotions`, `PATCH …/promotions/{pid}/toggle`, `DELETE …/promotions/{pid}`.

### Règles métier
- Un profil par compte Keycloak, un profil pro par utilisateur (409 sinon).
- Vérification : `EN_ATTENTE → VERIFIE | REJETE`, `VERIFIE → SUSPENDU`, `SUSPENDU → VERIFIE`.
  Vérifier exige au moins un justificatif ; rejeter / suspendre exige un motif.
  Un pro rejeté qui dépose un nouveau document repasse `EN_ATTENTE`.
- Recherche : seuls les pros `VERIFIE`. Avec `lat`+`lng` : `ST_DWithin` PostGIS (défaut 20 km, max 500), tri par distance.

## Événements RabbitMQ (exchange topic `autoworld.events`)

| Sens | Événement | Routing key | Queue MS5 | Effet |
|---|---|---|---|---|
| Publie → MS1, MS2 | ProfessionalVerified | `professional.verified` | — | après commit de la décision admin |
| Consomme ← MS1 | VehicleSold | `vehicle.sold` | `profile.vehicle-sold` | véhicule transféré à l'acheteur (ou retiré) |
| Consomme ← MS3 | RepairCompleted | `repair.completed` | `profile.repair-completed` | mise à jour du kilométrage |
| Consomme ← MS6 | ReviewPosted | `review.posted` | `profile.review-posted` | recalcul de la note moyenne |

Payloads JSON attendus (à partager avec l'équipe) :
```json
// professional.verified (publié)
{ "proId": 1, "keycloakId": "…", "type": "GARAGE", "raisonSociale": "Garage Atlas", "statut": "VERIFIE", "verified": true, "occurredAt": "2026-11-26T10:00:00Z" }
// vehicle.sold
{ "listingId": 12, "sellerId": "<keycloakId>", "buyerId": "<keycloakId>", "vin": "VF1…", "immatriculation": "123 TU 4567", "occurredAt": "…" }
// repair.completed
{ "appointmentId": 5, "garageId": 1, "vehiculeId": 3, "kilometrage": 84500, "occurredAt": "…" }
// review.posted
{ "reviewId": 9, "profilProId": 1, "note": 4, "occurredAt": "…" }
```
Test manuel : RabbitMQ UI → Exchanges → `autoworld.events` → *Publish message* avec la routing key et le JSON
(propriété `content_type` = `application/json`).

## Scénario de démo rapide
1. `pro1` se connecte → crée son profil → *Espace pro* → crée « Garage Atlas » (📍 position) → dépose un PDF.
2. `admin1` → *Admin* → ouvre le justificatif → **Vérifier** → `ProfessionalVerified` part dans RabbitMQ.
3. `client1` → *Trouver un pro* → « À proximité » → le garage apparaît avec sa distance.
4. `client1` → *Mes véhicules* → ajoute un véhicule (son ID est celui qu'utilise MS3).

## Pour les autres microservices
- Ajouter la route dans `config-repo/api-gateway.yml` (exemples commentés).
- Feign vers MS5 : `@FeignClient(name = "profile-service")` → `GET /api/pros/{id}/verified`, `GET /api/my-vehicles/{id}`.
- Même config JWT : copier le bloc `spring.security.oauth2.resourceserver` de `profile-service.yml`.

## Notes techniques
- **Issuer Keycloak** : `KC_HOSTNAME=http://localhost:8180` → les tokens portent `iss=http://localhost:8180/realms/autoworld`
  (vu par le navigateur). Dans Docker, les services lisent les clés via `http://keycloak:8180` (`jwk-set-uri`) et valident l'issuer séparément.
- **Base** : `ddl-auto=update` crée le schéma, colonne `geometry(Point,4326)`. Pour la prod : Flyway + index GIST sur `location`.
- **CORS** : géré par la Gateway (`DedupeResponseHeader` évite les doublons).
- Réinitialiser les données : `docker compose down -v`.
