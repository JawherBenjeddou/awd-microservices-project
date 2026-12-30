# profiles-professionals-service · MS5 Profils & professionnels

Responsable : **Nader Ayedi** · Spring Boot 3.5.16 / Spring Cloud 2025.0.0 / Java 17 · PostgreSQL 16 + PostGIS · Keycloak · RabbitMQ

| Élément | Valeur |
|---|---|
| Port | 8085 |
| Nom dans Eureka | `PROFILES-PROFESSIONALS-SERVICE` |
| Base | PostgreSQL `profile_db` avec PostGIS (colonne `geometry(Point,4326)`) |
| Configuration | [application.yml](src/main/resources/application.yml), complétée par le Config Server ([profiles-professionals-service.yml](../config-server/src/main/resources/shared/profiles-professionals-service.yml)) |
| Swagger | Via la Gateway : [localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html), entrée « MS5 » |

L’identité (login, mot de passe, rôles) reste dans **Keycloak**. Le profil métier est ici. Le lien se fait par `keycloakId`, le claim `sub` du jeton.

## Intégration dans la plateforme AutoWorld

Le service de la branche `user-manegment` tournait seul, avec sa propre Gateway, son Eureka, son Config Server et son realm. Il utilise maintenant ceux du dépôt.

- **Sécurité** : serveur de ressources OAuth2. Les rôles `USER`, `PRO` et `ADMIN` viennent du claim `realm_access.roles` du realm `autoworld` partagé.
- **Comptes de démonstration** : le jeton porte `profile_id`, l’identifiant du profil MS5 que MS1 utilise comme vendeur et acheteur. Les profils 1 (`admin`) et 2 (`user`) sont créés au démarrage sur une base vide, puis rattachés au compte Keycloak à son premier appel.
- **Eureka, Config Server, Actuator, Dockerfile** : mêmes conventions que MS1 et MS3.

### Contrats lus par les autres services

| Appelant | Endpoint | Réponse |
|---|---|---|
| MS1 (OpenFeign) | `GET /api/profiles/{id}/pro-verified` | `true` si l’utilisateur possède un profil pro vérifié. Sinon l’annonce d’un vendeur pro repasse en brouillon. |
| MS1 (OpenFeign) | `GET /api/profiles/{id}` | `id, firstName, lastName, city`. `email` et `phone` sont réservés au titulaire et aux administrateurs. |
| MS3 (OpenFeign) et écran Atelier | `GET /api/business-profiles/{publicId}` | `id, name, type, status, verified, city`. `status` vaut `ACTIVE`, `PENDING`, `REJECTED` ou `SUSPENDED`. |
| MS2 (OpenFeign) | `GET /api/pros/{id}/verified` | `proId, verified, statut, type, raisonSociale` |

Chaque profil pro possède un identifiant public (`publicId`, UUID). C’est le `garageId` des prestations de MS3.

### Événements RabbitMQ

| Sens | Exchange · routing key | Effet |
|---|---|---|
| Publie → MS3 | `autoworld.profiles` · `business.status.changed` | Un garage `SUSPENDED` voit ses demandes rejetées, ses rendez-vous annulés et ses prestations désactivées. `ACTIVE` les réactive. |
| Publie → MS2 | `autoworld.events` · `professional.verified` | Décision de l’administrateur sur un pro, après commit. |
| Consomme ← MS6 | `autoworld.events` · `review.posted` | Recalcule la note moyenne du pro (`garageId` ou `profilProId`, `note`). |
| Consomme | `autoworld.events` · `vehicle.sold`, `repair.completed` | Files déclarées. MS1 et MS3 ne publient pas encore ces événements. |

## API

| HTTP | Endpoint | Rôle | Codes |
|---|---|---|---|
| POST | /api/profiles | Créer son profil | 201, 400, 409 |
| GET, PUT | /api/profiles/me | Mon profil | 200, 401, 404 |
| POST, GET | /api/my-vehicles | Mes véhicules | 201, 400, 409 |
| GET, PUT, DELETE | /api/my-vehicles/{id} | Un véhicule | 200, 204, 403, 404 |
| POST | /api/pros | Créer un profil pro | 201, 400, 409 |
| GET | /api/pros/me | Mon profil pro | 200, 404 |
| POST | /api/pros/{id}/documents | Déposer un justificatif (multipart `type` + `file`) | 201, 400, 404 |
| PUT | /api/pros/{id}/hours | Horaires d’ouverture | 200, 400, 403 |
| POST, GET | /api/pros/{id}/promotions | Promotions | 201, 200 |
| GET | /api/pros/search?type=&ville=&lat=&lng=&radiusKm= | Pros vérifiés par activité, ville, proximité | 200, 400 |
| GET | /api/pros/pending, /api/pros/all | Dossiers à vérifier, tous les pros (ADMIN) | 200, 403 |
| PUT | /api/pros/{id}/verification | Vérifier, rejeter, suspendre, réactiver (ADMIN) | 200, 400, 403, 404 |

### Règles métier

- Un profil par compte Keycloak, un profil pro par utilisateur (409 sinon).
- Vérification : `EN_ATTENTE → VERIFIE | REJETE`, `VERIFIE → SUSPENDU`, `SUSPENDU → VERIFIE`. La première vérification exige au moins un justificatif. Rejeter ou suspendre exige un motif. Un pro rejeté qui dépose un nouveau document repasse `EN_ATTENTE`.
- Recherche : seuls les pros `VERIFIE`. Avec `lat` et `lng`, la requête PostGIS `ST_DWithin` filtre par rayon (20 km par défaut, 500 km maximum) et trie par distance.

## Données de démonstration

Créées une fois sur une base vide par `DemoDataSeeder`.

| Profil pro | Activité | Propriétaire | Identifiant public |
|---|---|---|---|
| Atelier Atlas (Tunis) | Garage | profil 1, compte `admin` | `aaaaaaaa-0000-0000-0000-000000000001` |
| Garage du Port (Sousse) | Garage | profil 3 | `aaaaaaaa-0000-0000-0000-000000000002` |
| AutoLoc Tunis | Agence de location | profil 4 | `aaaaaaaa-0000-0000-0000-000000000003` |

## Lancer et tester

Dans la pile complète : `docker compose up -d --build profiles`, à la racine du dépôt.

Seul, depuis ce dossier, avec PostgreSQL/PostGIS, RabbitMQ et Keycloak accessibles sur `localhost` :

```bash
mvnw.cmd spring-boot:run        # Windows
./mvnw spring-boot:run          # macOS / Linux
```

Les tests utilisent H2 et ne demandent ni PostgreSQL, ni RabbitMQ, ni Keycloak : `mvnw.cmd test`.

## Scénario de démonstration

1. `user` → **Profil** → **Espace pro** : créer « Pièces Express », placer l’entreprise sur la carte, déposer un PDF.
2. `admin` → **Profil** → **Vérifications** : ouvrir le justificatif, vérifier. `professional.verified` part dans RabbitMQ.
3. `user` → **Trouver un pro** → « Autour de Tunis » : les pros vérifiés apparaissent avec leur distance.
4. `admin` → **Vérifications** : suspendre « Garage du Port » avec un motif. MS3 désactive ses prestations. Réactiver ensuite.
5. `user` publie un avis dans **Atelier** : la note de « Atelier Atlas » est mise à jour dans **Trouver un pro**.
