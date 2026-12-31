# Module Notifications

Owner: **Aziz Barhoumi**

MS6 écoute ce que les autres services publient sur RabbitMQ et garde une notification par
destinataire. Aucun service n'appelle ce module : il ne reçoit que des événements, et l'application
web lit le résultat. Code : [index.js](index.js), table `notifications_notification`.

| Méthode | Chemin | Rôle |
| --- | --- | --- |
| GET | `/api/notifications` | Les 100 dernières notifications de l'appelant ; `?nonLues=true` pour les seules non lues. |
| GET | `/api/notifications/unread-count` | `{nonLues}` : le compteur affiché dans l'en-tête de l'application. |
| PUT | `/api/notifications/{id}/read` | Marque une notification comme lue. `404` si elle appartient à quelqu'un d'autre. |
| PUT | `/api/notifications/read-all` | Marque tout comme lu : `{modifiees}`. |

Une notification : `{id, type, titre, message, ecran, lue, creeLe}`. `type` est la clé de routage
de l'événement ; `ecran` nomme l'onglet de l'application concerné (`Marché`, `Messages`, `Atelier`,
`Location`, `Pièces`) : un clic sur la notification l'ouvre.

## Événements consommés

| Exchange | Clé de routage | Publié par | Queue | Destinataire et message |
| --- | --- | --- | --- | --- |
| `autoworld.vente` | `vente.offre.creee` | MS1 | `ms6.notifications.vente` | Vendeur : nouvelle offre. |
| `autoworld.vente` | `vente.offre.acceptee` | MS1 | `ms6.notifications.vente` | Acheteur retenu : offre acceptée ; autres acheteurs : offre non retenue. |
| `autoworld.vente` | `vente.annonce.vendue` | MS1 | `ms6.notifications.vente` | Acheteur et vendeur : vente conclue. |
| `autoworld.repair` | `repair.request.status-changed` | MS3 | `ms6.notifications.workshop` | Client : devis disponible, travaux démarrés, réparation terminée, demande annulée. |
| `autoworld.repair` | `repair.appointment.cancelled`, `repair.appointment.reminder` | MS3 | `ms6.notifications.workshop` | Client : rendez-vous annulé, rappel de rendez-vous. |
| `autoworld.events` | `PartOrderShipped` | MS4 | `ms6.notifications.parts` | Acheteur : commande expédiée, avec le numéro de suivi. |
| `autoworld.events` | `damage.reported` | MS2 | `ms6.notifications.platform` | Client : dommage constaté ; la caution, s'il y en a une, est retenue. |
| `autoworld.events` | `ListingRemoved` | MS6, module Modération | `ms6.notifications.platform` | Vendeur : annonce retirée, avec le motif. |

Le module Modération appelle aussi `notifier()` directement pour prévenir l'auteur d'un signalement
de la décision prise.

Les événements de MS3 arrivent par une queue propre à ce module. Les deux queues que MS3 déclare,
`ms6.notifications.repair` et `ms6.notifications.appointment`, sont lues par les notifications de
l'atelier d'Azmi Ghabi (`repairNotifications.js`, `GET /api/interactions/notifications`). RabbitMQ
remet chaque événement aux deux : une queue partagée par deux consommateurs ne le donnerait qu'à l'un.

## Règles

- **Destinataire** : MS1, MS2 et MS4 nomment leurs utilisateurs par l'identifiant de profil de MS5,
  MS3 par le sujet Keycloak. La Gateway transmet les deux (`X-Profile-Id`, `X-User-Id`) et une
  notification est lue par l'un ou par l'autre.
- **Une seule fois** : la clé unique `evenementId` (`<identifiant de l'événement>:<destinataire>`)
  fait qu'un événement livré deux fois par RabbitMQ ne crée qu'une notification.
- **Queues durables** : une notification émise pendant que MS6 est arrêté est créée à son
  redémarrage. Un message qui échoue est repris une fois, puis écarté avec une ligne dans le journal.
