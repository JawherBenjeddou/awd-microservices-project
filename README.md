# AutoWorld

Marché automobile, location, atelier de réparation, pièces détachées et professionnels vérifiés · Projet AWD, ESPRIT 2026–2027

La version intégrée se trouve sur `master`. Jawher Benjeddou réalise la vente de véhicules (MS1) et la messagerie de MS6. Azmi Ghabi réalise la réparation et l’entretien (MS3) et les avis de MS6. Jihen Bjaoui réalise la location de véhicules (MS2) et les paiements de MS6. Aziz Barhoumi réalise les pièces détachées (MS4) et les notifications de MS6. Nader Ayedi réalise les profils et les professionnels (MS5) et la modération de MS6. Les cinq microservices métier et les cinq modules du service partagé MS6 sont intégrés : même Gateway, même realm Keycloak, même RabbitMQ, même application web.

## Lancement de la démonstration

Avec Docker Desktop en mode conteneurs Linux ou Docker Engine et le plugin Compose, exécuter ces commandes à la racine du dépôt. Elles construisent les images à partir des sources, avec accès à Maven Central et npm depuis Docker. Chaque image est construite une fois et son tag est réutilisé pour les répliques.

```sh
docker compose build config eureka1 profiles parts rental interactions sales repair gateway frontend
docker compose up -d --no-build --wait --wait-timeout 600
docker compose ps
```

