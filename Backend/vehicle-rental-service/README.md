# AutoWorld MS2 — Location de véhicules

Auteure : **Jihen Bjaoui**. MS2 est un service Spring Boot / REST en deux instances (**8082** et **8083**), enregistré
dans Eureka sous le nom `vehicle-rental-service`. Il fait partie de la plateforme AutoWorld :
Config Server, deux registres Eureka, Gateway, Keycloak, RabbitMQ, MS5 (agences) et MS6 (paiements)
sont dans ce dépôt et démarrent ensemble avec Docker Compose (voir le [README racine](../../README.md)).

## Architecture

- **Base : MySQL**, base `rental_db`. Le schéma est créé et mis à jour par JPA. Une réservation
  verrouille la ligne du véhicule (`select ... for update`) : deux clients ne réservent pas le
  même véhicule aux mêmes dates.
- Entités : véhicules, catégories (`CITADINE`, `BERLINE`, `SUV`, `UTILITAIRE`, `LUXE`), tarifs,
  indisponibilités, réservations, contrats et états des lieux (`DEPART`, `RETOUR`). Statuts d'une
  réservation : `EN_ATTENTE_PAIEMENT`, `CONFIRMEE`, `EN_COURS`, `TERMINEE`, `ANNULEE`.
- **Eureka et Actuator** : client des deux registres (8761 et 8762), indicateur de santé
  `rentalBooking`.
- **Config Server** : dans Compose, MS2 lit `vehicle-rental-service.properties` et les réglages
  communs du Config Server (`CONFIG_ENABLED=true`). Lancé seul, il utilise son `application.properties`.
- **OpenFeign + Resilience4j** vers MS5 (`profiles-professionals-service`) et MS6
  (`interaction-service`), avec repli (fallback) quand le service ne répond pas.
- **RabbitMQ**, exchange `autoworld.events` : MS2 consomme `payment.completed` (MS6) et
  `professional.verified` (MS5), et publie `damage.reported`.
- **Keycloak** : serveur de ressources OAuth2, realm `autoworld` (voir « Sécurité »).
- **Gateway** : `/api/rentals/**` et `/api/bookings/**` ; le document OpenAPI de MS2 est dans le
  portail Swagger de la Gateway.
- **Client web** : onglet « Location » de l'application Angular (`Frontend/src/app/location-tab.ts`).

Le profil `test` utilise H2 en mémoire ; il ne demande ni MySQL, ni Eureka, ni Keycloak.

## Démarrage

### Avec la plateforme (recommandé)

Depuis la racine du dépôt :

```powershell
docker compose build config eureka1 profiles parts rental interactions sales repair gateway frontend
docker compose up -d --no-build --wait --wait-timeout 600
```

Ouvrir http://localhost:4200, se connecter (`user` / `password`, ou `admin` / `admin` pour gérer
le parc) et choisir l'onglet **Location**. Sur une base vide, MS2 crée cinq véhicules pour l'agence
« AutoLoc Tunis » (profil professionnel 3 de MS5), grâce à `autoworld.demo-data=true` servi par le
Config Server.

### Les deux instances dans IntelliJ, le reste dans Docker

Voir le mode B du [guide de validation](../../Documentation/VALIDATION-MS2.md) : configurations
partagées `VehicleRentalServiceApplication` (8082) et `MS2-instance-B-8083` (8083), profil `intellij`.

### MS2 seul, à côté de la plateforme

Les autres services tournent dans Compose ; MS2 est lancé depuis l'IDE ou un terminal. Il lui faut
un MySQL local (`localhost:3306`, base `rental_db` créée automatiquement, identifiants
`DB_USERNAME` / `DB_PASSWORD`) et un RabbitMQ local, ou `AUTOWORLD_MESSAGING_ENABLED=false`.

```powershell
Set-Location .\Backend\vehicle-rental-service
.\mvnw.cmd spring-boot:run
```

Sans MS5, publier un véhicule renvoie **503** sauf si la vérification de l'agence est déjà connue
localement. Sans MS6, une réservation reste `EN_ATTENTE_PAIEMENT` et MS2 retente d'ouvrir le
paiement toutes les minutes.

## Démonstration Swagger sans MS5, MS6, Eureka ni RabbitMQ

Le profil opt-in `solo-test` fournit des endpoints de simulation MS5/MS6 pour une démonstration
locale. Il utilise une base MySQL séparée, `rental_db_solo_test`, désactive Eureka, RabbitMQ et
les tentatives de paiement automatiques. Le profil normal et ses intégrations ne sont pas
modifiés. MySQL doit être démarré et l’utilisateur doit pouvoir créer cette base.

Dans un terminal PowerShell :

```powershell
Set-Location .\Backend\vehicle-rental-service
$env:SPRING_PROFILES_ACTIVE = "solo-test"
.\mvnw.cmd spring-boot:run
```

