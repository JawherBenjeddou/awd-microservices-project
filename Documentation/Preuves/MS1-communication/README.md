# Preuves — MS1 Vente de véhicules : communication avec les autres microservices

Ce dossier montre que les fonctionnalités demandées tournent réellement. Chaque fichier contient :

- le **besoin métier** et le fonctionnement de la fonctionnalité ;
- les **requêtes réellement envoyées** (commandes `curl`) et les **réponses obtenues** ;
- des **vérifications automatiques** (`OK` / `ÉCHEC`) sur les réponses et sur les données des autres services ;
- des **extraits de la console** de MS1 et de MS6 (appels OpenFeign résolus par Eureka, compensation, événements RabbitMQ publiés et consommés).

Les fichiers ont été produits par un script qui joue le scénario sur les services lancés, en partant de bases vides.
Rien n'a été modifié à la main.

## Résultat

| | Vérifications |
|---|---|
| Fonctionnalités synchrones (MS1 et MS6) | **52 / 52 OK** |
| Fonctionnalités asynchrones (RabbitMQ) | **25 / 25 OK** |
| Jeu de données initial | 7 / 7 OK |

## Exigences → fonctionnalités → preuves

### Microservice MS1 (Spring Boot, `vehicle-sales-service`)

| Exigence | Fonctionnalité | Services appelés | Preuve | Vérifications |
|---|---|---|---|---|
| 2 fonctionnalités synchrones avec **un** autre microservice | **SYNC 1** — Historique d'entretien et score de fiabilité du véhicule `GET /api/listings/{id}/historique-entretien` | MS3 | [01-sync1-historique-entretien.md](01-sync1-historique-entretien.md) | 7/7 OK |
| | **SYNC 2** — Contacter le vendeur (une seule conversation par acheteur et par annonce) `POST /api/listings/{id}/contact` | MS6 | [02-sync2-contacter-vendeur.md](02-sync2-contacter-vendeur.md) | 7/7 OK |
| 2 fonctionnalités synchrones avec **au moins deux** microservices | **SYNC 3** — Inspection avant achat chez un garage partenaire `POST /api/listings/{id}/inspection` | MS3 + MS6 | [03-sync3-inspection-avant-achat.md](03-sync3-inspection-avant-achat.md), compensation : [09-sync3-compensation.md](09-sync3-compensation.md) | 8/8 OK, 7/7 OK |
| | **SYNC 4** — Accepter une offre (refusée si la voiture est au garage) `PUT /api/listings/{id}/offres/{offreId}/accepter` | MS3 + MS6 | [04-sync4-accepter-offre.md](04-sync4-accepter-offre.md) | 11/11 OK |
| 3 fonctionnalités asynchrones | **ASYNC 1** — Nouvelle offre → le vendeur est notifié (`vente.offre.creee`) | RabbitMQ → MS6 | [05-async1-offre-creee.md](05-async1-offre-creee.md) | 10/10 OK |
| | **ASYNC 2** — Offre acceptée → les acheteurs non retenus sont prévenus (`vente.offre.acceptee`) | RabbitMQ → MS6 | [06-async2-offre-acceptee.md](06-async2-offre-acceptee.md) | 3/3 OK |
| | **ASYNC 3** — Vente confirmée → conversations de l'annonce fermées (`vente.annonce.vendue`) | RabbitMQ → MS6 | [07-async3-annonce-vendue.md](07-async3-annonce-vendue.md) | 9/9 OK |
| | Consommateur arrêté : le message reste *Ready* dans la queue puis est consommé au redémarrage (étape 4 de l'atelier) | RabbitMQ → MS6 | [10-async-file-attente-rabbitmq.md](10-async-file-attente-rabbitmq.md) | 3/3 OK |

### Partie groupe — microservice partagé MS6 (Node.js + Express, module Messagerie)

| Exigence | Fonctionnalité | Services appelés | Preuve | Vérifications |
|---|---|---|---|---|
| 2 fonctions synchrones vers les microservices Spring | **Envoyer un message** : MS6 vérifie dans MS1 que l'annonce est encore en vente ; sinon la conversation est fermée et le message refusé | MS1 | [08-ms6-fonctions-synchrones.md](08-ms6-fonctions-synchrones.md) | 12/12 OK (les deux fonctions) |
| | **Boîte de réception** enrichie avec le statut et le prix réels de chaque annonce, lus dans MS1 | MS1 | [08-ms6-fonctions-synchrones.md](08-ms6-fonctions-synchrones.md) | |
| 2 fonctions asynchrones | Consommateurs RabbitMQ des queues `messagerie.offre-creee`, `messagerie.offre-acceptee`, `messagerie.annonce-vendue` (idempotents, clé `evenementId`) | RabbitMQ (événements publiés par MS1) | [05](05-async1-offre-creee.md), [06](06-async2-offre-acceptee.md), [07](07-async3-annonce-vendue.md) | voir ci-dessus |

Autres fichiers :
- [00-environnement.md](00-environnement.md) : services enregistrés dans Eureka, exchange et queues RabbitMQ ;
- [00-jeu-de-donnees.md](00-jeu-de-donnees.md) : données créées avant les tests (historique de garage dans MS3, annonces dans MS1).

## Captures d'écran

| Capture | Ce qu'elle montre |
|---|---|
| [eureka.png](captures/eureka.png) | MS1, MS3 et MS6 enregistrés dans Eureka |
| [sync1-historique-entretien.png](captures/sync1-historique-entretien.png) | SYNC 1 (Swagger) : historique lu dans MS3, score 80 → EXCELLENT |
| [sync2-contacter-vendeur.png](captures/sync2-contacter-vendeur.png) | SYNC 2 (Swagger) : conversation ouverte dans MS6 |
| [sync3-inspection-avant-achat.png](captures/sync3-inspection-avant-achat.png) | SYNC 3 (Swagger) : demande créée dans MS3 et vendeur prévenu dans MS6 |
| [sync4-accepter-offre.png](captures/sync4-accepter-offre.png) | SYNC 4 (Swagger) : vérification MS3, offre acceptée, annonce RESERVEE, acheteur prévenu dans MS6 |
| [ms6-boite-de-reception.png](captures/ms6-boite-de-reception.png) | MS6 `GET /api/interactions/messagerie/conversations?userId=30` : annonce lue dans MS1 (RETIREE → `annonceDisponible: NON`), conversation fermée (ARCHIVEE) |
| [async-rabbitmq-queues.png](captures/async-rabbitmq-queues.png) | Les 3 queues durables de MS6 dans RabbitMQ, chacune avec son consommateur |
| [async-ms6-conversation-evenements.png](captures/async-ms6-conversation-evenements.png) | MS6 `GET /api/interactions/messagerie/conversations/1/messages?userId=12` : messages écrits par les 3 événements (2 × nouvelle offre, offre non retenue, véhicule vendu → conversation ARCHIVEE) |

## Vue d'ensemble

```mermaid
flowchart LR
    Client((Client)) --> MS1[MS1 Vente<br/>Spring Boot]
    MS1 -- "OpenFeign (Eureka)<br/>SYNC 1, 3, 4" --> MS3[MS3 Réparation<br/>Spring Boot]
    MS1 -- "OpenFeign (Eureka)<br/>SYNC 2, 3, 4" --> MS6[MS6 Messagerie<br/>Node.js]
    MS6 -- "HTTP (Eureka)<br/>2 fonctions synchrones" --> MS1
    MS1 -- "publie après commit" --> X{{exchange topic<br/>autoworld.vente}}
    X -- vente.offre.creee --> Q1[(messagerie.offre-creee)]
    X -- vente.offre.acceptee --> Q2[(messagerie.offre-acceptee)]
    X -- vente.annonce.vendue --> Q3[(messagerie.annonce-vendue)]
    Q1 & Q2 & Q3 --> MS6
    Eureka[(Eureka 8761)] -.- MS1 & MS3 & MS6
```

## Points de conception

- **Découverte par Eureka** : MS1 appelle `http://repair-maintenance-service/...` et `http://interaction-service/...` (noms Eureka, aucune adresse en dur). MS6 trouve MS1 sous `VEHICLE-SALES-SERVICE`.
- **Erreurs distantes traduites** : service distant arrêté → `503` avec le nom du service ; refus métier du service distant → `409` avec son message.
- **Compensation (SYNC 3)** : si MS6 échoue après la création de la demande dans MS3, la demande est supprimée ([09](09-sync3-compensation.md)).
- **Transaction (SYNC 4)** : le message à l'acheteur est envoyé avant la fin de la transaction ; si MS6 échoue, l'acceptation est annulée.
- **Événements publiés après le commit** (`@TransactionalEventListener(AFTER_COMMIT)`) : un événement n'est jamais publié pour une opération annulée. Si RabbitMQ est arrêté, l'opération reste valide et l'échec de publication est journalisé.
- **Queues durables** : un événement publié pendant que MS6 est arrêté attend dans la queue et est traité au redémarrage ([10](10-async-file-attente-rabbitmq.md)).
- **Consommateurs idempotents** côté MS6 : un événement reçu deux fois n'ajoute pas deux messages.

## Environnement de l'exécution

Exécution locale du 10/12/2026 : Eureka (8761), MS1 (8081), MS3 (8083), MS6 (8086), RabbitMQ 4.4.1 (5672, interface 15672), MySQL.
Pour ce test, MS3 utilisait MySQL au lieu de PostgreSQL (seule l'URL de connexion change, le code de MS3 n'est pas modifié).

## Rejouer les tests

- Collection Postman de MS1, dossier *Communication inter-services (MS3, MS6, RabbitMQ)* :
  [postman_collection.json](../../../Backend/vehicle-sales-service/postman_collection.json)
- Documentation de MS1, section *Communication with other microservices* :
  [README MS1](../../../Backend/vehicle-sales-service/README.md)
- Documentation du module Messagerie de MS6 :
  [README Messagerie](../../../Backend/interaction-service/src/modules/messagerie/README.md)
