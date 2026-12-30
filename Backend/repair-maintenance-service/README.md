> **Version intégrée sur master** — Suivre le [guide Docker Compose](../../README.md) pour la démonstration. Les notes d’atelier ci-dessous décrivent les étapes historiques du service. La Gateway commune écoute sur 8080 et Angular sur 4200. Les requêtes métier exigent un JWT Keycloak.

# AutoWorld — Microservices

Projet **Architecture Web Distribuée** — plateforme AutoWorld.

- **Branche** : `Réparation_entretien`
- **Microservice** : MS3 — Réparation & entretien (`repair-maintenance-service`, port `8083`)
- **Équipe (branche MS3)** : AzmiGHABI

> **Note (fusion dans `master`)** : ce README était à la racine de la branche `Réparation_entretien`. Sur `master`, le serveur Eureka conservé est celui partagé par l'équipe (`Backend/eureka-server`, Spring Boot 3.5 — voir [son README](../eureka-server/README.md)) ; la description du module Eureka ci-dessous correspond à la version de la branche MS3. MS3 s'y enregistre sans changement (mêmes ports `8761` / `8762`).

Ce README documente les ateliers réalisés sur MS3 :

1. **Atelier 1 — Implémentation « Eureka server »** : serveur de découverte + enregistrement du microservice + plusieurs instances.
2. **Atelier 2 — Observabilité avec Spring Boot Actuator** : health, info, metrics, loggers, indicateur de santé personnalisé et propagation de l'état dans Eureka.
3. **Atelier 3 — Communication synchrone avec OpenFeign** : MS3 consommateur de MS1 (`vehicle-sales-service`) pour enrichir les demandes de réparation.
4. **Atelier 4 — Intégrations synchrones et asynchrones** : 7 fonctionnalités métier (4 synchrones vers MS1/MS4/MS5/MS6, 3 asynchrones via RabbitMQ avec MS5 et MS6).

## Architecture

| Composant | Technologie | Port | Nom dans Eureka | État sur cette branche |
|---|---|---|---|---|
| Eureka Server | Spring Boot | 8761 et 8762 | — | Réalisé (2 pairs en haute disponibilité) |
| MS3 — Réparation & entretien | Spring Boot + PostgreSQL | 8083 (2ᵉ instance : 8093) | `REPAIR-MAINTENANCE-SERVICE` | Réalisé |
| Vehicle Sales | Spring Boot | 8081 | `VEHICLE-SALES-SERVICE` | Squelette (branche dédiée) |
| Vehicle Rental | Spring Boot | 8082 | `VEHICLE-RENTAL-SERVICE` | Squelette (branche dédiée) |
| Spare Parts | Spring Boot | 8084 | `SPARE-PARTS-SERVICE` | Squelette (branche dédiée) |
| Profiles & Professionals | Spring Boot | 8085 | `PROFILES-PROFESSIONALS-SERVICE` | Squelette (branche dédiée) |

> Les autres microservices seront enregistrés dans le même serveur Eureka depuis leurs branches respectives. Le dashboard final de l'équipe les affichera tous.

## Versions

- **Spring Boot 4.2.0** et **Spring Cloud 2026.0.0** (paire supportée : le BOM Spring Cloud 2026.0.0 cible Spring Boot 4.2.x).
- Java **17** (Temurin), Maven 3.9+.
- L'atelier propose l'exemple Spring Boot 3.5.x / Spring Cloud 2025.0.x ; le projet utilise la version courante alignée avec la démonstration du professeur (Spring Boot 4.2).

---

# Atelier 1 — Eureka Server

## Ce qui a été fait

- Création du module `Backend/eureka-server` :
  - dépendance `spring-cloud-starter-netflix-eureka-server` ;
  - annotation `@EnableEurekaServer` ;
  - mode isolé par défaut (`application.properties`, port `8761`, `register-with-eureka=false`, `fetch-registry=false`) ;
  - **haute disponibilité** avec deux profils : `peer1` (port `8761`) et `peer2` (port `8762`), qui s'enregistrent mutuellement et répliquent le registre.
- `eureka.server.my-url` est défini sur chaque pair : sans cette propriété, Eureka compare uniquement les *hostnames* (et non les ports) et chaque pair filtrerait l'URL de l'autre, laissant les réplicas vides.
- Configuration de MS3 comme client Eureka :
  - dépendance `spring-cloud-starter-netflix-eureka-client` ;
  - annotation `@EnableDiscoveryClient` ;
  - `eureka.client.service-url.defaultZone=http://localhost:8761/eureka,http://localhost:8762/eureka` (les deux pairs).
- Démarrage de **deux instances** de MS3 (`8083` et `8093`) visibles simultanément sur les deux serveurs Eureka.

## Prérequis

- JDK 17 et Maven installés.
- Docker Desktop démarré (base PostgreSQL de MS3).

## Démarrage (depuis la racine du dépôt, dans Git Bash)

**1) Base PostgreSQL de MS3**

```bash
cd Backend/repair-maintenance-service
docker compose up -d
```

**2) Serveur Eureka pair 1 — port 8761** (terminal 1)

```bash
cd Backend/eureka-server
mvn -DskipTests package
java -jar target/eureka-server-1.0.0.jar --spring.profiles.active=peer1
```

**3) Serveur Eureka pair 2 — port 8762** (terminal 2)

```bash
cd Backend/eureka-server
java -jar target/eureka-server-1.0.0.jar --spring.profiles.active=peer2
```

**4) Instance 1 de MS3** (terminal 3)

```bash
cd Backend/repair-maintenance-service
mvn -DskipTests package
java -jar target/repair-maintenance-service-0.0.1-SNAPSHOT.jar
```

**5) Instance 2 de MS3** (terminal 4)

```bash
cd Backend/repair-maintenance-service
java -jar target/repair-maintenance-service-0.0.1-SNAPSHOT.jar --server.port=8093
```

## Vérification

- Dashboard pair 1 : <http://localhost:8761>
- Dashboard pair 2 : <http://localhost:8762>
- API du registre : <http://localhost:8761/eureka/apps> et <http://localhost:8762/eureka/apps>

Les deux captures ci-dessous montrent le même registre, vu depuis chaque pair : `REPAIR-MAINTENANCE-SERVICE` avec **UP (2)** et les deux instances (`8083` et `8093`). Chaque pair liste l'autre dans *DS Replicas*.

![Dashboard Eureka pair 1 (8761)](../../Documentation/Screenshots/eureka-dashboard.png)

![Dashboard Eureka pair 2 (8762)](../../Documentation/Screenshots/eureka-dashboard-8762.png)

---

# Atelier 2 — Observabilité avec Spring Boot Actuator

## Ce qui a été fait

- Dépendances : `spring-boot-starter-actuator`, `spring-boot-starter-data-jpa`, driver `postgresql`.
- Endpoints exposés : `health`, `info`, `metrics`, `loggers`.
- Détail des composants de santé activé (`show-details=always`).
- Publication de la santé réelle dans Eureka (`eureka.client.healthcheck.enabled=true`).
- Indicateur de santé personnalisé : `ServiceCategoryHealthIndicator` (nom exposé : `serviceCatalog`), qui interroge la table `service_category` via Spring Data JPA.
- Couche JPA minimale pour l'indicateur : entités `ServiceCategory`, `GarageService`, `RepairRequest`, `MaintenanceAppointment`, repositories et données de référence créées au démarrage (`DataSeeder`).
- Endpoint métier `GET /api/service-categories` (et CRUD complet) pour illustrer `http.server.requests`.

## Configuration MS3

`Backend/repair-maintenance-service/src/main/resources/application.properties` :

