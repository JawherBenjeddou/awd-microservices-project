> **Version intégrée sur master** — Suivre le [guide Docker Compose](../../README.md) pour la démonstration. Les notes d’atelier ci-dessous décrivent les étapes historiques du service. La Gateway commune écoute sur 8080 et Angular sur 4200. Les requêtes métier exigent un JWT Keycloak.

# vehicle-sales-service — MS1 Vente de véhicules

| Item            | Value                                                        |
|-----------------|--------------------------------------------------------------|
| Owner           | Jawher Benjeddou                                             |
| Port            | 8081 (second instance: 8091)                                 |
| Database        | MySQL `sales_db` on `localhost:3306`, created at startup if missing |
| Name in Eureka  | `VEHICLE-SALES-SERVICE`                                      |
| Stack           | Spring Boot 3.5.16, Spring Cloud 2025.0.0, Java 17, Spring Data JPA, Lombok |
| Package         | `tn.esprit.autoworld.vehiclesales`                           |

What this service contains for the workshop:

- 5 JPA entities with their associations
- one full CRUD, on sale listings (`AnnonceVente`), with the vehicle saved together with its listing
- an Eureka client registered on both Eureka servers
- Spring Boot Actuator: health, info, metrics, loggers
- 4 synchronous features that call MS3 (repair) and MS6 (messaging) with OpenFeign through Eureka,
  and 3 asynchronous features that publish events to RabbitMQ, consumed by MS6: see
  [Communication with other microservices](#communication-with-other-microservices)

## Entities

| Entity          | Table            | Role |
|-----------------|------------------|------|
| `AnnonceVente`  | `annonce_vente`  | A sale listing created by a seller. Owns the CRUD. |
| `Vehicule`      | `vehicule`       | The vehicle sold by a listing. |
| `PhotoVehicule` | `photo_vehicule` | A photo of a listing. |
| `OffreAchat`    | `offre_achat`    | A purchase offer made by a buyer on a listing. |
| `Favori`        | `favori`         | A listing saved by a user. |

```mermaid
classDiagram
    direction LR
    class AnnonceVente {
        Long id
        Long vendeurId
        String titre
        String description
        BigDecimal prix
        boolean negociable
        StatutAnnonce statut
        LocalDateTime dateCreation
    }
    class Vehicule {
        Long id
        String marque
        String modele
        Integer annee
        Integer kilometrage
        Carburant carburant
    }
    class PhotoVehicule {
        Long id
        String url
        Integer ordre
        boolean principale
    }
    class OffreAchat {
        Long id
        Long acheteurId
        BigDecimal montant
        String message
        StatutOffre statut
        LocalDateTime dateOffre
    }
    class Favori {
        Long id
        Long userId
        LocalDateTime dateAjout
    }
    class Carburant {
        <<enumeration>>
        ESSENCE
        DIESEL
        HYBRIDE
        ELECTRIQUE
        GPL
    }
    class StatutAnnonce {
        <<enumeration>>
        BROUILLON
        PUBLIEE
        RESERVEE
        VENDUE
        RETIREE
    }
    class StatutOffre {
        <<enumeration>>
        EN_ATTENTE
        ACCEPTEE
        REFUSEE
        EXPIREE
    }
    AnnonceVente "1" *-- "1" Vehicule : OneToOne
    AnnonceVente "1" *-- "0..*" PhotoVehicule : OneToMany
    AnnonceVente "1" *-- "0..*" OffreAchat : OneToMany
    AnnonceVente "1" *-- "0..*" Favori : OneToMany
    AnnonceVente ..> StatutAnnonce
    Vehicule ..> Carburant
    OffreAchat ..> StatutOffre
```

| Association | Mapping | Cascade |
|-------------|---------|---------|
| `AnnonceVente` → `Vehicule` | `@OneToOne`, foreign key `vehicule_id` in `annonce_vente` | `ALL` + `orphanRemoval` |
| `AnnonceVente` → `PhotoVehicule` | `@OneToMany(mappedBy = "annonce")`, `@ManyToOne` on the photo | `ALL` + `orphanRemoval` |
| `AnnonceVente` → `OffreAchat` | `@OneToMany(mappedBy = "annonce")`, `@ManyToOne` on the offer | `REMOVE` |
| `AnnonceVente` → `Favori` | `@OneToMany(mappedBy = "annonce")`, `@ManyToOne` on the favorite | `REMOVE` |

- A favorite is unique per `(userId, annonce)`.
- `vendeurId`, `acheteurId` and `userId` are ids of profiles owned by MS5. They are plain columns,
  without a foreign key, because each microservice has its own database.
- Deleting a listing deletes its vehicle, photos, offers and favorites.
- JSON recursion is avoided with `@JsonIgnore` on the `annonce` back-reference of photos, offers
  and favorites. There are no DTOs: the controller receives and returns the entity.

## Endpoints

Base URL: `http://localhost:8081`. Swagger UI, to try the endpoints from the browser:
http://localhost:8081/swagger-ui.html

In the integrated platform the same documentation is read through the Gateway, at
http://localhost:8080/swagger-ui.html (definition **MS1 - Vente de vehicules**). Every route needs
a Keycloak token: click **Authorize** and paste an access token, for example the one of `user`:

```bash
curl -s -X POST http://localhost:8080/realms/autoworld/protocol/openid-connect/token \
  -d grant_type=password -d client_id=autoworld-client -d username=user -d password=password
```

Copy the value of `access_token`. **Try it out** then calls the Gateway, which forwards to one of
the two instances of MS1.

| Method | Path | What it does | Status codes |
|--------|------|--------------|--------------|
| POST   | `/api/listings`       | Creates a listing and its vehicle | 201, 400 |
| GET    | `/api/listings`       | Lists all listings | 200 |
| GET    | `/api/listings/{id}`  | Returns one listing | 200, 404 |
| PUT    | `/api/listings/{id}`  | Updates a listing and its vehicle | 200, 400, 404 |
| DELETE | `/api/listings/{id}`  | Deletes a listing | 204, 404 |
| GET    | `/api/listings/hello` | Returns a message with the port of the instance that answered | 200 |

Request body of POST and PUT:

```json
{
  "vendeurId": 7,
  "titre": "Renault Clio 5 - tres bon etat",
  "description": "Premiere main",
  "prix": 48500,
  "negociable": true,
  "statut": "BROUILLON",
  "vehicule": {
    "marque": "Renault",
    "modele": "Clio 5",
    "annee": 2020,
    "kilometrage": 61000,
    "carburant": "ESSENCE"
  }
}
```

- Required: `vendeurId`, `titre`, `prix` (greater than 0) and every field of `vehicule`.
- `statut` is optional and defaults to `BROUILLON`.
- `id` and `dateCreation` are set by the server. `photos` appears in responses only.
- Invalid input returns 400 with one message per invalid field; an unknown id returns 404:

```json
{ "status": 404, "error": "Not Found", "message": "Listing 99 not found" }
```

## Communication with other microservices

MS1 talks to MS3 (`repair-maintenance-service`) and to the Messagerie module of MS6
(`interaction-service`, Node.js). Synchronous calls use OpenFeign clients named after the
Eureka service (`client/ReparationClient`, `client/MessagerieClient`): no address is hard-coded.
Asynchronous events go to RabbitMQ. Proofs of every feature, with real requests, responses and
console output: [../../Documentation/Preuves/MS1-communication/](../../Documentation/Preuves/MS1-communication/README.md).

| # | Type | Feature | Endpoint | Talks to |
|---|------|---------|----------|----------|
| 1 | Sync, 1 service | Maintenance history and reliability score | `GET /api/listings/{id}/historique-entretien` | MS3 |
| 2 | Sync, 1 service | Contact the seller (opens the conversation) | `POST /api/listings/{id}/contact` | MS6 |
| 3 | Sync, 2 services | Book a pre-purchase inspection | `POST /api/listings/{id}/inspection` | MS3 + MS6 |
| 4 | Sync, 2 services | Accept an offer | `PUT /api/listings/{id}/offres/{offreId}/accepter` | MS3 + MS6 |
| 5 | Async | New offer → the seller sees it in the chat | `POST /api/listings/{id}/offres` | RabbitMQ → MS6 |
| 6 | Async | Offer accepted → the other bidders are told | (same call as 4) | RabbitMQ → MS6 |
| 7 | Async | Sale confirmed → every conversation is closed | `PUT /api/listings/{id}/vente` | RabbitMQ → MS6 |

Also: `GET /api/listings/{id}/offres` (offers, newest first) and
`PUT /api/listings/{id}/offres/{offreId}/refuser`.

### Business rules

- **1. History.** MS1 reads the MS3 repair requests and keeps those of the vehicle: same plate
  (`vehicule.immatriculation`, spaces and case ignored), or same brand, model and year when the
  listing has no plate. Score: 100, −20 per repair still open, −15 per HIGH repair, −5 per MEDIUM
  one, never below 0. 80+ `EXCELLENT`, 60+ `BON`, 40+ `A_SURVEILLER`, below `RISQUE`; no record
  gives `INCONNU`. Cancelled or rejected requests and pre-purchase inspections are listed but not
  scored.
- **2. Contact.** The listing must be `PUBLIEE` or `RESERVEE`, and the buyer must not be the
  seller. MS6 returns the existing conversation if the buyer already wrote about this listing.
- **3. Inspection.** Same checks as 2; the garage service (`garageServiceId`, from
  `GET /api/garage-services` on MS3) must exist and be active. MS1 creates the request in MS3 with
  the vehicle of the listing, then posts a system message to the seller in MS6. If MS6 fails, the
  MS3 request is deleted again (compensation) and the call returns 503.
- **4. Accept an offer.** The listing must be `PUBLIEE` and the offer `EN_ATTENTE`. MS3 must have
  no repair `ACCEPTED` or `IN_PROGRESS` for the vehicle: a car at the garage cannot be promised.
  The offer becomes `ACCEPTEE`, every other pending offer `REFUSEE`, the listing `RESERVEE`, and
  the buyer is told in MS6. The MS6 call runs inside the database transaction: if MS6 fails,
  nothing is saved.
- **5. Offer.** The listing must be `PUBLIEE`; the offer cannot exceed the price, must equal it
  when the price is not negotiable, and must be at least 70 % of it otherwise. A buyer has one
  pending offer per listing: a new one turns the previous one `EXPIREE`.
- **7. Sale.** Only a `RESERVEE` listing (an accepted offer) can be sold; it becomes `VENDUE` at
  the accepted price. `RESERVEE` and `VENDUE` cannot be set through `POST` or `PUT`.
- **Moderation.** When the moderation of MS6 removes a listing, MS1 sets it `RETIREE`, refuses its
  open offers and marks it `retireeParModeration`. `RETIREE` alone is a pause its seller ends with
  a `PUT`; a marked listing answers 409 to any `PUT`. Its seller can still delete it.

Errors: 409 when a business rule refuses the operation, 503 (with a `service` field) when MS3 or
MS6 does not answer.

```json
{ "status": 409, "error": "Conflict", "message": "Le vehicule est en reparation (demande MS3 ..., statut IN_PROGRESS) : impossible de reserver la vente avant la fin des travaux" }
```

### RabbitMQ events

MS1 publishes JSON events on the topic exchange `autoworld.vente`, **after** the database commit
(`messaging/VenteEventPublisher`, a `@TransactionalEventListener`). If RabbitMQ is down the change
stays saved and the failure is logged. MS1 also declares the queues and bindings, so an event
published while MS6 is stopped waits in its queue.

| Routing key | Queue (consumed by MS6) | Main fields |
|-------------|-------------------------|-------------|
| `vente.offre.creee` | `messagerie.offre-creee` | `offreId`, `annonceId`, `vendeurId`, `acheteurId`, `montant`, `prixAffiche`, `ecartPourcentage`, `message` |
| `vente.offre.acceptee` | `messagerie.offre-acceptee` | `annonceId`, `acheteurRetenuId`, `montantAccepte`, `offresRefusees[]` (`offreId`, `acheteurId`, `montant`) |
| `vente.annonce.vendue` | `messagerie.annonce-vendue` | `annonceId`, `vendeurId`, `acheteurId`, `prixVente`, `dateVente` |

Every event carries an `evenementId` (UUID); MS6 uses it to ignore an event delivered twice.

MS1 also consumes one event: `ListingRemoved` (exchange `autoworld.events`, queue
`vente.annonce-retiree`), published by the moderation of MS6 (`messaging/ModerationListener`).
The two instances share the queue and lock the listing, so the event is applied once. A failure is
tried five times over about fifteen seconds; a message that cannot be read is dropped at once.

### Ids between services

MS3 identifies customers with a UUID, MS1 with the numeric profile id. MS1 sends user `7` to MS3
as `00000000-0000-0000-0000-000000000007`.

## Run

Start MySQL (XAMPP) and the two Eureka servers first: see
[../eureka-server/README.md](../eureka-server/README.md). For the features that talk to other
services, also start RabbitMQ (`localhost:5672`, user `guest` / `guest`), MS3 and MS6. MS1 starts
without them; the features that need a missing service answer 503.

| RabbitMQ | Install | Start |
|----------|---------|-------|
| Windows | Erlang, then RabbitMQ installers (see the workshop) | `rabbitmq-service start` |
| macOS | `brew install rabbitmq` | `brew services start rabbitmq` |

Management UI: http://localhost:15672 (guest / guest). Override the broker with the
`RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USER` and `RABBITMQ_PASSWORD` environment variables.

```bash
cd Backend/vehicle-sales-service
mvnw.cmd spring-boot:run        # Windows
./mvnw spring-boot:run          # macOS / Linux
```

In IntelliJ, use the shared run configuration **VehicleSales8081** (stored in `.run/`).

At first startup the service creates the `sales_db` database and its tables. The tables start
empty: create a listing with POST.

## Run two instances

Start the first instance, then start a second one on port 8091. Both use the same database.

| Way | How |
|-----|-----|
| IntelliJ, shared config | Run **VehicleSales8091** (it sets the VM option `-Dserver.port=8091`) |
| IntelliJ, by hand | *Run → Edit Configurations*, copy the configuration, then *Modify options → Add VM options* → `-Dserver.port=8091` |
| Command line, Windows | `mvnw.cmd spring-boot:run -Dspring-boot.run.arguments=--server.port=8091` |
| Command line, macOS / Linux | `./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8091` |

Check which instance answers:

```bash
curl http://localhost:8081/api/listings/hello   # Hello from vehicle-sales-service on port 8081
curl http://localhost:8091/api/listings/hello   # Hello from vehicle-sales-service on port 8091
```

Both dashboards (http://localhost:8761/ and http://localhost:8762/) then show
`VEHICLE-SALES-SERVICE` with two instances: `vehicle-sales-service:8081` and
`vehicle-sales-service:8091`. Allow about 30 s for both dashboards to show them.

## Through the API gateway

The gateway (port 8080) exposes this service under the `/vehicle-sales` prefix and load-balances
between its instances. The prefix is removed before the request reaches the service:

| Through the gateway | Reaches MS1 as |
|---------------------|----------------|
| `http://localhost:8080/vehicle-sales/api/listings` | `/api/listings` |
| `http://localhost:8080/vehicle-sales/v3/api-docs`  | `/v3/api-docs` |

`server.forward-headers-strategy=framework` makes the service read the `X-Forwarded-*` headers
sent by the gateway, so the OpenAPI document served through the gateway gives the gateway address
as server URL. Details: [../api-gateway/README.md](../api-gateway/README.md).

## curl examples

Written for macOS / Linux / Git Bash. On Windows cmd, import `postman_collection.json` into
Postman instead: it contains the same requests.

```bash
# Hello
curl http://localhost:8081/api/listings/hello

# Create -> 201
curl -X POST http://localhost:8081/api/listings \
  -H "Content-Type: application/json" \
  -d '{"vendeurId":7,"titre":"Renault Clio 5 - tres bon etat","description":"Premiere main","prix":48500,"negociable":true,"vehicule":{"marque":"Renault","modele":"Clio 5","annee":2020,"kilometrage":61000,"carburant":"ESSENCE"}}'

# List all -> 200
curl http://localhost:8081/api/listings

# Get one -> 200, or 404 if the id does not exist
curl http://localhost:8081/api/listings/1

# Update -> 200
curl -X PUT http://localhost:8081/api/listings/1 \
  -H "Content-Type: application/json" \
  -d '{"vendeurId":7,"titre":"Renault Clio 5 - prix revu","description":"Premiere main","prix":47000,"negociable":false,"statut":"PUBLIEE","vehicule":{"marque":"Renault","modele":"Clio 5","annee":2020,"kilometrage":61500,"carburant":"ESSENCE"}}'

# Delete -> 204
curl -X DELETE http://localhost:8081/api/listings/1
```

## Eureka client

```properties
eureka.client.service-url.defaultZone=http://localhost:8761/eureka,http://localhost:8762/eureka
eureka.client.register-with-eureka=true
eureka.client.fetch-registry=true
eureka.instance.prefer-ip-address=true
eureka.instance.instance-id=${spring.application.name}:${server.port}
```

The service registers with the first Eureka server that answers; the two servers copy the
registration to each other. `instance-id` contains the port, so two instances do not overwrite
each other in the registry.

## Actuator

| URL | Shows |
|-----|-------|
| http://localhost:8081/actuator/health | Status with details: database, Eureka, disk |
| http://localhost:8081/actuator/info | Name, version, description, owner |
| http://localhost:8081/actuator/metrics | Names of the available metrics |
| http://localhost:8081/actuator/metrics/http.server.requests | Count and total time of HTTP requests |
| http://localhost:8081/actuator/loggers | Log level of every logger |

The health status is sent to Eureka (`eureka.client.healthcheck.enabled=true`): when the
database is down, the instance is shown as `DOWN` on the dashboards instead of `UP`.

## Screenshots

Take these with both Eureka servers and both instances (8081 and 8091) running.

| # | What to capture | URL |
|---|-----------------|-----|
| 1 | Eureka server 1 with 2 instances of `VEHICLE-SALES-SERVICE` | http://localhost:8761/ |
| 2 | Eureka server 2 with 2 instances of `VEHICLE-SALES-SERVICE` | http://localhost:8762/ |
| 3 | Health, status `UP` with details | http://localhost:8081/actuator/health |
| 4 | Info | http://localhost:8081/actuator/info |
| 5 | Metrics list | http://localhost:8081/actuator/metrics |
| 6 | HTTP request metric | http://localhost:8081/actuator/metrics/http.server.requests |
| 7 | Loggers | http://localhost:8081/actuator/loggers |
| 8 | DB-down test, health `DOWN` | http://localhost:8081/actuator/health |
| 9 | DB-down test, instances `DOWN` in Eureka | http://localhost:8761/ |
| 10 | Swagger UI with the 6 endpoints | http://localhost:8081/swagger-ui.html |

DB-down test (screenshots 8 and 9):

1. With everything running, stop MySQL in the XAMPP control panel.
2. Open http://localhost:8081/actuator/health: `status` is `DOWN` and the `db` component is `DOWN`.
   The page can take up to 30 s to answer.
3. Wait about 1 min, then refresh http://localhost:8761/: the instances of
   `VEHICLE-SALES-SERVICE` are listed as `DOWN`.
4. Start MySQL again: health returns to `UP`, and so does Eureka after about 30 s.

## Project structure

```
src/main/java/tn/esprit/autoworld/vehiclesales/
  entity/       the 5 JPA entities and their enums
  repository/   Spring Data JPA repositories
  service/      AnnonceVenteService, OffreAchatService, HistoriqueEntretienService,
                MiseEnRelationService; impl/ holds the implementations and the business rules
  controller/   AnnonceVenteController (CRUD + hello), OffreAchatController,
                AnnonceInteractionController (history, contact, inspection, sale)
  dto/          request and response records of the new endpoints
  client/       OpenFeign clients of MS3 and MS6, their DTOs, AppelDistant (error translation)
  messaging/    RabbitMQ exchange/queues, the 3 events, VenteEventPublisher
  exception/    GlobalExceptionHandler (400 / 404 / 409 / 503)
src/main/resources/application.properties   database, Eureka, OpenFeign, RabbitMQ and Actuator settings
postman_collection.json                     CRUD, hello, and the 7 inter-service features
.run/                                       IntelliJ run configurations for 8081 and 8091
```

A request goes controller → service → repository → database.

## Troubleshooting

| Symptom | Fix |
|---------|-----|
| `Communications link failure` at startup | MySQL is not running. Start it in XAMPP. |
| `Access denied for user 'root'` | Your MySQL root has a password. Set the `DB_PASSWORD` environment variable. |
| Warning `HHH000511: The 5.5.5 version for MySQLDialect is no longer supported` | Expected with XAMPP: it ships MariaDB, which reports itself this way. The service works. |
| `Port 8081 was already in use` | An instance is already running. Stop it or start this one on 8091. |
| Instance missing on one Eureka dashboard | Wait about 30 s for replication, then refresh. |
| 503 `Le service MS3 Reparation est indisponible` (or MS6) | The other service is stopped or not yet in Eureka. Start it and wait about 30 s. |
| `[RabbitMQ] Publication impossible` in the log | RabbitMQ is not running. The change is saved, but MS6 was not told. Start RabbitMQ. |
| `PRECONDITION_FAILED - inequivalent arg` at startup | A queue or exchange was declared with other settings. Delete it in the RabbitMQ UI and restart. |
