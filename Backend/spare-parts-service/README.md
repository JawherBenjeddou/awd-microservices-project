# AutoWorld MS4 — Pièces détachées

Auteur : **Aziz Barhoumi**. MS4 est un service Spring Boot / REST sur le port **8084**, enregistré
dans Eureka sous le nom `spare-parts-service`. Il fait partie de la plateforme AutoWorld :
Config Server, deux registres Eureka, Gateway, Keycloak, RabbitMQ, MS1 (annonces), MS3 (atelier) et
MS6 (paiements, notifications, modération) sont dans ce dépôt et démarrent ensemble avec Docker
Compose (voir le [README racine](../../README.md)).

## Architecture

- **Base : PostgreSQL**, base `parts_db`, dans Compose. Le schéma est créé et mis à jour par JPA ;
  `data-postgresql.sql` complète le catalogue de démonstration à chaque démarrage sans toucher aux
  lignes présentes. Lancé seul, MS4 utilise H2 en mémoire ; le profil `mariadb` vise une base
  MariaDB locale.
- Entités : pièces, compatibilités (marque, modèle, années ; `*` = toutes les marques ou tous les
  modèles), offres (`NEUVE`, `OCCASION`, `RECONDITIONNEE`), commandes et lignes, expéditions.
  Statuts d'une commande : `EN_ATTENTE_PAIEMENT`, `PAYEE`, `EXPEDIEE`, `LIVREE`, `ANNULEE`.
- **Eureka et Actuator** : client des deux registres (8761 et 8762), indicateur de santé `parts`.
- **Config Server** : dans Compose, MS4 lit `spare-parts-service.properties` et les réglages
  communs (`CONFIG_ENABLED=true`). Lancé seul, il utilise son `application.properties`.