```properties
spring.application.name=repair-maintenance-service
server.port=8083

# Atelier 1 : enregistrement aupres des deux pairs Eureka (HA)
eureka.client.service-url.defaultZone=http://localhost:8761/eureka,http://localhost:8762/eureka
eureka.client.register-with-eureka=true
eureka.client.fetch-registry=true
eureka.instance.prefer-ip-address=true

management.endpoints.web.exposure.include=health,info,metrics,loggers
management.endpoint.health.show-details=always
eureka.client.healthcheck.enabled=true
management.info.env.enabled=true

info.app.name=Reparation et entretien
info.app.version=1.0.0
info.app.description=Microservice MS3 - reparation et entretien AutoWorld
info.app.team=AzmiGHABI

spring.datasource.url=jdbc:postgresql://localhost:5432/autoworld_repair
spring.datasource.username=autoworld
spring.datasource.password=autoworld
spring.jpa.hibernate.ddl-auto=update
spring.jpa.open-in-view=false
```

## Indicateur de santé personnalisé

`Backend/repair-maintenance-service/src/main/java/com/autoworld/repairmaintenance/health/ServiceCategoryHealthIndicator.java`

Le service est **DOWN** si la table de référence `service_category` est vide (aucune catégorie de prestation = le service ne peut pas fonctionner), et **DOWN** si la base est inaccessible. Le détail renvoie le nombre de catégories actives.

## Documentation OpenAPI / Swagger UI

Swagger est activé via `springdoc-openapi-starter-webmvc-ui` (configuration dans `OpenApiConfig`). Une fois le service démarré :

- Swagger UI : http://localhost:8083/swagger-ui.html (et http://localhost:8093/swagger-ui.html pour la 2e instance)
- OpenAPI JSON : http://localhost:8083/v3/api-docs

Le document couvre les 6 chemins REST : `/api/service-categories`, `/api/service-categories/{id}`, `/api/garage-services`, `/api/garage-services/{id}`, `/api/repair-requests`, `/api/repair-requests/{id}`.

## Endpoints et résultats observés

| Endpoint | Résultat attendu |
|---|---|
| `GET /actuator/health` | `UP` + composants `db`, `serviceCatalog`, `diskSpace`, `ping`, `discoveryComposite` |
| `GET /actuator/info` | nom, version, description et équipe du service |
| `GET /actuator/metrics` | liste des métriques (JVM, HTTP, JDBC/Hikari…) |
| `GET /actuator/metrics/http.server.requests?tag=status:200` | `COUNT` et `MAX` des requêtes HTTP |
| `GET /actuator/metrics/jvm.memory.used` | mémoire JVM utilisée |
| `POST /actuator/loggers/com.autoworld.repairmaintenance` | change le niveau de log sans redémarrage |

Commandes de vérification (Git Bash) :

```bash
curl http://localhost:8083/actuator/health
curl http://localhost:8083/actuator/info
curl http://localhost:8083/actuator/metrics
curl "http://localhost:8083/actuator/metrics/http.server.requests?tag=status:200"
curl http://localhost:8083/actuator/metrics/jvm.memory.used
curl http://localhost:8083/api/service-categories
```

### /actuator/health — UP

![Actuator health UP](../../Documentation/Screenshots/actuator-health-up.png)

On y voit notamment :

```json
"db": { "status": "UP", "details": { "database": "PostgreSQL" } },
"serviceCatalog": { "status": "UP", "details": { "serviceCategories": 4 } }
```

### /actuator/info

![Actuator info](../../Documentation/Screenshots/actuator-info.png)

### /actuator/metrics

Après plusieurs appels à `GET /api/service-categories`, la métrique `http.server.requests` donne par exemple `COUNT = 15` et `MAX = 0.020785` s pour les requêtes en statut 200.

![Actuator metrics](../../Documentation/Screenshots/actuator-metrics.png)

### /actuator/loggers — changement à chaud

```bash
curl -X POST -H "Content-Type: application/json" \
  -d '{"configuredLevel":"DEBUG"}' \
  http://localhost:8083/actuator/loggers/com.autoworld.repairmaintenance
```

Réponse : `HTTP 204`, puis `GET` renvoie `{"configuredLevel":"DEBUG","effectiveLevel":"DEBUG"}` — sans redémarrage.

![Actuator loggers en DEBUG](../../Documentation/Screenshots/actuator-loggers.png)

## Démonstration UP → DOWN → UP (santé réelle dans Eureka)

1. Arrêter la base :

```bash
docker stop autoworld-ms3-postgres
```

2. Après quelques secondes, `GET /actuator/health` renvoie **HTTP 503** avec `"status": "DOWN"` (`db` et `serviceCatalog` en erreur).

![Actuator health DOWN](../../Documentation/Screenshots/actuator-health-down.png)

3. Après le prochain heartbeat (environ 30 s), le dashboard Eureka affiche `DOWN (2)` pour les deux instances — Eureka ne propose plus le service aux autres microservices.

![Dashboard Eureka DOWN](../../Documentation/Screenshots/eureka-dashboard-down.png)

4. Redémarrer la base et attendre le retour à `UP` (30 à 60 s) :

```bash
docker start autoworld-ms3-postgres
curl http://localhost:8083/actuator/health   # de nouveau HTTP 200 / UP
```

> Le bandeau rouge « EMERGENCY! EUREKA MAY BE INCORRECTLY CLAIMING INSTANCES ARE UP… » peut apparaître pendant la démonstration : c'est le mécanisme d'auto-préservation d'Eureka quand les heartbeats diminuent. Les statuts `UP`/`DOWN` affichés restent corrects.

---

## Arrêt et nettoyage

```bash
docker stop autoworld-ms3-postgres
```

Arrêter ensuite les quatre processus Java (Eureka 8761, Eureka 8762, MS3 8083, MS3 8093) avec `Ctrl+C` dans leurs terminaux respectifs.

## Rendu attendu — état

- [x] Serveur Eureka fonctionnel (port 8761)
- [x] Deux serveurs Eureka en haute disponibilité (ports 8761 et 8762) enregistrant les mêmes microservices
- [x] MS3 enregistré comme client Eureka sur les deux pairs
- [x] Deux instances de MS3 visibles simultanément (`8083`, `8093`)
- [x] Captures des tableaux de bord Eureka (8761 et 8762) dans le README
- [x] Actuator : `health`, `info`, `metrics`, `loggers`
- [x] Indicateur de santé personnalisé (`serviceCatalog`)
- [x] Statut de santé publié dans Eureka avec passage `UP` → `DOWN` → `UP`
- [x] README avec le nom du membre de l'équipe et les captures d'écran

---

# Atelier 3 — Communication synchrone avec OpenFeign

## Objectif

MS3 (`repair-maintenance-service`) devient **consommateur** de MS1 (`vehicle-sales-service`) : lorsqu'une demande de réparation référence une annonce de vente (`vehicleListingId`), MS3 interroge MS1 via **OpenFeign + Eureka** (`lb://vehicle-sales-service`) et enrichit sa réponse avec le titre et le prix de l'annonce.

```
Client ──POST /api/repair-requests { vehicleListingId }──▶ MS3 (8083/8093)
                                                             │  OpenFeign (@FeignClient(name="vehicle-sales-service"))
                                                             │  résolution via Eureka, load-balancing
                                                             ▼
                                                    MS1 vehicle-sales-service
                                                    GET /api/listings/{id} ──▶ ListingDto
```

## Configuration

**`pom.xml`** — dépendance OpenFeign :

```xml
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-starter-openfeign</artifactId>
</dependency>
```

**`RepairMaintenanceServiceApplication.java`** :

```java
@EnableDiscoveryClient
@EnableFeignClients
@SpringBootApplication
public class RepairMaintenanceServiceApplication { ... }
```

**`application.properties`** — logs Feign :

```properties
spring.cloud.openfeign.client.config.default.logger-level=basic
logging.level.com.autoworld.repairmaintenance.integration=DEBUG
```

## Code de l'intégration

| Fichier | Rôle |
|---|---|
| `integration/ListingDto.java` | DTO de réponse de MS1 (`id`, `vendeurId`, `titre`, `description`, `prix`, `negociable`, `statut`, `vehicule{marque,modele,annee,kilometrage,carburant}`) |
| `integration/VehicleSalesClient.java` | `@FeignClient(name = "vehicle-sales-service")` → `GET /api/listings/{id}` |
| `domain/RepairRequest.java` | Nouvelle colonne optionnelle `vehicle_listing_id` |
| `web/RepairRequestController.java` | Validation de l'annonce + enrichissement `listingTitle` / `listingPrice` |
| `web/RemoteServiceExceptionHandler.java` | Traduction des erreurs Feign en réponses JSON 404 / 503 / 502 |