Ouvrir ensuite http://localhost:8082/swagger-ui/index.html. Utiliser l’agence de démonstration
`12345` pour publier un véhicule, puis définir son tarif. Les routes de simulation sont
regroupées sous **Simulation solo (profil solo-test)** :

1. `POST /api/bookings` utilise le faux MS6 local et retourne un identifiant de paiement.
2. `POST /api/test-support/payments/{id}/complete` simule la confirmation pour la réservation
   associée au paiement. La réservation peut alors être acceptée et utilisée pour check-in/out.
3. `GET /api/test-support/events/damages` permet de consulter les événements de dommage capturés
   en mémoire lors d’un checkout avec dommages.

Les fausses routes `/api/pros/**` et `/api/payments/**` ne sont exposées que par ce profil.
Elles servent à montrer le flux fonctionnel de MS2, mais **ne passent pas par les vrais MS5 et MS6**. Les événements de dommage sont capturés localement, pas
publiés dans RabbitMQ. Les données de démonstration restent dans la base dédiée.

Pour revenir au fonctionnement normal, arrêter MS2 avec Ctrl+C puis supprimer uniquement la
variable d’environnement de ce terminal avant de redémarrer :

```powershell
Remove-Item Env:SPRING_PROFILES_ACTIVE
.\mvnw.cmd spring-boot:run
```

## URLs et vérifications

- Application : http://localhost:4200 (onglet Location)
- API via la Gateway : `http://localhost:8080/api/rentals/**` et `/api/bookings/**`
- Swagger centralisé (Gateway) : http://localhost:8080/swagger-ui.html, entrée « MS2 - Location de
  véhicules ». Le bouton **Authorize** attend un jeton Keycloak.
- OpenAPI de MS2 via la Gateway : http://localhost:8080/vehicle-rental/v3/api-docs
- Eureka : http://localhost:8761 (instance `VEHICLE-RENTAL-SERVICE`)
- MS2 lancé seul : http://localhost:8082/actuator/health, http://localhost:8082/swagger-ui/index.html

Actuator expose `health`, `info`, `metrics` et `loggers`. Seuls `health` et `info` sont publics ;
les autres demandent un jeton. `GET /actuator/health` affiche `UP` quand MySQL est accessible et
`rentalBooking: UP`. `rental.booking.enabled=false` place volontairement ce composant en
`OUT_OF_SERVICE`.

## Sécurité (Keycloak)

MS2 valide le jeton du realm `autoworld` relayé par la Gateway
(`security/SecurityConfig.java`). Les rôles du realm deviennent `ROLE_USER`, `ROLE_PRO`, `ROLE_ADMIN`.

| Qui | Peut |
|---|---|
| Tout compte connecté | Consulter le parc, chercher, réserver, voir et annuler **ses** réservations |
| `PRO` | Gérer le parc et les réservations de **son** agence (profil professionnel de MS5) |
| `ADMIN` | Gérer toutes les agences |

- Le client d'une réservation est le profil du jeton (claim `profile_id`, identifiant du profil
  dans MS5) : le `clientId` envoyé dans la requête est ignoré.
- L'agence d'un professionnel est demandée à MS5 avec son jeton (`GET /api/pros/me`).
- **Propagation du jeton** (`security/FeignAuthConfig.java`) : chaque appel OpenFeign repart avec le
  jeton de la requête. Le disjoncteur Resilience4j exécute l'appel dans un autre thread ; le pool
  utilisé recopie le contexte de sécurité, sinon le jeton serait perdu.
- `autoworld.security.enabled=false` ouvre l'API sans jeton : c'est le réglage des profils `test`
  et `solo-test`.

## API MS2

| Méthode | URI | Fonction |
|---|---|---|
| `POST` | `/api/rentals/vehicles` | Publier un véhicule (agence vérifiée) |
| `GET` | `/api/rentals/vehicles/search?ville=Tunis&dateDebut=2026-12-01&dateFin=2026-12-04&categorie=CITADINE` | Chercher les véhicules disponibles |
| `PUT` | `/api/rentals/vehicles/{id}/pricing` | Modifier les tarifs |
| `POST` | `/api/bookings` | Créer une réservation en attente et tenter l’initiation du paiement |
| `PUT` | `/api/bookings/{id}/decision` | Accepter/refuser (`ACCEPTER`/`REFUSER`) |
| `POST` | `/api/bookings/{id}/checkin` | Départ, état des lieux et contrat |
| `POST` | `/api/bookings/{id}/checkout` | Retour et publication éventuelle d’un dommage |
| `GET` | `/api/bookings/history` | Historique du compte connecté |
| `GET` | `/api/bookings` | Client : ses réservations ; agence : celles de son parc ; admin : toutes |
| `GET` | `/api/bookings/{id}/details` | Dossier complet : agence (MS5), paiement (MS6) et prochaine étape |
| `PUT` | `/api/bookings/{id}/vehicle` | Changer de véhicule avant le départ : MS5 vérifie l'agence, MS6 clôt puis rouvre le paiement |
| `DELETE` | `/api/bookings/{id}` | Annuler ; une réservation payée est remboursée par MS6 |
| `GET` | `/api/rentals/vehicles/{id}/agency` | Agence du véhicule, lue dans MS5 (OpenFeign) |
| `POST` `GET` `DELETE` | `/api/rentals/vehicles/{id}/unavailabilities` | Périodes d'indisponibilité |

