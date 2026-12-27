# AutoWorld MS2 — Location de véhicules

MS2 est un service Spring Boot / REST, configuré sur le port **8082** sous le nom Eureka
`vehicle-rental-service` (affiché `VEHICLE-RENTAL-SERVICE`). Le serveur Eureka
(`Backend/eureka-server`, port **8761**) et la Gateway (`Backend/gateway-service`, port **8080**)
sont également présents.

## Architecture effectivement présente

- **Base de MS2 : MySQL**, base `rental_db`; connexion locale par défaut à `localhost:3306`.
  Le schéma est créé/mis à jour par JPA. `DB_USERNAME` et `DB_PASSWORD` permettent de changer
  les identifiants. Le code disponible ne configure pas PostgreSQL : à confirmer avec
  l’enseignante si PostgreSQL est une exigence ferme. Aucun diagramme/documentation d’équipe
  n’est inclus dans cette copie du dépôt.
- Le profil `test` utilise H2 en mémoire; il ne requiert ni MySQL ni Eureka.
- Eureka client et Actuator sont configurés dans MS2. Eureka server est dans le dossier frère.
- Les entités couvrent véhicules, catégories (`CITADINE`, `BERLINE`, `SUV`, `UTILITAIRE`,
  `LUXE`), tarifs, indisponibilités, réservations, contrats et états des lieux (`DEPART`,
  `RETOUR`). Les statuts sont `EN_ATTENTE_PAIEMENT`, `CONFIRMEE`, `EN_COURS`, `TERMINEE`,
  `ANNULEE`.
- Feign et RabbitMQ sont des points d’intégration dans le code MS2, pas des services présents
  dans ce dépôt. MS5, MS6/paiement, Config Server, Keycloak et l’application Angular ne sont
  pas fournis. Aucun `docker-compose.yml` n’est fourni non plus.

## Prérequis et démarrage (Windows PowerShell)

Java 17+ et les wrappers Maven fournis sont requis. Démarrer MySQL (par exemple via XAMPP/WAMP)
et s’assurer que l’utilisateur configuré peut créer/utiliser `rental_db`. RabbitMQ local
(`localhost:5672`, identifiants Spring par défaut) est nécessaire pour la messagerie activée.
Pour un essai sans RabbitMQ, désactiver explicitement les échanges; les notifications et la
confirmation asynchrone de paiement ne fonctionneront alors pas.

Depuis la racine de cette copie du projet, démarrer MySQL et RabbitMQ, puis ouvrir les terminaux
Eureka et MS2 ci-dessous. La Gateway se démarre ensuite; voir son
[README](../gateway-service/README.md).

```powershell
# Terminal 1 — registre Eureka
Set-Location .\Backend\eureka-server
.\mvnw.cmd spring-boot:run
```

```powershell
# Terminal 2 — MS2
Set-Location .\Backend\vehicle-rental-service
# Optionnel si RabbitMQ n'est pas démarré (fonctionnalités asynchrones indisponibles)
$env:AUTOWORLD_MESSAGING_ENABLED = "false"
.\mvnw.cmd spring-boot:run
```

Pour le mode complet, démarrer RabbitMQ avant MS2 et ne pas définir `AUTOWORLD_MESSAGING_ENABLED`
à `false`. MS2 s’enregistre auprès de `http://localhost:8761/eureka`. Sans MS5, la publication
d’un véhicule renvoie **503** si aucune vérification d’agence connue localement n’existe; sans MS6,
les réservations restent `EN_ATTENTE_PAIEMENT` et les demandes de paiement ne sont pas confirmées.

Arrêter chaque application par **Ctrl+C** dans son terminal; arrêter MySQL/RabbitMQ selon la
méthode utilisée pour les lancer.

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
Elles servent à montrer le flux fonctionnel de MS2, mais **ne valident pas les vrais contrats
ni les échanges réseau avec MS5/MS6**. Les événements de dommage sont capturés localement, pas
publiés dans RabbitMQ. Les données de démonstration restent dans la base dédiée.

Pour revenir au fonctionnement normal, arrêter MS2 avec Ctrl+C puis supprimer uniquement la
variable d’environnement de ce terminal avant de redémarrer :

```powershell
Remove-Item Env:SPRING_PROFILES_ACTIVE
.\mvnw.cmd spring-boot:run
```

## URLs et vérifications

