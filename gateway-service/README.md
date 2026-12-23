# AutoWorld API Gateway

Point d'accès unique aux API métier présentes dans cette copie du dépôt. Le service utilise
Spring Boot 4.1.2, Spring Cloud 2025.1.3 et écoute sur le port **8080**.

## Services présents et limites

- `vehicle-rental-service` (MS2) : route Eureka `lb://vehicle-rental-service`.
- `vehicle-sales-service` : module sibling découvert dans `..\awd-microservices-project`,
  enregistré sous `vehicle-sales-service`. Il n'a actuellement aucun contrôleur métier;
  seule sa véritable santé Actuator est routée pour démontrer Round Robin.
- `eureka-server` : registre et dashboard, port 8761. Ce n'est pas une API métier et il n'est
  pas routé à travers la Gateway.
- Aucun MS3/MS4/MS5/MS6 ou API de vente n'est présent dans la copie MS2. La Gateway ne crée
  donc pas de contrat métier pour ces modules. Seule la documentation OpenAPI MS2 est agrégée.
- La politique **Random** est configurée pour les appels Gateway vers MS2. Les instances MS2
  sur 8083 et 8084 peuvent être lancées en plus de celle sur 8082 pour démontrer la distribution.
- La politique **Round Robin** est configurée pour `vehicle-sales-service`. Elle est testable
  sur le vrai endpoint de santé tant que deux instances sales sont enregistrées. Cela valide
  la découverte et le load balancing, pas une API de vente qui n'existe pas encore.

## Démarrage Windows PowerShell

Démarrer MySQL et RabbitMQ comme décrit dans le README MS2. Depuis la racine du projet, lancer
les trois applications dans des terminaux séparés, dans cet ordre :

```powershell
# Terminal 1 : Eureka
Set-Location .\Backend\eureka-server
.\mvnw.cmd spring-boot:run
```

```powershell
# Terminal 2 : MS2
Set-Location .\Backend\vehicle-rental-service
.\mvnw.cmd spring-boot:run
```

```powershell
# Terminal 3 : Gateway
Set-Location .\Backend\gateway-service
..\eureka-server\mvnw.cmd spring-boot:run
```

La Gateway s'enregistre sous `api-gateway` et l'API cliente doit utiliser uniquement
`http://localhost:8080`. L'interface d'administration Eureka reste à
`http://localhost:8761`.

## Actuator

- Santé globale : http://localhost:8080/actuator/health
- Liveness : http://localhost:8080/actuator/health/liveness
- Readiness : http://localhost:8080/actuator/health/readiness
- Informations Gateway : http://localhost:8080/actuator/info

Liveness et readiness doivent afficher `{"status":"UP"}`. `/actuator/info` expose les
métadonnées définies sous `info.app` dans `application.yml`.

## Swagger centralisé

Ouvrir http://localhost:8080/swagger-ui.html et sélectionner **MS2 - Location de véhicules**.
Le document MS2 est routé via Eureka à
`http://localhost:8080/v3/api-docs/vehicle-rental-service`. Les docs d'autres microservices ne
peuvent pas être affichés avant que ces services et leurs endpoints OpenAPI existent; le module
sales n'a pour le moment aucun contrôleur ni document OpenAPI.

## Postman

Importer `postman/AutoWorld-Gateway.postman_collection.json` et
`postman/AutoWorld-Gateway.postman_environment.json`, puis sélectionner l'environnement
**AutoWorld Local Gateway**. Toutes les requêtes de la collection utilisent `gatewayUrl`
(`http://localhost:8080`); aucune n'appelle le port 8082 directement.

`GET` recherche/liste devrait répondre 200 (la liste peut être vide). `POST` véhicule ne répond
201 que si MS5 répond à la vérification d'agence attendue par le code MS2; sans MS5, le 503 est
normal. Utiliser uniquement un `vehicleId` réellement retourné par une création 201 pour les
requêtes de tarif et de réservation.

## Démontrer Random avec plusieurs instances MS2

Après avoir démarré Eureka, MS2 sur 8082, puis Gateway, démarrer les deux instances MS2
supplémentaires depuis deux terminaux distincts (même base MySQL) :

```powershell
# Terminal 4 — instance MS2 8083
Set-Location .\Backend\vehicle-rental-service
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.port=8083"
```