Les dates de location sont des intervalles **[dateDebut, dateFin)** : le jour de fin n’est pas
compté dans le tarif et une location suivante peut commencer le jour de fin de la précédente.
Un chevauchement avec une indisponibilité ou une réservation active est refusé avec HTTP 409.
Une date de début passée est refusée (400), un départ avant le premier jour aussi (409), ainsi qu'un
kilométrage de retour inférieur à celui du départ (400). Un véhicule qui a des réservations se
désactive mais ne se supprime pas (409). Les erreurs API utilisent `{timestamp, status, error, message, path}`.

Exemple PowerShell, par la Gateway et avec un jeton du compte de démonstration :

```powershell
$token = (Invoke-RestMethod -Method Post `
  -Uri http://localhost:4200/realms/autoworld/protocol/openid-connect/token `
  -Body @{ grant_type = "password"; client_id = "autoworld-client"; username = "user"; password = "password" }).access_token
Invoke-RestMethod -Headers @{ Authorization = "Bearer $token" } `
  -Uri "http://localhost:8080/api/rentals/vehicles/search?ville=Tunis&dateDebut=2027-03-01&dateFin=2027-03-04"
```

## Échanges avec MS5 et MS6

**MS5 — profils et professionnels** (Nader Ayedi). Une agence de location est un profil
professionnel de MS5 de type `AGENCE_LOCATION` ; son identifiant est l'`agenceId` des véhicules.

- `GET /api/pros/{id}/verified` → `{proId, verified, statut, type, raisonSociale}`. Un véhicule
  n'est publié que pour une agence de location vérifiée. Si MS5 ne répond pas, MS2 utilise le
  dernier statut qu'il connaît pour cette agence, sinon il renvoie 503.
- `GET /api/pros/{id}` → fiche de l'agence (`raisonSociale`, `ville`, `statut`), rendue par
  `GET /api/rentals/vehicles/{id}/agency` sous la forme `{id, nom, ville, verified}`.
- `GET /api/pros/me` → agence du professionnel connecté.
- Événement `professional.verified` : MS2 met à jour le statut local de l'agence (`proId`).
  Une agence suspendue sort de la recherche et n'accepte plus de réservation ; ses réservations non
  payées sont annulées, les réservations payées sont conservées.

**MS6 — paiements** (module `paiements` de `interaction-service`).

- `POST /api/payments` `{reservationId, clientId, montantLocation, caution, description}` →
  `{paiementId}`. Tant que le paiement n'est pas réglé, répéter l'appel rend le même identifiant.
- Le client paie depuis l'application (`POST /api/payments/{id}/pay`). MS6 publie
  `payment.completed` `{reservationId, paiementId}` ; MS2 le consomme et la réservation passe à
  `CONFIRMEE`. L'identifiant de paiement reçu doit être celui enregistré sur la réservation.
- `POST /api/payments/{id}/refund` : appelé quand une réservation payée est annulée ou refusée.
  Si MS6 ne répond pas, l'annulation échoue (503) et la réservation reste inchangée.
- Si MS6 est indisponible à la réservation, celle-ci reste en attente et MS2 retente l'ouverture
  du paiement (`autoworld.payments.retry-delay-ms`).
- Au check-out avec dommages, MS2 publie `damage.reported` ; MS6 retient la caution.

Les noms Eureka par défaut sont `profiles-professionals-service` (MS5) et `interaction-service`
(MS6). Ils peuvent être surchargés par `PROFILES_SERVICE_NAME`, `PROFILES_SERVICE_URL`,
`PAYMENTS_SERVICE_NAME` et `PAYMENTS_SERVICE_URL`. Une URL vide utilise la découverte Eureka.

## Tests

```powershell
.\mvnw.cmd clean test
```

Tests sur H2, sans Eureka ni RabbitMQ :

- les tests d'origine (règles de réservation, repli Feign, profil `solo-test`, santé) tournent avec
  la sécurité désactivée ;
- `service/DossierLocationServiceTests` vérifie les deux fonctions qui appellent MS5 et MS6 et la
  suspension d'une agence, avec de vrais appels OpenFeign vers un serveur HTTP local ;
- `security/SecuredApiTests` active la sécurité : accès par rôle, client tiré du jeton, agence du
  professionnel, et jeton relayé jusqu'à MS5 et MS6 (un serveur HTTP local tient leur rôle et
  note l'en-tête `Authorization` reçu).

Ces tests ne prouvent pas la disponibilité réelle de MySQL, Eureka, RabbitMQ, MS5 ou MS6 : la
vérification de bout en bout se fait sur la plateforme, avec `node scripts/verify.mjs --rental`
depuis la racine du dépôt.