- Eureka : http://localhost:8761
- MS2 Actuator : http://localhost:8082/actuator/health
- Infos : http://localhost:8082/actuator/info
- Métriques : http://localhost:8082/actuator/metrics
- Swagger UI : http://localhost:8082/swagger-ui/index.html
- OpenAPI : http://localhost:8082/v3/api-docs
- Registre : http://localhost:8761/eureka/apps/VEHICLE-RENTAL-SERVICE
- API via Gateway : `http://localhost:8080`
- Swagger centralisé via Gateway : http://localhost:8080/swagger-ui.html
- Collection Postman Gateway : [AutoWorld-Gateway.postman_collection.json](../gateway-service/postman/AutoWorld-Gateway.postman_collection.json)

Actuator expose `health`, `info`, `metrics` et `loggers`; les détails de santé sont activés.
Ces endpoints et l’API métier n’ont pas d’authentification Keycloak dans ce dépôt : ne pas les
exposer à un réseau non fiable. Le niveau d’un logger peut être changé localement ainsi :

```powershell
Invoke-RestMethod -Method Post `
  -Uri http://localhost:8082/actuator/loggers/com.autoworld.vehiclerental `
  -ContentType "application/json" `
  -Body '{"configuredLevel":"DEBUG"}'
```

`GET /actuator/health` doit afficher `UP` lorsque MySQL est accessible et
`rentalBooking: UP`. `rental.booking.enabled=false` place volontairement ce composant en
`OUT_OF_SERVICE`. La santé Eureka dépend du healthcheck Actuator; attendre plusieurs battements
Eureka après un changement d’état.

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
| `GET` | `/api/bookings/history?clientId=...` | Historique du client |

Les dates de location sont des intervalles **[dateDebut, dateFin)** : le jour de fin n’est pas
compté dans le tarif et une location suivante peut commencer le jour de fin de la précédente.
Un chevauchement avec une indisponibilité ou une réservation active est refusé avec HTTP 409.
Les erreurs API utilisent `{timestamp, status, error, message, path}`.

Exemple PowerShell (recherche valide; une liste vide est normale si aucun véhicule n’est publié) :

```powershell
Invoke-RestMethod `
  -Uri "http://localhost:8082/api/rentals/vehicles/search?ville=Tunis&dateDebut=2026-12-01&dateFin=2026-12-04&categorie=CITADINE"
```

Si l’identifiant n’existe pas, une réservation d’exemple renvoie HTTP 404 avec le format d’erreur
ci-dessus :

```powershell
$body = @{
  vehiculeId = 999999
  clientId = "client-demo"
  dateDebut = "2026-12-01"
  dateFin = "2026-12-04"
} | ConvertTo-Json
try {
  Invoke-RestMethod -Method Post -Uri http://localhost:8082/api/bookings `
    -ContentType "application/json" -Body $body
} catch {
  $_.Exception.Response.StatusCode
}
```

## Contrats externes à valider avec l’équipe

Le code MS2 contient des clients Feign, mais leurs contrats distants ne sont pas vérifiables ici :

- MS5 est supposé répondre à `GET /api/pros/{id}/verified` avec un booléen. Quand MS5 est
  indisponible, MS2 n’admet plus automatiquement une agence inconnue : il utilise une
  vérification locale connue ou renvoie HTTP 503.
- MS6 est supposé accepter `POST /api/payments` avec `reservationId`, `clientId`,
  `montantLocation`, `caution`, `description` et de répondre `{ "paiementId": ... }`. MS2
  s’attend ensuite à un événement RabbitMQ `payment.completed` contenant `reservationId` et
  `paiementId`, sur l’exchange `autoworld.events`. Cet endpoint et cet événement sont une
  **proposition déduite du code MS2, pas un contrat MS6 confirmé**. L’équipe doit confirmer
  l’idempotence de la demande (clé `reservationId` recommandée), le format et la fiabilité
  des événements avant intégration.
- Si MS6 est indisponible, la réservation reste en attente et MS2 retente l’initiation. La
  confirmation exige que l’identifiant de paiement reçu corresponde à celui enregistré pour
  la réservation. Aucun historique de transactions ni service de paiement simulé MS6 n’existe
  dans cette copie : l’équipe doit fournir/valider le service avant de revendiquer cette partie.

Les noms Eureka par défaut sont `professional-service` (MS5) et `interaction-service` (MS6).
Ils peuvent être surchargés par `PROFILES_SERVICE_NAME`, `PROFILES_SERVICE_URL`,
`PAYMENTS_SERVICE_NAME` et `PAYMENTS_SERVICE_URL`. Une URL vide utilise la découverte Eureka.

## Tests

Depuis chaque dossier de service :

```powershell
.\mvnw.cmd clean test
```

Le test MS2 s’exécute avec H2 et les intégrations désactivées; il ne prouve donc pas la
disponibilité réelle de MySQL, Eureka, RabbitMQ, MS5 ou MS6.