Extrait du client :

```java
@FeignClient(name = "vehicle-sales-service")
public interface VehicleSalesClient {

    @GetMapping("/api/listings/{id}")
    ListingDto findById(@PathVariable("id") Long id);
}
```

Règles métier :

1. `vehicleListingId` est **optionnel** : sans lui, la demande est créée normalement (rétro-compatible).
2. S'il est fourni, MS3 vérifie que l'annonce existe **avant** d'enregistrer ; si MS1 la refuse → **404**, si MS1 est injoignable → **503**. Aucun enregistrement partiel.
3. Les champs `listingTitle` et `listingPrice` sont ajoutés dans les réponses `POST`, `PUT`, `GET /{id}`.

## Gestion des erreurs

| Cas | Exception Feign | Réponse MS3 |
|---|---|---|
| Annonce inexistante dans MS1 | `FeignException.NotFound` | **404** `Ressource distante introuvable` |
| MS1 absent du registre Eureka / arrêté | `FeignException.ServiceUnavailable`, `RetryableException` | **503** `Service distant indisponible` |
| Réponse MS1 illisible | `DecodeException` | **502** `Reponse distante illisible` |

## Scénarios de test

Prérequis : Eureka 8761, MS1 8081, MS3 (8083 ou 8093) démarrés, PostgreSQL et MySQL actifs.

### 1. Créer une annonce dans MS1

```bash
curl -s -X POST http://localhost:8081/api/listings \
  -H "Content-Type: application/json" \
  -d '{"vendeurId":1,"titre":"BMW Serie 3 2019 - Test Atelier 3","description":"Annonce de test","prix":45900.00,"negociable":true,"statut":"PUBLIEE","vehicule":{"marque":"BMW","modele":"Serie 3","annee":2019,"kilometrage":78000,"carburant":"DIESEL"}}'
```

→ `201` avec `"id":1`.

### 2. Demande de réparation avec annonce → 201 enrichi

```bash
curl -s -X POST http://localhost:8093/api/repair-requests \
  -H "Content-Type: application/json" \
  -d '{"problemDescription":"Bruit moteur au demarrage","urgency":"HIGH","vehicleListingId":1}'
```

→ `201` :

```json
{"id":"44ad09f2-…","vehicleListingId":1,
 "listingTitle":"BMW Serie 3 2019 - Test Atelier 3","listingPrice":45900.00, …}
```

### 3. Annonce inexistante → 404

```bash
curl -s -X POST http://localhost:8093/api/repair-requests \
  -H "Content-Type: application/json" \
  -d '{"problemDescription":"Test 404","vehicleListingId":999999}'
```

→ `404` :

```json
{"timestamp":"…","status":404,"error":"Ressource distante introuvable",
 "message":"La ressource demandee n'existe pas dans vehicle-sales-service"}
```

### 4. MS1 arrêté → 503, puis reprise

```bash
# arrêter MS1, puis :
curl -s -X POST http://localhost:8093/api/repair-requests \
  -H "Content-Type: application/json" \
  -d '{"problemDescription":"Test 503","vehicleListingId":1}'
# → 503 {"status":503,"error":"Service distant indisponible",
#        "message":"vehicle-sales-service est arrete ou absent du registre Eureka"}

# redémarrer MS1, puis vérifier la reprise :
curl -s http://localhost:8093/api/repair-requests/<id>
# → 200 avec listingTitle / listingPrice
```

### 5. Sans `vehicleListingId` → 201 (rétro-compatibilité)

```bash
curl -s -X POST http://localhost:8093/api/repair-requests \
  -H "Content-Type: application/json" \
  -d '{"problemDescription":"Demande sans annonce"}'
```

→ `201`, `vehicleListingId` / `listingTitle` / `listingPrice` à `null`.

## Preuve dans les logs

```
FeignClientFactoryBean : For 'vehicle-sales-service' URL not provided. Will try picking an instance via load-balancing.
VehicleSalesClient : [VehicleSalesClient#findById] ---> GET http://vehicle-sales-service/api/listings/1 HTTP/1.1
VehicleSalesClient : [VehicleSalesClient#findById] <--- HTTP/1.1 200 (2649ms)
VehicleSalesClient : [VehicleSalesClient#findById] ---> GET http://vehicle-sales-service/api/listings/999999 HTTP/1.1
VehicleSalesClient : [VehicleSalesClient#findById] <--- HTTP/1.1 404 (54ms)
VehicleSalesClient : [VehicleSalesClient#findById] <--- ERROR ConnectException: Connection refused: getsockopt (2046ms)
```

## Rendu Atelier 3

- [x] MS3 consommateur OpenFeign enregistré dans Eureka (`@FeignClient(name="vehicle-sales-service")`)
- [x] DTO de réponse (`ListingDto`) + validation de l'annonce avant enregistrement
- [x] Enrichissement des réponses (`listingTitle`, `listingPrice`)
- [x] Gestion d'erreurs 404 / 503 / 502 au format JSON
- [x] Scénarios de test rejoués (201 enrichi, 404, 503, 201 sans annonce, reprise)
- [x] Logs Feign (`---> GET http://vehicle-sales-service/...`) comme preuve de l'appel

---

# Atelier 4 — Intégrations synchrones et asynchrones (MS3)

## Objectif

Réaliser, **dans MS3 uniquement**, les 7 fonctionnalités demandées, avec de vraies règles métier (aucun CRUD basique) :

| Code | Type | Fonctionnalité | Microservice(s) contacté(s) | Logique métier |
|---|---|---|---|---|
| **F1** | Synchrone (1 service) | Enrichissement d'une demande par l'annonce MS1 | MS1 `vehicle-sales-service` | Validation de l'annonce avant enregistrement (Atelier 3, reprise ici) |
| **F2** | Synchrone (1 service) | **Estimation automatique de devis** | MS1 | Facteurs âge / kilométrage / carburant / urgence calculés à partir du véhicule de l'annonce |
| **F3** | Synchrone (**2 services**) | **Devis complet main d'œuvre + pièces** | MS5 `profiles-professionals-service` + MS4 `spare-parts-service` | Garage vérifié et actif, pièces compatibles avec le véhicule, stock suffisant, total = main d'œuvre + pièces |
| **F4** | Synchrone (**2 services**) | **Prise de rendez-vous fiabilisée** | MS5 + MS6 `interaction-service` | Garage de type GARAGE et ACTIVE, blocage des garages mal notés (< 3,5/5 sur ≥ 3 avis) sauf confirmation explicite |
| **A1** | Asynchrone (consommation) | **Réaction à la suspension d'un garage** | MS5 → RabbitMQ → MS3 | Rejet des demandes en cours, annulation des rendez-vous, désactivation des prestations, **idempotence** |
| **A2** | Asynchrone (publication) | **Notifications de changement de statut** | MS3 → RabbitMQ → MS6 | Événements `repair.request.status-changed` et `repair.appointment.cancelled` |
| **A3** | Asynchrone (publication différée) | **Rappel de rendez-vous** | MS3 → RabbitMQ (TTL + DLX) → MS6 | Message différé à l'heure du rendez-vous ; rappel annulé si le rendez-vous est annulé entre-temps |

```
                        ┌──────────────────────── MS3 repair-maintenance-service ────────────────────────┐
                        │                                                                                │
  Client ──REST──▶  /api/repair-requests/{id}/estimate ──Feign──▶ MS1  GET /api/listings/{id}           │
                    /api/repair-requests/{id}/quote     ──Feign──▶ MS5  GET /api/business-profiles/{id}  │
                                                        ──Feign──▶ MS4  GET /api/parts/compatible       │
                        │                               ──Feign──▶ MS4  POST /api/parts/availability     │
                    /api/appointments                   ──Feign──▶ MS5  GET /api/business-profiles/{id}  │
                                                        ──Feign──▶ MS6  GET /api/reviews/garages/{id}/summary
                        │                                                                                │
                        │  RabbitMQ                                                                      │
                        │   consomme  autoworld.profiles  business.status.changed  (MS5)                 │
                        │   publie    autoworld.repair    repair.request.status-changed                  │
                        │                                 repair.appointment.cancelled / .reminder      │
                        └────────────────────────────────────────────────────────────────────────────────┘
```