```powershell
# Terminal 5 — instance MS2 8084
Set-Location .\Backend\vehicle-rental-service
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.port=8084"
```

Vérifier que les deux instances supplémentaires répondent :

```powershell
Invoke-RestMethod http://localhost:8083/actuator/health
Invoke-RestMethod http://localhost:8084/actuator/health
```

Dans Eureka, l'API `http://localhost:8761/eureka/apps/VEHICLE-RENTAL-SERVICE` doit lister les
instances sur 8082, 8083 et 8084 avec le statut `UP`. Dans Postman, envoyer au moins 100 fois
**Lister les véhicules** via `http://localhost:8080/api/rentals/vehicles`; l'en-tête
`X-AutoWorld-Upstream` affiche l'adresse choisie. Pour compter les instances sélectionnées avec
PowerShell :

```powershell
$seen = @{}
1..100 | ForEach-Object {
  $response = Invoke-WebRequest -UseBasicParsing `
    -Uri http://localhost:8080/api/rentals/vehicles
  $instance = $response.Headers["X-AutoWorld-Upstream"]
  if (-not $seen.ContainsKey($instance)) { $seen[$instance] = 0 }
  $seen[$instance]++
}
$seen
```

Random ne garantit pas une alternance stricte à chaque appel; la démonstration consiste à
observer que plusieurs instances reçoivent des requêtes, pas à obtenir un ordre fixe.

## Démontrer Round Robin sur Vehicle Sales

Le module sales se trouve dans le dépôt voisin `..\awd-microservices-project\Backend\vehicle-sales-service`.
Démarrer deux instances sur 8081 et 8086, puis vérifier leur inscription sous
`VEHICLE-SALES-SERVICE` dans Eureka. Ce module n'a pas d'API métier : la seule route Gateway est
un proxy vers son endpoint Actuator réel.

```powershell
# Deux terminaux, depuis la racine de cette copie
Set-Location ..\awd-microservices-project\Backend\vehicle-sales-service
.\mvnw.cmd spring-boot:run
```

```powershell
# Second terminal, même dossier
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.port=8086"
```

Envoyer plusieurs `GET http://localhost:8080/services/vehicle-sales/actuator/health`. La réponse
doit être `{"status":"UP"}` et l'en-tête `X-AutoWorld-Upstream` doit montrer alternativement les
instances sur 8081 et 8086. Ne pas présenter cette route comme une fonctionnalité métier de vente.

## Paramètres Circuit Breaker

La route MS2 a un timeout de **3 secondes**. Le Circuit Breaker utilise une fenêtre glissante de
**4 appels**, attend au moins **2 appels** avant évaluation, puis s'ouvre si au moins **50 %**
échouent. Il reste ouvert **15 secondes**; ensuite il passe en demi-ouvert à la prochaine
tentative, autorise **2 appels de contrôle**, puis se ferme si ceux-ci réussissent. Les erreurs
HTTP 500/502/503/504 et les erreurs réseau passent vers `/fallback/ms`, qui conserve la réponse
HTTP **503**.

## Démontrer le Circuit Breaker

Avec Gateway et toutes les instances MS2 démarrées, `GET http://localhost:8080/api/rentals/vehicles`
doit être routé vers MS2. Arrêter les instances MS2 8082, 8083 et 8084 avec Ctrl+C, attendre leur
retrait d'Eureka (jusqu'à environ 90 secondes), puis rejouer la même requête. Le filtre route
vers `forward:/fallback/ms`; le client doit recevoir HTTP **503** et un JSON contenant
`service: vehicle-rental-service`, `message` et `path`. Le test Maven couvre aussi ce fallback
sur la route lorsqu'aucune instance MS2 n'est disponible.

Arrêter ensuite Gateway et Eureka avec Ctrl+C dans leurs terminaux. Les ports 8082, 8083, 8080
et 8761 sont distincts; la Gateway ne remplace pas l'accès direct nécessaire à la console Eureka.

## Tests

Depuis `Backend/gateway-service` :

```powershell
..\eureka-server\mvnw.cmd clean test
```

Les tests valident le démarrage, le catalogue OpenAPI local, Actuator, le fallback de la route,
les paramètres Resilience4j, les transitions du Circuit Breaker, et les sélections Random et
Round Robin sur deux instances de test. La distribution des vraies instances se vérifie avec
Eureka/MS2/Vehicle Sales en exécution, comme décrit ci-dessus.