Ouvrir **[AutoWorld](http://localhost:4200)** avec le nom d’hôte `localhost` pour respecter l’origine déclarée dans Keycloak. La première construction et le démarrage initial peuvent prendre plusieurs minutes. Les ports des API métier et des bases restent internes. Les ports publiés sont liés à la boucle locale.

| Compte de démonstration | Mot de passe | Utilisation |
|---|---|---|
| `user` | `password` | Acheteur, locataire, client de l’atelier et acheteur de pièces, profil n° 2 |
| `admin` | `admin` | Vendeur des trois annonces initiales, propriétaire du garage Atelier Atlas et administrateur, profil n° 1. Gère aussi le parc et les réservations de l’agence AutoLoc Tunis, expédie les commandes de pièces et modère les annonces |

Ces comptes sont réservés à la démonstration locale. Utiliser deux profils de navigateur distincts pour garder les deux sessions ouvertes. Le compte technique de la console Keycloak est distinct du compte métier. Les mots de passe de démonstration, HTTP, Keycloak en mode développement et le flux de test par mot de passe sont à remplacer avant une exposition publique.

![Marché Angular](Documentation/Screenshots/compose-market.png)

[Accueil](Documentation/Screenshots/compose-welcome.png) · [Fiche véhicule](Documentation/Screenshots/compose-detail.png) · [Pièces détachées](Documentation/Screenshots/compose-parts.png) · [Modération](Documentation/Screenshots/compose-moderation.png) · [Version mobile](Documentation/Screenshots/compose-mobile.png)

## Parcours à présenter

1. Avec `user`, rechercher un modèle, l’ajouter aux favoris et comparer deux ou trois voitures. Ouvrir une fiche, consulter le carnet et écrire au vendeur. Faire une offre entre 70 % et 100 % du prix négociable.
2. Avec `admin`, ouvrir Messages et vérifier la notification RabbitMQ. Accepter une offre depuis la fiche, puis confirmer la vente pour archiver les conversations. Une vente est bloquée si des travaux sont en cours.
3. Dans Atelier, avec `user`, choisir un véhicule encore disponible, une prestation, une date et un créneau. Indiquer le motif et réserver.
4. Avec `admin`, ouvrir le rendez-vous et établir le devis. La liste « Pièce à ajouter au devis » ne propose que les pièces de MS4 compatibles avec le véhicule et en stock ; en choisir une et sa quantité : MS3 demande le prix et le stock à MS4. Revenir sur Atelier avec `user` et accepter le devis.
5. Avec `admin`, actualiser en cliquant sur Atelier, démarrer les travaux, puis enregistrer le kilométrage et l’intervention. Avec `user`, revenir sur Atelier et publier un avis. Un deuxième avis sur le même rendez-vous est rejeté.
6. Dans Profil, avec `user`, modifier son profil, ajouter un véhicule, puis créer un profil professionnel dans Espace pro et déposer un justificatif. Dans Trouver un pro, chercher autour de Tunis : la note d’Atelier Atlas tient compte de l’avis publié à l’étape 5.
7. Avec `admin`, ouvrir Profil puis Vérifications. Ouvrir le justificatif et vérifier le dossier. Suspendre Garage du Port avec un motif : ses prestations disparaissent de l’Atelier. Le réactiver pour les retrouver.
8. Dans Location, avec `user`, choisir une ville et des dates, puis voir les disponibilités. Ouvrir un véhicule : l’agence affichée vient de MS5. Réserver, puis payer dans Mes locations : la réservation passe à « Confirmée » dès que MS2 reçoit l’événement de paiement de MS6. « Voir le dossier » réunit l’agence (MS5), le paiement (MS6) et la prochaine étape ; « Changer de véhicule » propose les véhicules libres aux mêmes dates.
9. Avec `admin`, ouvrir Location puis Réservations. Remettre le véhicule (état des lieux de départ, contrat signé ; possible à partir du premier jour de la réservation), puis enregistrer le retour en décrivant un dommage. Avec `user`, Mes locations indique que la caution est retenue. Dans Mon parc, publier un véhicule pour AutoLoc Tunis, modifier un tarif ou bloquer une période d’entretien.
10. Dans Pièces, avec `user`, choisir « BMW M3 2018 » dans Véhicule du marché : le catalogue ne garde que les pièces compatibles. Ouvrir une pièce, vérifier sa compatibilité avec une annonce (MS4 lit le véhicule dans MS1), l’ajouter au panier et commander. Dans Mes commandes, payer : la commande passe à « Payée » dès que MS4 reçoit l’événement de paiement de MS6, et le stock diminue.
11. Avec `admin`, ouvrir Pièces puis Expéditions, saisir le transporteur et le numéro de suivi. Avec `user`, la cloche de l’en-tête compte une notification de plus : l’ouvrir mène à Pièces, où confirmer la réception. Dans Vendre, publier une offre, seule ou liée à l’une de ses annonces.
12. Avec `user`, ouvrir une annonce du Marché et la signaler (« Signaler cette annonce »). Avec `admin`, ouvrir Modération : lire le signalement, voir l’annonce, puis la retirer ou rejeter le signalement. Un retrait sort l’annonce du Marché (MS1), désactive les pièces qui lui sont liées (MS4) et prévient le vendeur et l’auteur du signalement ; le vendeur ne peut plus la remettre en ligne. L’onglet Statistiques résume les cinq modules de MS6.

## Vérifications

Le script nécessite Node.js 20 ou plus. La première commande vérifie l’authentification, les rôles et les deux ports de chaque service répliqué. La deuxième crée des données persistantes de démonstration, dont une annonce vendue, des messages, un rendez-vous, une intervention et un avis. Elle vérifie aussi les deux réservations concurrentes du même créneau. La troisième publie des véhicules de location, réserve, paie, enregistre le départ et un retour avec dommage, change le véhicule d’une réservation payée, vérifie le remboursement, suspend puis réactive l’agence AutoLoc Tunis et retire les véhicules. La quatrième publie une offre de pièce liée à une nouvelle annonce, la commande, la paie, l’expédie et la reçoit, vérifie le remboursement de la dernière unité commandée deux fois, puis signale l’annonce et la fait retirer par la modération ; elle n’achète que sa propre offre. La cinquième suspend puis réactive Garage du Port. La sixième réserve un rendez-vous d’atelier à moins de 24 heures, attend dans MS6 le rappel que MS3 publie aussitôt, puis annule le rendez-vous et attend la notification d’annulation.

```sh
node scripts/verify.mjs
node scripts/verify.mjs --workflow
node scripts/verify.mjs --rental
node scripts/verify.mjs --parts
node scripts/verify.mjs --suspension
node scripts/verify.mjs --notifications
```

Les tests unitaires se lancent sans la plateforme : `./mvnw test` dans le dossier de la Gateway, de MS1, MS2, MS3, MS4 ou MS5, `npm test` dans celui de MS6 et `npx ng test --watch=false` dans `Frontend`.

| Outil | Accès |
|---|---|
| Client Angular et Nginx | [localhost:4200](http://localhost:4200) |
| Gateway et Swagger de MS1 à MS6 | [localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html) |
| Eureka, deux registres répliqués | [peer 1](http://localhost:8761) · [peer 2](http://localhost:8762) |
| RabbitMQ | [localhost:15672](http://localhost:15672) · `autoworld` / `awd-demo` |
| Keycloak, console du realm master | [localhost:8180](http://localhost:8180) · `admin` / `awd-demo` |

Spring Cloud Gateway utilise Eureka et un algorithme par service. Examiner `X-Instance-Port` dans les réponses aux appels successifs : Random sur `/api/rentals/vehicles` (8082 et 8083), Weighted sur `/api/listings` (3 réponses de 8081 pour 1 de 8091) et Round Robin, la valeur par défaut, sur `/api/garage-services` (8083 et 8093). Un circuit breaker protège la route de MS2 (`/fallback/ms`, état sur `/actuator/circuitbreakers`), et la Gateway réessaie les lectures (GET) pendant qu’une réplique s’arrête. Les guides de validation de MS2 et de MS3 sont dans [VALIDATION-MS2.md](Documentation/VALIDATION-MS2.md) et [VALIDATION-MS3.md](VALIDATION-MS3.md). Pour tester aussi Random sur MS1 et MS3, placer `GATEWAY_PROFILE=random` et `REPAIR_RANDOM=true` dans le fichier local `.env`, puis exécuter `docker compose up -d --no-build gateway`. Supprimer ces deux réglages et relancer la même commande pour revenir au mode par défaut.

## Architecture déployée

- Angular envoie des requêtes relatives à Nginx. Les chemins `/api/`, `/realms/` et `/resources/` passent tous par la Gateway, sauf `/realms/master/`, que Nginx remet directement à Keycloak : la console du port 8180 y connecte son administrateur. Le client utilise Authorization Code avec PKCE. La Gateway vérifie les JWT, remplace les en-têtes d’identité provenant du navigateur (`X-Profile-Id`, `X-User-Id`, `X-User-Roles`) et transmet le jeton. MS1, MS2, MS3, MS4 et MS5 le contrôlent aussi ; MS6, en Node.js, s’appuie sur ces en-têtes.
- MS1 et MS3 utilisent OpenFeign avec propagation de l’identité. MS1 interroge MS3 pour le carnet et les inspections, MS5 pour la vérification professionnelle et MS6 pour la conversation. MS3 consulte les annonces, garages, pièces et notes. MS6 vérifie le rendez-vous dans MS3 avant d’enregistrer un avis. MS2 demande à MS5 si l’agence est une agence de location vérifiée, ouvre et rembourse les paiements dans MS6 ; ses appels passent par un disjoncteur Resilience4j qui conserve le jeton. Le dossier d’une location réunit l’agence lue dans MS5 et le paiement lu dans MS6, et un changement de véhicule fait clore puis rouvrir le paiement. MS6 lit la réservation dans MS2 avant de débiter, sur l’une ou l’autre de ses deux instances. MS4 lit le véhicule d’une annonce dans MS1 et celui d’une réparation dans MS3, et ouvre le paiement d’une commande dans MS6 ; MS6 vérifie la commande dans MS4 avant de débiter, et l’annonce dans MS1 avant d’enregistrer un signalement.
- Le jeton porte `profile_id`, l’identifiant du profil MS5 de l’utilisateur. MS5 rattache ce profil au compte Keycloak au premier appel. Un garage de MS3 est un profil professionnel de MS5, désigné par son identifiant public. Une agence de MS2 est un profil professionnel de type agence de location, et le client d’une réservation est le profil du jeton.
- RabbitMQ transporte les événements de vente sur `autoworld.vente` et les événements d’atelier sur `autoworld.repair`. MS6 traite les offres et clôtures de vente. Les rappels différés utilisent TTL et une file de lettres mortes. Aucun jeton d’accès n’est stocké dans les rappels. MS5 publie la suspension ou la réactivation d’un professionnel sur `autoworld.profiles`, que MS3 applique à ses prestations et rendez-vous. MS6 publie chaque avis sur `autoworld.events`, et MS5 recalcule la note du professionnel. Sur le même exchange, MS6 publie `payment.completed` quand le client paie, ce qui confirme la réservation dans MS2, et MS2 publie `damage.reported` au retour d’un véhicule endommagé, ce qui retient la caution dans MS6. Pour une commande de pièces, MS6 publie `PaymentCompleted`, que MS4 consomme pour retirer le stock, et MS4 publie `PartOrderShipped` à l’expédition. Quand un administrateur retire une annonce, MS6 publie `ListingRemoved` : MS1 retire l’annonce et MS4 les pièces qui lui sont liées. Le module Notifications de MS6 consomme tous ces événements et en garde une trace pour chaque destinataire. MS6 enregistre aussi les événements de MS3 pour le client de l’atelier, qui les lit sur `/api/interactions/notifications`. Une agence suspendue par MS5 sort de la recherche de MS2, qui annule ses réservations non payées.
- Config Server sert la configuration commune depuis [shared](Backend/config-server/src/main/resources/shared/application.properties), versionnée avec le dépôt. Les deux serveurs Eureka se découvrent par leurs noms DNS Compose.
- MS1, MS2 et MS6 ont chacun un MySQL. MS3, MS4 et MS5 ont chacun un PostgreSQL. Celui de MS5 inclut PostGIS pour la recherche des professionnels à proximité. Les répliques partagent uniquement la base de leur propre service. Chaque conteneur monte un volume nommé sur le réseau Compose commun. La deuxième instance attend la première pour éviter les créations concurrentes de schéma et de données initiales.
- MS4 est décrit dans [son guide](Backend/spare-parts-service/README.md), MS2 dans [le sien](Backend/vehicle-rental-service/README.md), MS5 dans [le sien](Backend/profiles-professionals-service/README.md) et le service partagé MS6 dans [le sien](Backend/interaction-service/README.md), avec un guide par module. La pile principale n’utilise pas les anciens stubs. Les anciens documents d’ateliers décrivent parfois d’autres ports et versions. Ce guide et [docker-compose.yml](docker-compose.yml) décrivent la version intégrée.

## Images et reconstruction

Les dix images Linux amd64 portent le tag `awd` dans [Docker Hub sous jawher25](https://hub.docker.com/u/jawher25). Les noms sont `autoworld-config`, `autoworld-eureka`, `autoworld-gateway`, `autoworld-sales`, `autoworld-repair`, `autoworld-interactions`, `autoworld-profiles`, `autoworld-parts`, `autoworld-rental` et `autoworld-frontend`.

Une image publiée correspond au code présent au moment de sa publication. Après une modification du code, reconstruire avec les commandes du lancement, puis republier avec `docker compose push` et la même liste de services. Une fois les images à jour dans Docker Hub, `docker compose pull` remplace la construction locale.

Pour publier dans son propre espace, définir `DOCKERHUB_USER` et `IMAGE_TAG` dans `.env` avant la construction, puis utiliser `docker login` et `docker compose push config eureka1 profiles parts rental interactions sales repair gateway frontend`. Les paramètres facultatifs `DB_PASSWORD`, `MQ_PASSWORD` et `KC_PASSWORD` s’appliquent à l’initialisation des volumes. Choisir une valeur compatible avec les URL pour `MQ_PASSWORD`.

Exécuter `docker compose down` pour arrêter la pile en conservant les données. Les imports Keycloak sont appliqués à la création du realm. Modifier un JSON ne remplace pas un realm déjà initialisé.

## Team

| Member           | Own microservice              | Module in MS6 (shared) |
|------------------|-------------------------------|------------------------|
| Jawher Benjeddou | MS1 — Vente de véhicules      | Messagerie             |
| Jihen BJAOUI     | MS2 — Location                | Paiements              |
| Azmi Ghabi       | MS3 — Réparation              | Avis                   |
| Aziz Barhoumi    | MS4 — Pièces                  | Notifications          |
| Nader Ayedi      | MS5 — Profils et professionnels | Modération           |