## Contrats et services externes

Les microservices MS4, MS5 et MS6 sont des **squelettes vides** sur la branche `master` (seul MS1 est implémenté par l'équipe). MS3 est donc codé **contre les contrats du diagramme d'équipe** (C3, C5, A1) :

| Client Feign | Service cible (Eureka) | Endpoints utilisés |
|---|---|---|
| `integration/VehicleSalesClient` | `vehicle-sales-service` (MS1) | `GET /api/listings/{id}` |
| `integration/profiles/ProfilesClient` | `profiles-professionals-service` (MS5) | `GET /api/business-profiles/{id}` |
| `integration/spareparts/SparePartsClient` | `spare-parts-service` (MS4) | `GET /api/parts/compatible?marque&modele&annee`, `POST /api/parts/availability` |
| `integration/interaction/InteractionClient` | `interaction-service` (MS6) | `GET /api/reviews/garages/{garageId}/summary` |

Chaque client déclare `url = "${integration.xxx.url:}"` :

- **valeur vide** (défaut) → résolution Eureka + load-balancing (`lb://...`) : prêt pour les vrais services de l'équipe ;
- **URL explicite** → appelle un **serveur de simulation** sans toucher au code (démo sans attendre MS4/MS5/MS6).

Le serveur de simulation (`Backend/integration-stubs/stub-services.js`, Node.js sans dépendance) expose les trois contrats sur `18084` (MS4), `18085` (MS5) et `18086` (MS6), et publie des événements réels dans RabbitMQ pour simuler MS5.

## Topologie RabbitMQ

| Élément | Nom | Type / clé |
|---|---|---|
| Exchange MS5 → MS3 | `autoworld.profiles` | topic, clé `business.status.changed` |
| File MS3 (A1) | `ms3.garage-status` | consomme les changements de statut d'un garage |
| Exchange MS3 → MS6 | `autoworld.repair` | topic, clés `repair.request.status-changed`, `repair.appointment.cancelled`, `repair.appointment.reminder` |
| File notifications (A2) | `ms6.notifications.repair` | statuts de demande de réparation |
| File notifications (A2) | `ms6.notifications.appointment` | annulations et rappels de rendez-vous |
| Exchange différé (A3) | `autoworld.repair.delay` | direct, clé `appointment.reminder` |
| File d'attente du rappel | `ms3.appointment.reminder.delay` | TTL par message + DLX `autoworld.repair.dlx` |
| File du rappel échu | `ms3.appointment.reminder` | consommée par MS3 (relais vers MS6) |

## Configuration

**`pom.xml`** — Spring Boot 4.2 sépare l'AMQP générique et RabbitMQ :

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-rabbitmq</artifactId>
</dependency>
```

> `spring-boot-starter-amqp` fournit l'API AMQP 1.0 (`spring-amqp-client`) ; `RabbitTemplate` / `@RabbitListener` (Spring AMQP 4.x) viennent de `spring-boot-starter-rabbitmq`.

**`docker-compose.yml`** — RabbitMQ :

```yaml
  rabbitmq:
    image: rabbitmq:3-management-alpine
    container_name: autoworld-rabbitmq
    environment:
      RABBITMQ_DEFAULT_USER: autoworld
      RABBITMQ_DEFAULT_PASS: autoworld
    ports:
      - "5672:5672"
      - "15672:15672"
```

**`application.properties`** :

```properties
# Atelier 4 : communication synchrone multi-services (MS4, MS5, MS6)
integration.profiles.url=
integration.spare-parts.url=
integration.interaction.url=

# Atelier 4 : messagerie asynchrone RabbitMQ
spring.rabbitmq.host=localhost
spring.rabbitmq.port=5672
spring.rabbitmq.username=autoworld
spring.rabbitmq.password=autoworld
ms3.reminder.lead-minutes=1440
logging.level.com.autoworld.repairmaintenance.messaging=DEBUG
```

## F2 — Estimation automatique de devis (MS1)

`POST /api/repair-requests/{id}/estimate`

```json
{ "garageServiceId": "d23507d0-ae59-458f-a01c-b83c3cd93a92" }
```

Règles :

1. La demande doit être au statut `SUBMITTED` ou `QUOTED` (sinon **409**), la prestation doit exister, être active et appartenir au garage de la demande (sinon **400/409**).
2. La demande doit référencer une annonce MS1 (`vehicleListingId`) ; MS3 lit le véhicule de l'annonce (marque, modèle, année, kilométrage, carburant).
3. Facteurs appliqués (base = prix de la prestation) :

| Critère | Seuil | Facteur |
|---|---|---|
| Âge du véhicule | ≥ 10 ans / ≥ 6 ans | ×1,15 / ×1,08 |
| Kilométrage | > 200 000 km / > 120 000 km | ×1,20 / ×1,10 |
| Carburant | ÉLECTRIQUE ou HYBRIDE / DIESEL | ×1,10 / ×1,05 |
| Urgence | HAUTE / BASSE | ×1,25 / ×0,95 |

4. Durée estimée = durée de la prestation × 1,2 (urgence haute) ou × 0,9 (urgence basse).
5. Résultat : statut `QUOTED`, `quotedPrice` persisté, événement A2 publié.

Réponse observée (BMW 2019, 78 000 km, DIESEL, urgence HAUTE, base 150 TND) :

```json
{"status":"QUOTED","garageServiceName":"Remplacement plaquettes","basePrice":150.00,
 "ageFactor":1.08,"mileageFactor":1,"fuelFactor":1.05,"urgencyFactor":1.25,
 "estimatedPrice":212.63,"currency":"TND","estimatedDurationMinutes":108,
 "explanation":"Devis auto: base 150.00 x age 1.08 x km 1 x carburant 1.05 x urgence 1.25 = 212.63 TND (duree ~108 min)"}
```

## F3 — Devis complet main d'œuvre + pièces (MS5 + MS4)

`POST /api/repair-requests/{id}/quote`

```json
{ "garageServiceId": "d23507d0-ae59-458f-a01c-b83c3cd93a92",
  "parts": [ { "partId": 101, "quantity": 2 }, { "partId": 102, "quantity": 1 } ] }
```

Enchaînement :

1. Validation locale : au moins une pièce, quantités positives (**400**), statut `SUBMITTED`/`QUOTED` (**409**).
2. **MS5** : le garage doit exister, être de type `GARAGE` et `ACTIVE` (**409** sinon).
3. **MS4 compatibilité** : chaque `partId` doit figurer dans les pièces compatibles du véhicule (**409** avec la liste des pièces incompatibles).
4. **MS4 stock** : `allAvailable` doit être vrai (**409** avec le détail demande/stock).
5. Total = main d'œuvre (prix de la prestation) + pièces ; statut `QUOTED` ; événement A2 publié.

Réponse observée (2× Plaquettes 120,00 + 1× Filtre 35,50 = 275,50 + 150,00) :

```json
{"laborPrice":150.00,"partsTotal":275.50,"totalPrice":425.50,"currency":"TND",
 "garageName":"Garage Stub 4444","garageStatus":"ACTIVE",
 "parts":[{"partId":101,"name":"Plaquettes de frein avant","unitPrice":120,"quantity":2,"stock":10,"lineTotal":240,"available":true},
          {"partId":102,"name":"Filtre a huile","unitPrice":35.5,"quantity":1,"stock":25,"lineTotal":35.5,"available":true}]}
```

Erreurs métier observées :

```json
409 {"error":"Conflict","message":"Pieces incompatibles avec BMW Serie 3 2019: [999]"}
409 {"error":"Conflict","message":"Stock insuffisant pour: piece 104 (demande 1, stock 0)"}
```

## F4 — Prise de rendez-vous fiabilisée (MS5 + MS6)

`POST /api/appointments`

```json
{ "customerId": "11111111-1111-1111-1111-111111111111",
  "garageId": "44444444-4444-4444-4444-444444444444",
  "garageServiceId": "d23507d0-ae59-458f-a01c-b83c3cd93a92",
  "repairRequestId": "be96e2c3-4ef8-4eb6-ae2e-ca1c188ae0e6",
  "scheduledAt": "2026-12-07T10:31:00",
  "notes": "Voyant frein allume" }
```

Règles :

1. `garageId` et `garageServiceId` obligatoires, `scheduledAt` strictement futur (**400**).
2. La prestation doit appartenir au garage et être active (**409**).
3. **MS5** : profil de type `GARAGE` et `ACTIVE` (**409**).
4. **MS6** : si la moyenne est **< 3,5/5 sur au moins 3 avis**, le rendez-vous est refusé (**409**) sauf `confirmLowRating: true`.
5. Rendez-vous créé au statut `CONFIRMED`, durée = durée de la prestation, véhicule repris de la demande liée, **rappel A3 programmé**.
6. `PUT /api/appointments/{id}/cancel` : interdit si déjà `CANCELLED`/`COMPLETED`/`NO_SHOW` (**409**), sinon passe à `CANCELLED` et publie l'événement d'annulation (A2).

Refus puis confirmation observés (garage mal noté, 4 avis, 2,5/5) :

```json
409 {"error":"Conflict","message":"Reputation faible: 2.5/5 sur 4 avis. Renvoyer avec confirmLowRating=true pour confirmer malgre tout."}
```

```json
201 {"status":"CONFIRMED","garageAverageRating":2.5,"garageReviewCount":4,"durationMinutes":60, …}
```

## A1 — Réaction asynchrone à la suspension d'un garage (MS5 → MS3)

`GarageStatusListener` consomme `ms3.garage-status`. Evénement consommé :

```json
{"eventId":"fb206dcb-…","businessId":"44444444-…","businessType":"GARAGE",
 "status":"SUSPENDED","occurredAt":"2026-12-07T10:13:20.798Z"}
```

Traitement transactionnel (`SUSPENDED`) :

- demandes `SUBMITTED`/`QUOTED` du garage → `REJECTED` + commentaire « Annulation automatique: garage suspendu (MS5) » ;
- rendez-vous `REQUESTED`/`CONFIRMED` → `CANCELLED` (+ événement A2) ;
- prestations du garage → `active = false`.

`ACTIVE` → réactivation des prestations (les demandes rejetées et rendez-vous annulés restent tels quels).

**Idempotence** : chaque `eventId` est enregistré dans la table `processed_event` ; un rejeu du même événement est ignoré :

```
Garage 44444444-… suspendu: 1 demandes rejetees, 2 rendez-vous annules, 1 prestations desactivees
Evenement fb206dcb-… deja traite (idempotence), ignore
Garage 44444444-… reactive: 1 prestations reactivent
```

## A2 — Publication des changements de statut (MS3 → MS6)

| Événement | Exchange / clé | File | Déclencheur |
|---|---|---|---|
| `RepairStatusChangedEvent` | `autoworld.repair` / `repair.request.status-changed` | `ms6.notifications.repair` | `PUT` changement de statut, F2, F3 |
| `AppointmentCancelledEvent` | `autoworld.repair` / `repair.appointment.cancelled` | `ms6.notifications.appointment` | annulation manuelle ou par A1 |
| `AppointmentReminderEvent` | `autoworld.repair` / `repair.appointment.reminder` | `ms6.notifications.appointment` | rappel échu (A3) |

Aucun événement n'est publié si l'ancien et le nouveau statut sont identiques. Une erreur RabbitMQ est journalisée sans faire échouer la requête HTTP.

Exemple réellement présent dans `ms6.notifications.repair` :

```json
{"eventId":"f1b15218-…","repairRequestId":"be96e2c3-…","customerId":"11111111-…",
 "garageId":"44444444-…","previousStatus":"SUBMITTED","newStatus":"QUOTED",
 "quotedPrice":212.63,"currency":"TND","occurredAt":"2026-12-07T09:25:14.909Z"}
```

## A3 — Rappel de rendez-vous différé (TTL + DLX)

À la création d'un rendez-vous, `RepairEventsPublisher.scheduleReminder` calcule `délai = scheduledAt − now − ms3.reminder.lead-minutes` et publie un `AppointmentReminderEvent` sur `autoworld.repair.delay` avec une **TTL par message**. À l'expiration, RabbitMQ le « dead-letter » vers `autoworld.repair.dlx` (clé `appointment.reminder`), donc dans `ms3.appointment.reminder`. `AppointmentReminderListener` recharge le rendez-vous :

- introuvable ou statut ≠ `CONFIRMED` → **rappel annulé** (log `Rappel annule: ...`) ;
- sinon → log `RAPPEL: ...` puis publication vers MS6 (`ms6.notifications.appointment`).

Preuve observée :

```
Rappel planifie pour le rendez-vous c81bda03-… dans 69 s (delai 0 min)
RAPPEL: rendez-vous c81bda03-… prevu le 2026-12-07T11:10:24 pour le client 11111111-… chez le garage 44444444-…
Rappel annule: rendez-vous 54803d89-… au statut CANCELLED
```

> `ms3.reminder.lead-minutes=1440` par défaut (rappel la veille) ; pour la démo, `0` (rappel à l'heure exacte).

## Prérequis et démarrage de la démo

```bash
# 1) PostgreSQL MS3 + RabbitMQ
cd Backend/repair-maintenance-service
docker compose up -d
docker ps   # autoworld-ms3-postgres + autoworld-rabbitmq
```

```bash
# 2) Eureka (pair 1), MS1, puis le serveur de simulation MS4/MS5/MS6
cd Backend/eureka-server && mvn -DskipTests package && java -jar target/eureka-server-1.0.0.jar --spring.profiles.active=peer1
cd Backend/vehicle-sales-service && java -jar target/vehicle-sales-service-1.0.0.jar
cd Backend && node integration-stubs/stub-services.js
```

```bash
# 3) MS3 avec les URL de simulation (ou sans options pour passer par Eureka)
cd Backend/repair-maintenance-service
mvn -DskipTests package
java -jar target/repair-maintenance-service-0.0.1-SNAPSHOT.jar \
  --server.port=8093 \
  --integration.profiles.url=http://localhost:18085 \
  --integration.spare-parts.url=http://localhost:18084 \
  --integration.interaction.url=http://localhost:18086 \
  --ms3.reminder.lead-minutes=0
```

Vérifier RabbitMQ : http://localhost:15672 (autoworld / autoworld) → onglets *Queues* (`ms3.garage-status`, `ms3.appointment.reminder`, `ms6.notifications.*`).

## Scénario de démonstration complet (Git Bash)

> Script automatique prêt à l'emploi : `bash Documentation/demo-atelier4.sh` depuis la racine du dépôt
> (capture les IDs, calcule les dates futures, vérifie la remise des rappels via les statistiques RabbitMQ).
> Les commandes ci-dessous détaillent chaque étape du script.

> Identifiants utilisés lors de la validation du 2026-12-07 (à recréer si la base est réinitialisée).

### 1) Données de départ

```bash
# Catégorie + prestations (le garage A est bien noté, le garage B est mal noté côté stub MS6)
curl -s -X POST http://localhost:8093/api/service-categories -H "Content-Type: application/json" \
  -d '{"name":"Freinage","description":"Systeme de freinage"}'

curl -s -X POST http://localhost:8093/api/garage-services -H "Content-Type: application/json" -d '{
  "garageId":"44444444-4444-4444-4444-444444444444","name":"Remplacement plaquettes",
  "basePrice":150.00,"currency":"TND","estimatedDurationMinutes":90,
  "categoryId":"0b6c7e92-2415-4ce0-b656-6d96c7f57b9b"}'

