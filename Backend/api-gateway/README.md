# API Gateway — Atelier 6

Point d'entrée unique de la plateforme AutoWorld. La Gateway (Spring Cloud Gateway, WebFlux)
reçoit les requêtes, choisit une instance disponible du microservice cible via Eureka et lui
transfère la requête (load balancing).

## Position dans l'architecture

| Composant | Port | Rôle |
|---|---|---|
| Eureka peer 1 / peer 2 | 8761 / 8762 | registre de découverte |
| API Gateway | **8090** | point d'entrée unique, routage + Swagger agrégé |
| MS3 repair-maintenance-service | 8083 / 8093 | réparation et entretien |
| MS1 vehicle-sales-service | 8081 / 8091 | vente de véhicules |

```
Client -> http://localhost:8090 -> Gateway -> Eureka (lb://) -> instance MS3/MS1
```

## Démarrage

Ordre conseillé :

1. Eureka (peers 8761 et 8762)
2. Bases de données (PostgreSQL pour MS3, MySQL/XAMPP pour MS1)
3. Microservices MS3 (8083 + 8093) et MS1 (8081)
4. Gateway :

```bash
cd Backend/api-gateway
../repair-maintenance-service/mvnw -q package -DskipTests   # ou mvn package
java -jar target/api-gateway-0.0.1-SNAPSHOT.jar
```

5. Vérifications :

```bash
curl http://localhost:8090/actuator/health
curl http://localhost:8090/api/service-categories      # -> MS3
curl http://localhost:8090/api/listings                # -> MS1
```

## Partie 2 — Configuration statique (profil `static`)

La route MS3 pointe directement vers une instance, sans Eureka :

```properties
spring.cloud.gateway.server.webflux.routes[0].id=repair-maintenance-service-static
spring.cloud.gateway.server.webflux.routes[0].uri=http://localhost:8083
spring.cloud.gateway.server.webflux.routes[0].predicates[0]=Path=/api/service-categories/**,/api/garage-services/**,/api/repair-requests/**
```

Lancement :

```bash
java -jar target/api-gateway-0.0.1-SNAPSHOT.jar --spring.profiles.active=static
```

## Partie 3 — Configuration dynamique avec Eureka

Routes principales (`Backend/api-gateway/src/main/resources/application.properties`) :

```properties
spring.cloud.gateway.server.webflux.routes[0].id=repair-maintenance-service
spring.cloud.gateway.server.webflux.routes[0].uri=lb://repair-maintenance-service
spring.cloud.gateway.server.webflux.routes[0].predicates[0]=Path=/api/service-categories/**,/api/garage-services/**,/api/repair-requests/**

spring.cloud.gateway.server.webflux.routes[1].id=vehicle-sales-service
spring.cloud.gateway.server.webflux.routes[1].uri=lb://vehicle-sales-service
spring.cloud.gateway.server.webflux.routes[1].predicates[0]=Path=/api/listings/**
```

> Spring Cloud Gateway 5.x (Cloud 2026.0.0) utilise le préfixe `spring.cloud.gateway.server.webflux.routes`.

### Question 2.b — algorithme de load balancing par défaut : **Round Robin**

Preuve par les logs (`logging.level.reactor.netty.http.client=DEBUG`) — 6 appels successifs sur
`/api/service-categories`, avec 2 instances MS3 (8083 et 8093) :

```
Handler is being applied: {uri=http://172.14.21.43:8093/api/service-categories ...}
Handler is being applied: {uri=http://172.14.21.43:8083/api/service-categories ...}
Handler is being applied: {uri=http://172.14.21.43:8093/api/service-categories ...}
Handler is being applied: {uri=http://172.14.21.43:8083/api/service-categories ...}
Handler is being applied: {uri=http://172.14.21.43:8093/api/service-categories ...}
Handler is being applied: {uri=http://172.14.21.43:8083/api/service-categories ...}
```

Alternance stricte 8093 → 8083 = **RoundRobinLoadBalancer** (stratégie par défaut de Spring Cloud LoadBalancer).

### Question 3 — algorithme **Random** appliqué uniquement à `repair-maintenance-service`

`Backend/api-gateway/src/main/java/com/autoworld/apigateway/config/LoadBalancerConfig.java` :

```java
@Configuration
@LoadBalancerClient(name = "repair-maintenance-service",
        configuration = RepairRandomLoadBalancerConfiguration.class)
public class LoadBalancerConfig { }
```