- **OpenFeign + Resilience4j** vers MS1 (`vehicle-sales-service`, véhicule d'une annonce), MS3
  (`repair-maintenance-service`, véhicule d'une demande de réparation) et MS6
  (`interaction-service`, ouverture et clôture d'un paiement). Le client MS1 a un circuit, un
  repli (fallback) et un Round Robin entre les deux instances ; un décodeur d'erreurs commun
  traduit les réponses des fournisseurs (404, 502, 503).
- **RabbitMQ**, exchange `autoworld.events` : MS4 consomme `PaymentCompleted` et `ListingRemoved`
  (MS6) et publie `PartOrderShipped`. Les événements sortants passent par une table
  d'envoi (`parts_event_outbox`) : ils sont écrits dans la transaction de la commande, puis publiés
  avec confirmation du broker.
- **Keycloak** : serveur de ressources OAuth2, realm `autoworld` (voir « Sécurité »).
- **Gateway** : `/api/parts/**` et `/api/parts-orders/**` ; le document OpenAPI de MS4 est dans le
  portail Swagger de la Gateway (« MS4 - Pieces detachees »).
- **Client web** : onglet « Pièces » de l'application Angular (`Frontend/src/app/parts-tab.ts`) et
  choix d'une pièce dans le devis de l'onglet « Atelier ».

## Démarrage

### Avec la plateforme (recommandé)

Depuis la racine du dépôt :

```powershell
docker compose build config eureka1 profiles parts rental interactions sales repair gateway frontend
docker compose up -d --no-build --wait --wait-timeout 600
```

Ouvrir http://localhost:4200, se connecter (`user` / `password`, ou `admin` / `admin` pour
expédier les commandes) et choisir l'onglet **Pièces**. Le catalogue de démonstration contient dix
pièces : quatre pour des citadines (Renault Clio, Peugeot 208, Volkswagen Polo), quatre pour les
véhicules des annonces de démonstration (BMW M3, Audi RS 6 Avant, Porsche Panamera Turbo) et deux
consommables universels.

### MS4 seul

```powershell
Set-Location .\Backend\spare-parts-service
.\mvnw.cmd spring-boot:run
```

Base H2 en mémoire, RabbitMQ désactivé (`autoworld.messaging.enabled=false`). Sans MS1 ou MS3, les
contrôles de compatibilité renvoient **503**. Sans MS6, une commande est refusée par un **503** et
rien n'est écrit : elle ne reste jamais sans paiement.

## Fonctionnalités

| Méthode | Chemin | Rôle |
| --- | --- | --- |
| GET | `/api/parts/search?q=&reference=&marque=&modele=&annee=` | Recherche par texte, référence ou véhicule ; sans critère, tout le catalogue |
| GET | `/api/parts/{id}` | Détail d'une pièce, ses compatibilités et ses offres actives |
| GET | `/api/parts/{id}/availability` | Stock total et prix minimum |
| GET | `/api/parts/{id}/compatibility?listingId=` ou `?repairRequestId=` | Compatibilité avec le véhicule d'une annonce (MS1) ou d'une réparation (MS3) |
| GET | `/api/parts/{id}/repair-compatibility`, `/api/parts/{id}/diagnostic` | Compatibilité et quantité pour une réparation ; annonce et réparation comparées |
| POST | `/api/parts/repair-quote` | Devis de pièces réparti entre les offres les moins chères |
| POST | `/api/parts/offers` | Publier une offre, seule ou liée à l'une de ses annonces |
| GET | `/api/parts/compatible?marque=&modele=&annee=` | Contrat MS3 : pièces compatibles avec un véhicule |
| POST | `/api/parts/availability` | Contrat MS3 : prix, stock et total des pièces d'un devis |
| POST | `/api/parts-orders` | Commander ; MS6 ouvre le paiement |
| POST | `/api/parts-orders/repair/{repairRequestId}` | Commander les pièces d'une réparation, après contrôle de compatibilité |
| GET | `/api/parts-orders/{id}`, `/api/parts-orders/history?acheteurId=` | Une commande, l'historique d'un acheteur |
| PUT | `/api/parts-orders/{id}/cancel` | Annuler une commande non payée ; son paiement est fermé |
| PUT | `/api/parts-orders/{id}/deliver` | Confirmer la réception d'une commande expédiée |
| GET | `/api/parts-orders?statut=` | Toutes les commandes (administrateur) |
| PUT | `/api/parts-orders/{id}/ship` | Enregistrer l'expédition d'une commande payée (administrateur) |

### Parcours d'une commande

1. `POST /api/parts-orders` : MS4 vérifie les offres et le stock, enregistre la commande
   `EN_ATTENTE_PAIEMENT` et demande à MS6 d'ouvrir le paiement (OpenFeign). Si MS6 ne répond pas,
   la transaction est annulée.
2. Le client paie avec `POST /api/payments/{paiementId}/pay` (MS6). MS6 vérifie auprès de MS4 que
   la commande attend toujours son paiement, puis publie `PaymentCompleted`.
3. MS4 consomme l'événement, verrouille les offres, les relit sous le verrou, retire le stock et
   passe la commande à `PAYEE`. Un événement reçu deux fois ne retire rien de plus. Si le stock a
   été vendu entre-temps, la commande est annulée et le paiement remboursé ; de même si la commande
   a été annulée pendant le paiement.
4. L'administrateur expédie (`PUT .../ship`) : MS4 publie `PartOrderShipped`, MS6 notifie l'acheteur.
5. L'acheteur confirme la réception (`PUT .../deliver`).

Quand la modération de MS6 retire une annonce (`ListingRemoved`), les offres liées à cette annonce
quittent le catalogue et aucune nouvelle offre ne peut lui être liée.

Un événement dont le traitement échoue (base ou MS6 injoignable quelques secondes) est réessayé
quatre fois sur environ sept secondes, puis rangé dans sa file de lettres mortes
(`ms4.payment-completed.dead`, `ms4.listing-removed.dead`).

### Limites connues

MS4 appelle MS6 à l'intérieur de sa transaction, sans transaction distribuée. Si MS6 ouvre le
paiement mais que sa réponse se perd (délai dépassé), la commande n'est pas enregistrée et un
paiement `PENDING` reste dans MS6 : il ne peut pas être payé, MS6 vérifiant la commande auprès de
MS4. Les files de lettres mortes ne sont pas rejouées automatiquement.

## Sécurité

Chaque requête porte un jeton du realm `autoworld`, émis pour le client `autoworld-client`.
`/api/parts/**` et `/api/parts-orders/**` demandent le rôle `USER`, `PRO` ou `ADMIN`. Une offre est
publiée pour son propre profil ; une commande n'est lue, annulée ou reçue que par son acheteur
(revendication `profile_id` du jeton) ou par un administrateur. La liste de toutes les commandes et
l'expédition demandent le rôle `ADMIN`.

Un message RabbitMQ n'est accepté que s'il est publié par le compte attendu (`user-id` AMQP) et
s'il nomme son auteur (`x-actor-sub`). Dans Compose, la plateforme n'a qu'un compte sur le broker :
le Config Server fixe `autoworld.messaging.publishers.*` à `autoworld`.

## Tests

```powershell
.\mvnw.cmd test
```

25 tests sur H2 : catalogue et commandes (`PartsServiceTest`), intégration à la plateforme avec un
MS6 simulé — contrat MS3, pièce universelle, commande payée puis expédiée, annulation, dernière
unité et remboursement, stock relu sous le verrou, propriété des commandes, rôle `PRO`, MS6
arrêté (`PlatformIntegrationTest`) —,
indicateur de santé et chargement du contexte.

Sur la plateforme démarrée, depuis la racine du dépôt :

```powershell
node scripts/verify.mjs --parts
```

Le scénario publie une offre liée à une nouvelle annonce, la commande, paie, expédie et reçoit,
vérifie la notification, puis signale l'annonce et la fait retirer : MS1, MS4 et MS6 appliquent la
décision. Il n'achète que sa propre offre : le stock de démonstration reste intact.

La [collection Postman](AutoWorld-MS4-Feign.postman_collection.json) rejoue les contrôles de
compatibilité à travers la Gateway (`http://localhost:8080`) : renseigner la variable `token` avec
un jeton Keycloak et `repairId` avec une demande de réparation existante.