curl -s -X POST http://localhost:8093/api/garage-services -H "Content-Type: application/json" -d '{
  "garageId":"33333333-3333-3333-3333-333333333333","name":"Diagnostic freinage",
  "basePrice":80.00,"currency":"TND","estimatedDurationMinutes":60,
  "categoryId":"0b6c7e92-2415-4ce0-b656-6d96c7f57b9b"}'
```

```bash
# Annonce MS1 puis demande de réparation MS3 liée
curl -s -X POST http://localhost:8081/api/listings -H "Content-Type: application/json" \
  -d '{"vendeurId":10,"titre":"BMW Serie 3 320d","description":"Berline diesel","prix":45900.00,
       "negociable":true,"statut":"PUBLIEE",
       "vehicule":{"marque":"BMW","modele":"Serie 3","annee":2019,"kilometrage":78000,"carburant":"DIESEL"}}'

curl -s -X POST http://localhost:8093/api/repair-requests -H "Content-Type: application/json" -d '{
  "customerId":"11111111-1111-1111-1111-111111111111",
  "garageId":"44444444-4444-4444-4444-444444444444",
  "vehicleListingId":2,"problemDescription":"Bruit moteur au demarrage et voyant frein allume",
  "urgency":"HIGH"}'
# → 201, status SUBMITTED, listingTitle/listingPrice enrichis (F1)
```

### 2) F2 — estimation (MS1)

```bash
curl -s -X POST http://localhost:8093/api/repair-requests/be96e2c3-4ef8-4eb6-ae2e-ca1c188ae0e6/estimate \
  -H "Content-Type: application/json" \
  -d '{"garageServiceId":"d23507d0-ae59-458f-a01c-b83c3cd93a92"}'