`RepairRandomLoadBalancerConfiguration` ne crée le `RandomLoadBalancer` que si
`gateway.loadbalancer.random=true` ; sans ce flag, la stratégie par défaut (Round Robin) s'applique.
Le réglage est limité au service `repair-maintenance-service` (`@LoadBalancerClient`), MS1 n'est pas concerné.

Activation :

```bash
java -jar target/api-gateway-0.0.1-SNAPSHOT.jar --gateway.loadbalancer.random=true
```

Preuve par les logs — 10 appels successifs sur `/api/service-categories` :

```
8083, 8083, 8093, 8083, 8083, 8083, 8093, 8083, 8083, 8093
```

Plus d'alternance stricte : la sélection est aléatoire (RandomLoadBalancer), appliquée au seul service MS3.

## Partie 4 — Documentation OpenAPI agrégée et tests

Routes d'agrégation :

```properties
spring.cloud.gateway.server.webflux.routes[2].id=ms3-openapi
spring.cloud.gateway.server.webflux.routes[2].uri=lb://repair-maintenance-service
spring.cloud.gateway.server.webflux.routes[2].predicates[0]=Path=/repair-maintenance/v3/api-docs
spring.cloud.gateway.server.webflux.routes[2].filters[0]=RewritePath=/repair-maintenance/v3/api-docs,/v3/api-docs
```

Portail Swagger unifié : **http://localhost:8090/swagger-ui.html**

Captures :

- `Documentation/Screenshots/gateway-swagger-portal-ms3.png` — définition MS3 sélectionnée
- `Documentation/Screenshots/gateway-swagger-portal-ms1.png` — définition MS1 sélectionnée

Le sélecteur « Select a definition » contient les deux entrées (`MS3 - Reparation et entretien`,
`MS1 - Vente de vehicules`).

Collection Postman : `Documentation/Postman/atelier-6-api-gateway.postman_collection.json`
(7 requêtes passant par la Gateway, au moins une par microservice).

## Résultats de test

| Requête via la Gateway | Résultat |
|---|---|
| `GET http://localhost:8090/api/service-categories` | 200 — 4 catégories |
| `GET http://localhost:8090/api/garage-services` | 200 — 2 prestations |
| `GET http://localhost:8090/api/repair-requests` | 200 |
| `GET http://localhost:8090/api/listings` | 200 (MS1) |
| `GET http://localhost:8090/repair-maintenance/v3/api-docs` | 200 — OpenAPI MS3 |
| `GET http://localhost:8090/vehicle-sales/v3/api-docs` | 200 — OpenAPI MS1 |
| `GET http://localhost:8090/swagger-ui/index.html` | 200 — portail unifié |

## Atelier 5 — Sécurité Keycloak (OAuth2 Resource Server)

La gateway est désormais un **Resource Server OAuth2** : toute route métier exige un jeton JWT Keycloak, tandis que Swagger, l'agrégation OpenAPI et Actuator restent publics.

- Dépendance : `spring-boot-starter-security-oauth2-resource-server` dans `pom.xml`.
- Configuration (`application.properties`) :
  ```properties
  spring.security.oauth2.resourceserver.jwt.issuer-uri=http://localhost:8180/realms/autoworld
  ```
- Classe `config/SecurityConfig.java` (réactif, `@EnableWebFluxSecurity`) :
  ```java
  http.csrf(ServerHttpSecurity.CsrfSpec::disable)
      .authorizeExchange(ex -> ex
          .pathMatchers("/actuator/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
              "/webjars/**", "/favicon.ico",
              "/repair-maintenance/v3/api-docs/**", "/vehicle-sales/v3/api-docs/**").permitAll()
          .anyExchange().authenticated())
      .oauth2ResourceServer(oauth -> oauth.jwt(Customizer.withDefaults()));
  ```
- Keycloak (realm `autoworld`) tourne dans Docker sur le port hôte **8180** (8080 est occupé par Jenkins/WSL) ; realm et utilisateurs de test sont décrits dans `Backend/repair-maintenance-service/README.md` (section Atelier 5).
- Tests observés le 2026-12-23 :

| Requête via la Gateway (8090) | Sans jeton | Avec jeton USER (`user`/`password`) | Avec jeton ADMIN (`admin`/`admin`) |
|---|---|---|---|
| `GET /api/service-categories` | 401 | 200 | 200 |
| `DELETE /api/service-categories/{id}` | 401 | 403 | 204 |
| `GET /repair-maintenance/v3/api-docs` | 200 | 200 | 200 |
| `GET /actuator/health` | 200 | 200 | 200 |

L'authentification Bearer est à ajouter dans Postman (onglet Authorization → Bearer Token, ou récupérée depuis le dossier « Atelier 5 » de la collection MS3).