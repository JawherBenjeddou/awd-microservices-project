# Environnement de test

Exécution du 10/12/2026 à 23:36. Tous les services tournent en local ; les appels synchrones passent par Eureka (aucune adresse en dur), les événements par RabbitMQ.


## Services enregistrés dans Eureka

| Service (Eureka) | Instance | Statut |
|---|---|---|
| INTERACTION-SERVICE | interaction-service:8086 | UP |
| REPAIR-MAINTENANCE-SERVICE | 192.168.0.196:repair-maintenance-service:8083 | UP |
| VEHICLE-SALES-SERVICE | vehicle-sales-service:8081 | UP |

![Eureka](captures/eureka.png)


## RabbitMQ

RabbitMQ 4.4.1 (Erlang 29.2).

| Exchange | Clé de routage | Queue | Messages Ready | Consommateurs |
|---|---|---|---|---|
| autoworld.vente (topic) | `vente.annonce.vendue` | `messagerie.annonce-vendue` | 0 | 1 |
| autoworld.vente (topic) | `vente.offre.acceptee` | `messagerie.offre-acceptee` | 0 | 1 |
| autoworld.vente (topic) | `vente.offre.creee` | `messagerie.offre-creee` | 0 | 1 |

![RabbitMQ](captures/async-rabbitmq-queues.png)