# → 200, estimatedPrice 212.63 TND, duration 108 min
```

### 3) F3 — devis complet (MS5 + MS4)

```bash
curl -s -X POST http://localhost:8093/api/repair-requests/be96e2c3-4ef8-4eb6-ae2e-ca1c188ae0e6/quote \
  -H "Content-Type: application/json" \
  -d '{"garageServiceId":"d23507d0-ae59-458f-a01c-b83c3cd93a92",
       "parts":[{"partId":101,"quantity":2},{"partId":102,"quantity":1}]}'
# → 200, totalPrice 425.50 TND

# Cas d'erreur
curl -s -X POST http://localhost:8093/api/repair-requests/be96e2c3-4ef8-4eb6-ae2e-ca1c188ae0e6/quote \
  -H "Content-Type: application/json" \
  -d '{"garageServiceId":"d23507d0-ae59-458f-a01c-b83c3cd93a92","parts":[{"partId":104,"quantity":1}]}'
# → 409 Stock insuffisant pour: piece 104 (demande 1, stock 0)

curl -s -X POST http://localhost:8093/api/repair-requests/be96e2c3-4ef8-4eb6-ae2e-ca1c188ae0e6/quote \
  -H "Content-Type: application/json" \
  -d '{"garageServiceId":"d23507d0-ae59-458f-a01c-b83c3cd93a92","parts":[{"partId":999,"quantity":1}]}'
# → 409 Pieces incompatibles avec BMW Serie 3 2019: [999]
```

### 4) F4 — rendez-vous (MS5 + MS6)

```bash
# Garage mal noté : refus puis confirmation explicite
curl -s -X POST http://localhost:8093/api/appointments -H "Content-Type: application/json" -d '{
  "customerId":"11111111-1111-1111-1111-111111111111",
  "garageId":"33333333-3333-3333-3333-333333333333",
  "garageServiceId":"a16aabee-fde3-4bb2-8cc3-18316861a8e9",
  "scheduledAt":"2026-12-07T11:35:00"}'
# → 409 Reputation faible: 2.5/5 sur 4 avis...

curl -s -X POST http://localhost:8093/api/appointments -H "Content-Type: application/json" -d '{
  "customerId":"11111111-1111-1111-1111-111111111111",
  "garageId":"33333333-3333-3333-3333-333333333333",
  "garageServiceId":"a16aabee-fde3-4bb2-8cc3-18316861a8e9",
  "scheduledAt":"2026-12-07T11:35:00","confirmLowRating":true}'
# → 201 CONFIRMED
```

```bash
# Rendez-vous normal (garage A, annonce + demande liées), rappel programmé
curl -s -X POST http://localhost:8093/api/appointments -H "Content-Type: application/json" -d '{
  "customerId":"11111111-1111-1111-1111-111111111111",
  "garageId":"44444444-4444-4444-4444-444444444444",
  "garageServiceId":"d23507d0-ae59-458f-a01c-b83c3cd93a92",
  "repairRequestId":"be96e2c3-4ef8-4eb6-ae2e-ca1c188ae0e6",
  "scheduledAt":"2026-12-07T11:31:00","notes":"Voyant frein allume"}'
# → 201 CONFIRMED + log "Rappel planifie ... dans N s"
```

### 5) A1 — suspension du garage (RabbitMQ)

```bash
# MS5 simule la suspension (événement réel publié dans autoworld.profiles)
curl -s -X POST "http://localhost:18085/simulate/garage-status?garageId=44444444-4444-4444-4444-444444444444&status=SUSPENDED"

sleep 2
curl -s http://localhost:8093/api/repair-requests/be96e2c3-4ef8-4eb6-ae2e-ca1c188ae0e6
# → status REJECTED, commentaire "Annulation automatique: garage suspendu (MS5)"
curl -s http://localhost:8093/api/appointments
# → rendez-vous du garage A en CANCELLED
```

```bash
# Rejeu du même eventId → ignoré (idempotence)
curl -s -u autoworld:autoworld -X POST "http://localhost:15672/api/exchanges/%2F/autoworld.profiles/publish" \
  -H "Content-Type: application/json" -d '{"properties":{"content_type":"application/json",
  "headers":{"__TypeId__":"com.autoworld.repairmaintenance.messaging.events.GarageStatusChangedEvent"}},
  "routing_key":"business.status.changed","payload":"{\"eventId\":\"fb206dcb-4754-44de-8351-20fee820f9e7\",\"businessId\":\"44444444-4444-4444-4444-444444444444\",\"businessType\":\"GARAGE\",\"status\":\"SUSPENDED\",\"occurredAt\":\"2026-12-07T10:13:20.798Z\"}",
  "payload_encoding":"string"}'
# → log "Evenement fb206dcb-... deja traite (idempotence), ignore"

# Réactivation
curl -s -X POST "http://localhost:18085/simulate/garage-status?garageId=44444444-4444-4444-4444-444444444444&status=ACTIVE"
# → log "Garage 44444444-... reactive: 1 prestations reactivent"
```

### 6) A2 / A3 — preuves dans RabbitMQ et les logs

```bash
# Contenu des files de notification MS6
curl -s -u autoworld:autoworld -X POST "http://localhost:15672/api/queues/%2F/ms6.notifications.repair/get" \
  -H "Content-Type: application/json" -d '{"count":1,"ackmode":"ack_requeue_true","encoding":"auto"}'
curl -s -u autoworld:autoworld -X POST "http://localhost:15672/api/queues/%2F/ms6.notifications.appointment/get" \
  -H "Content-Type: application/json" -d '{"count":3,"ackmode":"ack_requeue_true","encoding":"auto"}'

