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
- Workshop 3: synchronous calls to MS5 with OpenFeign, purchase offers with business rules
  (see [Workshop 3](#workshop-3--synchronous-communication-with-openfeign))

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

## Workshop 3 — synchronous communication with OpenFeign

MS1 is the **consumer**: a purchase offer links a buyer and a listing. The listing is stored by
MS1, but the buyer and the seller are profiles owned by MS5 (`profiles-professionals-service`).
MS1 reads them over HTTP with OpenFeign, finding MS5 by its Eureka name.

| Workshop (candidature) | AutoWorld |
|------------------------|-----------|
| `candidature` (consumer, :8085) | MS1 `vehicle-sales-service` (:8081) |
| `candidat` (provider) | MS5 `profiles-professionals-service` (:8085, H2): `GET /api/profiles/{id}` |
| `job` with `available` | `AnnonceVente` with `statut = PUBLIEE` (local to MS1) |
| `Application` | `OffreAchat` (`acheteurId` = MS5 id, no foreign key) |
| `/mic3/candidature/applications` | `/api/offers` |

```
Client ──POST /api/offers──▶ MS1 :8081 ──Feign GET http://profiles-professionals-service/api/profiles/{id}──▶ MS5 :8085
                               │  ▲                                                                       │
                               │  └──────── registry fetch (every 30 s) ────── Eureka :8761 ◀── register + heartbeat
                               └──▶ MySQL sales_db (listings, offers)
```

### Pieces

| File | Role |
|------|------|
| `VehicleSalesServiceApplication` | `@EnableFeignClients` |
| `client/ProfileClient` | `@FeignClient(name = "profiles-professionals-service")`, `GET /api/profiles/{id}`. No URL, no port. |
| `client/dto/ProfileDto` | Record with the JSON keys of MS5: `id, firstName, lastName, email, phone, city` |
| `dto/OffreAchatRequest`, `OffreAchatUpdateRequest`, `OffreAchatDetails` | Request bodies and the enriched response |
| `service/impl/OffreAchatServiceImpl` | The 5 rules |
| `controller/OffreAchatController` | `/api/offers` |
| `exception/GlobalExceptionHandler` | Maps remote errors to 404 / 502 / 503 |

`OffreAchat` has a unique constraint on `(acheteur_id, annonce_id)`.

### Rules applied when an offer is created

| # | Rule | Otherwise |
|---|------|-----------|
| 1 | The buyer exists in MS5 (`ProfileClient`) | 404 |
| 2 | The listing exists | 404 |
| 3 | The listing is open to offers (`statut = PUBLIEE`) | 409 |
| 4 | A buyer makes only one offer per listing | 409 |
| 5 | `dateOffre` is not in the future (now when missing) | 400 |

### Endpoints

| Method | Path | What it does |
|--------|------|--------------|
| GET    | `/api/offers/profiles/{id}` | Demo: one profile read from MS5 through Feign |
| GET    | `/api/offers?acheteurId=&annonceId=` | Lists offers, both filters optional |
| GET    | `/api/offers/{id}` | One offer with its listing, buyer and seller (2 Feign calls) |
| POST   | `/api/offers` | Makes an offer (rules 1 to 5) → 201 |
| PUT    | `/api/offers/{id}` | Changes `montant`, `message` or `dateOffre` |
| DELETE | `/api/offers/{id}` | Withdraws an offer → 204 |

```json
POST /api/offers
{ "acheteurId": 1, "annonceId": 1, "montant": 46000, "message": "Interested", "dateOffre": "2026-12-01T09:00:00" }
```

### Remote errors

| Situation | Exception | Answer of MS1 |
|-----------|-----------|---------------|
| Unknown profile in MS5 | `FeignException.NotFound` | 404 |
| MS5 stopped but still in the registry (connection refused, timeout) | `RetryableException` | 503 |
| MS5 absent from Eureka (load balancer has no instance) | `FeignException` (status 503) | 503 |
| MS5 JSON cannot be read into `ProfileDto` | `DecodeException` | 502 |

Feign logs each call (`logger-level=basic`):
`[ProfileClient#findById] ---> GET http://profiles-professionals-service/api/profiles/1 HTTP/1.1`

### Tests

Startup order: MySQL, Eureka, MS5, MS1. Wait until both services show on http://localhost:8761/.
Create one listing with `"statut":"PUBLIEE"` and one left as `BROUILLON` first.

| # | Scenario | Expected |
|---|----------|----------|
| 1 | Offer by buyer 1 on the published listing | 201 Created |
| 2 | Same buyer, same listing again | 409 Conflict |
| 3 | Offer on a `BROUILLON` listing, or after PUT `"statut":"RETIREE"` | 409 Conflict |
| 4 | Offer with `acheteurId` 99 | 404 Not Found |
| 5 | Stop MS5, then make an offer | 503 Service Unavailable |
| 6 | Look at the MS1 console | `---> GET http://profiles-professionals-service/...` lines |

## Run

Start MySQL (XAMPP) and the two Eureka servers first: see
[../eureka-server/README.md](../eureka-server/README.md).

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
  service/      AnnonceVenteService, impl/ holds its implementation
  controller/   AnnonceVenteController (CRUD + hello)
  exception/    ResourceNotFoundException and GlobalExceptionHandler (400 / 404)
src/main/resources/application.properties   database, Eureka and Actuator settings
postman_collection.json                     the CRUD and hello requests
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
