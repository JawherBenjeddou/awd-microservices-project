# AutoWorld · MS1 Vente de véhicules

Branche individuelle de Jawher Benjeddou · Projet AWD, ESPRIT 2026–2027

Cette branche contient le microservice de vente de véhicules (MS1), le service partagé MS6 qui porte le module Messagerie, et l’infrastructure nécessaire pour les exécuter. La plateforme intégrée, avec les six microservices et le client Angular, se trouve sur `master`.

| Dossier | Rôle |
|---|---|
| [Backend/vehicle-sales-service](Backend/vehicle-sales-service/README.md) | MS1 : annonces, photos, favoris, comparaison, offres d’achat, vente. Spring Boot, MySQL, OpenFeign, RabbitMQ |
| [Backend/interaction-service](Backend/interaction-service/README.md) | MS6, service partagé en Node.js. Le module [Messagerie](Backend/interaction-service/src/modules/messagerie/README.md) tient les conversations acheteur–vendeur |
| [Backend/api-gateway](Backend/api-gateway/README.md) | Spring Cloud Gateway : routes `lb://`, contrôle des JWT, portail Swagger |
| [Backend/eureka-server](Backend/eureka-server) | Deux registres Eureka répliqués |
| [Backend/config-server](Backend/config-server) | Configuration commune servie aux microservices |
| [keycloak](keycloak/realm-export.json) | Realm `autoworld` importé au premier démarrage |
| [Documentation](Documentation) | Diagrammes, captures et [preuves de communication de MS1](Documentation/Preuves/MS1-communication/README.md) |

## Lancement

Avec Docker Desktop en mode conteneurs Linux, exécuter ces commandes à la racine du dépôt. Les ports sont ceux de la plateforme complète : arrêter celle-ci avant de lancer cette branche.

```sh
docker compose build config eureka1 interactions sales gateway
docker compose up -d --no-build --wait --wait-timeout 600
docker compose ps
```

Onze conteneurs démarrent : deux MySQL, RabbitMQ, Keycloak, Config Server, deux Eureka, MS6, deux instances de MS1 et la Gateway. Au premier démarrage, MS1 crée trois annonces de démonstration.

| Outil | Accès |
|---|---|
| Gateway et documentation Swagger de MS1 | [localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html) |
| Eureka, deux registres répliqués | [peer 1](http://localhost:8761) · [peer 2](http://localhost:8762) |
| RabbitMQ | [localhost:15672](http://localhost:15672) · `autoworld` / `awd-demo` |
| Keycloak, console du realm master | [localhost:8180](http://localhost:8180) · `admin` / `awd-demo` |

| Compte de démonstration | Mot de passe | Utilisation |
|---|---|---|
| `user` | `password` | Acheteur, profil n° 2 |
| `admin` | `admin` | Vendeur des trois annonces initiales, administrateur et professionnel, profil n° 1 |

Ces comptes et mots de passe sont réservés à la démonstration locale.

## Documentation de MS1 par la Gateway

Le portail Swagger de la Gateway affiche la documentation de MS1 : 23 opérations réparties en quatre groupes, avec leurs codes de réponse. Chaque route exige un jeton Keycloak.

![Portail Swagger de la Gateway](Documentation/Screenshots/12-gateway-swagger-ms1-authorize.png)

1. Demander un jeton à Keycloak, à travers la Gateway :

   ```sh
   curl -s -X POST http://localhost:8080/realms/autoworld/protocol/openid-connect/token \
     -d grant_type=password -d client_id=autoworld-client -d username=user -d password=password
   ```

2. Dans le portail, cliquer sur **Authorize** et coller la valeur de `access_token`.
3. Ouvrir une opération, puis **Try it out** et **Execute**. L’appel passe par la Gateway, qui le répartit entre les deux instances de MS1 : l’en-tête de réponse `X-Instance-Port` alterne entre 8081 et 8091.

Un jeton expire au bout d’une heure. Sans jeton, toute route répond 401.

## Parcours à présenter

1. Avec le jeton de `user`, appeler `GET /api/listings` : les trois annonces. Répéter `GET /api/listings/hello` pour voir la répartition de charge.
2. `POST /api/listings/compare` avec `[1, 2]`, puis `PUT /api/listings/1/favorite?enabled=true`.
3. `POST /api/listings/1/contact` avec `{"acheteurId": 2, "message": "Bonjour"}` : MS1 appelle MS6 avec OpenFeign, qui ouvre la conversation et renvoie son identifiant.
4. `POST /api/listings/1/offers` avec `{"acheteurId": 2, "montant": 115200, "message": "Offre"}` : MS1 enregistre l’offre et publie `vente.offre.creee` dans RabbitMQ. MS6 consomme l’événement et ajoute un message système dans la conversation.
5. Lire la conversation par la Gateway :

   ```sh
   curl -s http://localhost:8080/api/interactions/messagerie/conversations/1/messages \
     -H "Authorization: Bearer $TOKEN"
   ```

6. Avec le jeton de `admin`, refuser l’offre par `PUT /api/listings/1/offers/1/refuser`, puis créer, modifier et supprimer une annonce. La suppression est réservée au rôle `ADMIN` : `user` reçoit 403.

## Ce qui dépend des autres microservices

MS1 appelle aussi MS3 et MS5, qui ne sont pas sur cette branche. Il répond alors sans rien modifier :

| Fonction de MS1 | Service appelé | Sur cette branche |
|---|---|---|
| Carnet d’entretien, `GET /api/listings/{id}/historique-entretien` | MS3 | 503, « Le service MS3 Reparation est indisponible » |
| Accepter une offre | MS3, pour vérifier qu’aucune réparation n’est en cours | 503, l’offre et l’annonce restent inchangées |
| Inspection avant achat | MS3, qui fournit les prestations et les créneaux | Indisponible |
| Publier une annonce avec un compte professionnel (`admin`) | MS5, pour vérifier le profil | 201, l’annonce est gardée en brouillon |

Ces parcours se présentent en entier sur `master`.

## Arrêt

```sh
docker compose down
```

Les données sont conservées dans les volumes. Ajouter `-v` pour repartir d’une base vide.

## Lien avec master

Les cinq dossiers de `Backend` gardés ici sont identiques à ceux de `master`. Ce guide, [docker-compose.yml](docker-compose.yml), l’emplacement du realm Keycloak et la capture du portail Swagger sont propres à cette branche. Les évolutions de MS1 se font sur `master`, puis sont reportées ici.

Ne pas fusionner cette branche dans `master` : elle y supprimerait les autres microservices et le client Angular.