# Attendre l'heure du rappel puis vérifier les logs MS3
grep -E "Rappel planifie|RAPPEL:|Rappel annule" <fichier-de-log-ms3>
```

> Pour une démo fiable, vider la file différée avant de créer les rendez-vous
> (`DELETE /api/queues/%2F/ms3.appointment.reminder.delay/contents`) : RabbitMQ n'évalue la TTL que sur le
> message en **tête** de file, donc un rappel antérieur à échéance plus lointaine bloque ceux qui suivent.
> Avec une file vide et deux rappels de même échéance, la remise se fait à la seconde exacte.

## Tableau récapitulatif des erreurs

| Fonctionnalité | Cas | HTTP | Message |
|---|---|---|---|
| F2/F3 | `garageServiceId` absent | 400 | `garageServiceId est obligatoire` |
| F2/F3 | Prestation inexistante | 400 | `Prestation inconnue: <id>` |
| F2/F3 | Prestation inactive | 409 | `Prestation inactive: <nom>` |
| F2/F3 | Prestation d'un autre garage | 409 | `La prestation appartient au garage <id>, pas a <id>` |
| F2/F3 | Statut non estimable | 409 | `Demande au statut <statut>: un devis n'est possible que pour SUBMITTED ou QUOTED` |
| F2 | Demande sans annonce | 409 | `Estimation impossible: la demande n'est pas liee a une annonce (vehicleListingId)` |
| F3 | Aucune pièce | 400 | `Au moins une piece est requise pour un devis complet` |
| F3 | Garage absent MS5 | 409 | `Garage introuvable dans profiles-professionals-service: <id>` |
| F3 | Garage non actif MS5 | 409 | `Garage <nom> non actif (statut <statut>)` |
| F3 | Pièces incompatibles MS4 | 409 | `Pieces incompatibles avec <marque> <modele> <annee>: [ids]` |
| F3 | Stock insuffisant MS4 | 409 | `Stock insuffisant pour: piece <id> (demande <n>, stock <n>)` |
| F4 | Date passée | 400 | `scheduledAt doit etre une date future` |
| F4 | Garage mal noté | 409 | `Reputation faible: <note>/5 sur <n> avis...` |
| F4 | Annulation d'un RDV annulé | 409 | `Rendez-vous au statut CANCELLED: annulation impossible` |
| Tous | Service distant arrêté (Feign) | 503 | `<service> est arrete ou absent du registre Eureka` |
| Tous | Ressource distante 404 (Feign) | 404 | `La ressource demandee n'existe pas dans <service>` |
| Tous | Réponse distante illisible (Feign) | 502 | `La reponse de <service> ne peut pas etre convertie en DTO` |

## Rendu Atelier 4

- [x] **F1** — enrichissement par MS1 (OpenFeign, Eureka) — validé 201 enrichi / 404 / 503
- [x] **F2** — estimation automatique de devis (MS1) — 212,63 TND / 108 min
- [x] **F3** — devis complet (MS5 + MS4) — 425,50 TND, refus incompatibilité et stock
- [x] **F4** — rendez-vous fiabilisé (MS5 + MS6) — refus réputation 2,5/5, confirmation explicite, annulation
- [x] **A1** — suspension garage via RabbitMQ — rejet / annulation / désactivation, idempotence, réactivation
- [x] **A2** — événements de statut et d'annulation publiés dans `ms6.notifications.*`
- [x] **A3** — rappel différé TTL + DLX, annulation-safe, relais vers MS6
- [x] Stubs externes Node.js pour MS4/MS5/MS6 (contrats du diagramme d'équipe)
- [x] Swagger MS3 : `/api/repair-requests/{id}/estimate`, `/quote`, `/api/appointments`, `/api/garage-services`
- [x] Collection Postman : `Documentation/Postman/atelier-4-ms3-integration.postman_collection.json`

> **Périmètre** : les 2 fonctions synchrones + 2 fonctions asynchrones du **microservice partagé MS6** (Node.js/Express) relèvent du propriétaire de MS6 ; MS3 ne fait que publier vers ses files `ms6.notifications.*` et exposer les contrats consommés. Le module MS3 est complet au regard des 7 fonctionnalités demandées.

---

# Atelier 5 — Sécuriser l'application avec Keycloak (OIDC / OAuth2)

MS3 et la gateway API sont sécurisés en **Resource Server OAuth2** : toute requête `/api/**` exige un jeton JWT émis par Keycloak, les `DELETE` sont réservés au rôle `ADMIN`, et le jeton est propagé dans les appels Feign et RabbitMQ.

## 1) Conteneur Keycloak et ordre de lancement

Service ajouté dans `Backend/repair-maintenance-service/docker-compose.yml` :

```yaml
keycloak:
  image: quay.io/keycloak/keycloak:24.0
  container_name: autoworld-keycloak
  command: ["start-dev", "--import-realm"]
  environment:
    KEYCLOAK_ADMIN: admin
    KEYCLOAK_ADMIN_PASSWORD: admin
    KC_HTTP_ENABLED: "true"
    KC_HOSTNAME_STRICT: "false"
    KC_HEALTH_ENABLED: "true"
  volumes:
    - ./keycloak/realm-export.json:/opt/keycloak/data/import/realm-export.json:ro
  ports:
    - "8180:8080"   # 8080 est déjà pris sur la machine (Jenkins dans WSL)
```

**Ordre de lancement** :

1. `docker compose up -d postgres rabbitmq` (bases + broker) ;
2. `docker compose up -d keycloak` puis attendre que
   `http://localhost:8180/realms/autoworld/.well-known/openid-configuration` réponde **200** (~45 s au premier import) ;
3. Eureka (8761), MS1 (8081), stubs Node (18084/18085/18086) ;
4. MS3 ×2 (8083, 8093) et API Gateway (8090) — leurs `issuer-uri` pointent vers Keycloak, ils doivent démarrer après lui.

> Pourquoi 8180 ? Le port 8080 de l'hôte est occupé par Jenkins (dans WSL, le relais `wslrelay` masque le mappage Docker sur `localhost:8080` : toute requête tombait sur la page de login Jenkins).
> Pour repasser sur 8080, il suffit de libérer le port puis de remettre `"8080:8080"` dans le compose et `http://localhost:8080/realms/autoworld` dans les deux `application.properties`.

## 2) Realm importé au démarrage

Fichier `Backend/repair-maintenance-service/keycloak/realm-export.json` importé automatiquement (`--import-realm`) — logs : `Realm 'autoworld' imported` / `Import finished successfully`.

| Élément | Valeur |
|---|---|
| Realm | `autoworld` |
| Client | `autoworld-client` (public, Direct Access Grants activé, Standard flow) |
| Rôles realm | `USER`, `ADMIN` |
| Utilisateur 1 | `user` / `password` → rôle `USER` |
| Utilisateur 2 | `admin` / `admin` → rôles `USER` + `ADMIN` |
| Console | http://localhost:8180 (admin / admin) |
| Découverte OIDC | http://localhost:8180/realms/autoworld/.well-known/openid-configuration |

Le realm est entièrement reproductible : il est recréé à chaque premier démarrage du conteneur (aucun clic nécessaire dans la console ; la procédure manuelle équivalente reste possible côté dashboard).

## 3) Dépendances et configuration des services

Dans `pom.xml` de MS3 **et** de `api-gateway` :

```xml
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-security-oauth2-resource-server</artifactId>
</dependency>
```

Dans `application.properties` des deux services (même émetteur → même claim `iss`) :

```properties
spring.security.oauth2.resourceserver.jwt.issuer-uri=http://localhost:8180/realms/autoworld
```

## 4) Classes de configuration ajoutées

| Classe | Rôle |
|---|---|
| `repairmaintenance/config/SecurityConfig.java` | `@EnableWebSecurity` : CSRF désactivé ; `/actuator/**`, `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html` publics ; `DELETE /api/**` → `hasRole("ADMIN")` ; le reste → authentifié ; `oauth2ResourceServer().jwt()` avec le convertisseur de rôles |
| `apigateway/config/SecurityConfig.java` | Version réactive `@EnableWebFluxSecurity` / `SecurityWebFilterChain` : actuator, Swagger et `/v3/api-docs` agrégés publics, `anyExchange().authenticated()`, `oauth2ResourceServer().jwt()` |
| `repairmaintenance/config/FeignAuthConfig.java` | `RequestInterceptor` qui recopie le `Authorization: Bearer <jeton>` de `JwtAuthenticationToken` (SecurityContext) dans chaque appel Feign sortant |
| `repairmaintenance/messaging/RepairEventsPublisher.java` | `addBearerToken(Message)` : ajoute l'en-tête AMQP `Authorization: Bearer <jeton>` à chaque événement publié (changement de statut, annulation, rappel différé) |
| `repairmaintenance/messaging/AppointmentReminderListener.java` | Relit le jeton reçu dans l'en-tête AMQP (header > 255 caractères = `LongString` RabbitMQ, ou `Message` Spring AMQP) et le retransmet au rappel publié vers MS6 |

### Conversion des rôles Keycloak → Spring

Keycloak place les rôles dans `realm_access.roles` ; Spring attend des autorités `ROLE_*` :

```java
private Collection<GrantedAuthority> realmRoles(Jwt jwt) {
  Map<String, Object> realmAccess = jwt.getClaim("realm_access");
  if (realmAccess == null || !(realmAccess.get("roles") instanceof Collection<?> roles)) {
    return List.of();
  }
  return ((Collection<String>) roles).stream()
      .map(role -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + role))
      .collect(Collectors.toList());
}
```

`USER` → `ROLE_USER`, `ADMIN` → `ROLE_ADMIN`, donc `hasRole("ADMIN")` protège les `DELETE`.

## 5) Alignement du claim `iss`

Un jeton n'est accepté que si son claim `iss` vaut exactement l'`issuer-uri` du service. MS3 et la gateway tournent **sur la machine hôte** (pas en conteneur) et demandent les jetons à `http://localhost:8180/...` : l'`iss` renvoyé est donc `http://localhost:8180/realms/autoworld`, identique à l'`issuer-uri`. **Aucune modification du fichier `hosts` n'est nécessaire.**

> Alternative si les services étaient conteneurisés : `issuer-uri=http://keycloak:8080/realms/autoworld`, demander les jetons via `http://keycloak:8080`, et ajouter `127.0.0.1 keycloak` dans `C:\Windows\System32\drivers\etc\hosts` pour utiliser ce nom depuis la machine.

## 6) Obtenir un jeton et tester les droits

```bash
# Jeton USER (user / password)
TOKEN=$(curl -s -X POST http://localhost:8180/realms/autoworld/protocol/openid-connect/token \
  -d "grant_type=password" -d "client_id=autoworld-client" \
  -d "username=user" -d "password=password" | grep -o '"access_token":"[^"]*"' | cut -d'"' -f4)

# Jeton ADMIN (admin / admin)
ADMIN=$(curl -s -X POST http://localhost:8180/realms/autoworld/protocol/openid-connect/token \
  -d "grant_type=password" -d "client_id=autoworld-client" \
  -d "username=admin" -d "password=admin" | grep -o '"access_token":"[^"]*"' | cut -d'"' -f4)
```

| Appel (via gateway 8090 ou MS3 8093) | Code attendu | Code observé le 2026-12-23 |
|---|---|---|
| `GET /api/service-categories` sans jeton | 401 Unauthorized | 401 |
| `GET /api/service-categories` avec jeton USER | 200 OK | 200 |
| `GET` avec jeton invalide | 401 Unauthorized | 401 |
| `DELETE /api/service-categories/{id}` avec jeton USER | 403 Forbidden | 403 |
| `DELETE /api/service-categories/{id}` avec jeton ADMIN | 204 No Content | 204 |
| `GET /repair-maintenance/v3/api-docs`, `/actuator/health` sans jeton | 200 OK | 200 |

Preuves de propagation croisées (validées le 2026-12-23) :

- **Feign** : les logs du stub Node affichent `auth=Bearer recu` sur `GET /api/business-profiles/...` (MS5), `GET /api/parts/compatible` et `POST /api/parts/availability` (MS4) lors d'un devis ;
- **RabbitMQ** : la file `ms3.appointment.reminder.delay` porte l'en-tête `Authorization: Bearer eyJ...`, le log MS3 affiche `Rappel <id> : jeton utilisateur propage (sub=...)`, et le rappel republié dans `ms6.notifications.appointment` ainsi que `repair.request.status-changed` dans `ms6.notifications.repair` portent aussi l'en-tête `Authorization: Bearer eyJ...`.

### Captures (dossier `Documentation/Screenshots/atelier-5/`)

| Capture | Contenu |
|---|---|
| `01-keycloak-realm-autoworld.png` | Console d'administration, realm `autoworld` sélectionné |
| `02-keycloak-clients-liste.png` | Liste des clients du realm `autoworld` avec `autoworld-client` |
| `03-keycloak-client-autoworld-client-settings.png` | Client `autoworld-client` : Client ID, nom « AutoWorld client public », Enabled |
| `04-keycloak-client-capability-config.png` | Capability config : Public client (Client authentication Off), Standard flow + Direct access grants activés |
| `05-keycloak-realm-roles.png` | Realm roles : `USER` et `ADMIN` avec leurs descriptions |
| `06-keycloak-utilisateurs.png` | Utilisateurs du realm : `admin` et `user` |
| `07-keycloak-user-admin-roles.png` | Role mapping de l'utilisateur `admin` : `USER` + `ADMIN` |
| `08-keycloak-openid-configuration-issuer.png` | Document OIDC `.well-known/openid-configuration` : `issuer` = `http://localhost:8180/realms/autoworld` |
| `09-rabbitmq-queues.png` | Files RabbitMQ : `ms3.appointment.reminder.delay` (DLX), `ms3.garage-status`, `ms6.notifications.*` |
| `10-rabbitmq-rappel-header-authorization.png` | Message de rappel (`repair.appointment.reminder`) dans `ms6.notifications.appointment` avec l'en-tête `Authorization: Bearer eyJ...` |

> Les captures de la console Keycloak doivent être prises dans le realm **`autoworld`** (sélecteur en haut à gauche), et non dans le realm `master` (qui liste `account`, `admin-cli`, `autoworld-realm`, `broker`, `master-realm`, `security-admin-console`).

## 7) Démo et Postman mis à jour

- `bash Documentation/demo-atelier4.sh` : récupère le jeton USER en étape `[0b]`, ajoute `Authorization: Bearer` à tous les appels MS3, vérifie l'en-tête `Authorization` dans les files MS6 (étape `[7]`), et se termine par l'étape `[10]` 403 (USER) / 204 (ADMIN) sur une catégorie jetable.
- Collection Postman `Documentation/Postman/atelier-4-ms3-integration.postman_collection.json` : dossier **« Atelier 5 - Securite Keycloak (jetons + droits) »** (8 requêtes : jetons USER/ADMIN, 401 sans jeton, 200 avec jeton, 403 USER DELETE, 204 ADMIN DELETE, jeton invalide) + authentification Bearer au niveau collection (`{{tokenUser}}`) appliquée à toutes les requêtes MS3.

## Rendu Atelier 5 — Périmètre MS3 + Gateway

- [x] Conteneur Keycloak dans docker-compose avec ordre de lancement documenté (postgres/rabbitmq → keycloak → services)
- [x] Realm `autoworld` importé automatiquement (client public, rôles USER/ADMIN, utilisateurs user/admin)
- [x] Vérification OIDC : `.well-known/openid-configuration` = 200, `issuer` = `http://localhost:8180/realms/autoworld`
- [x] Dépendance `spring-boot-starter-security-oauth2-resource-server` + `issuer-uri` dans MS3 et la gateway
- [x] `SecurityConfig` servlet (MS3) et réactif (gateway)
- [x] Conversion `realm_access.roles` → `ROLE_*`
- [x] Propagation du jeton : Feign (`FeignAuthConfig`) et RabbitMQ (en-tête AMQP dans `RepairEventsPublisher`, relayé par `AppointmentReminderListener`)
- [x] Claim `iss` aligné (localhost:8180 côté hôte ; alternative `keycloak:8080` + hosts documentée)
- [x] Jetons USER/ADMIN testés : 401 / 200 / 403 / 204

> **Équipe** : cette sécurisation couvre les modules dont j'ai la charge — **MS3 `repair-maintenance-service`** et **API Gateway `api-gateway`**. MS1 (Vente), MS2 (Location), MS4 (Pièces), MS5 (Profils) et MS6 (Avis/Notifications) appartiennent aux autres membres : ils doivent recevoir le même realm (`autoworld`), la même dépendance resource server, leur `SecurityConfig` (chemin DELETE adapté) et, pour les appels internes, `FeignAuthConfig`.
