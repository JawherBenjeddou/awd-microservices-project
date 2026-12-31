# Module Paiements

Owner: **Jihen BJAOUI**

Paiement d'une réservation de location (MS2, `vehicle-rental-service`) ou d'une commande de pièces
(MS4, `spare-parts-service`). Le paiement est simulé : aucune banque n'est appelée.
Code : [payments.js](payments.js), table `paiements_payment` ; la colonne `objet` vaut `LOCATION`
ou `PIECES`.

| Méthode | Chemin | Appelant | Rôle |
| --- | --- | --- | --- |
| POST | `/api/payments` | MS2 (OpenFeign) | Ouvre le paiement d'une réservation : `{reservationId, clientId, montantLocation, caution, description}` → `{paiementId}`. Tant que le paiement n'est pas réglé, un second appel pour la même réservation rend le même identifiant. |
| POST | `/api/payments` | MS4 (OpenFeign) | Ouvre le paiement d'une commande de pièces : `{commandeId, clientId, montant, description}` → `{paiementId, statut}`. Même règle : un seul paiement ouvert par commande. |
| GET | `/api/payments/{id}` | MS2 (OpenFeign), client | `{paiementId, statut, ...}` ; statut `PENDING`, `COMPLETED`, `REFUNDED` ou `CANCELLED`. |
| POST | `/api/payments/{id}/refund` | MS2, MS4 (OpenFeign) | Réservation ou commande annulée : rembourse un paiement payé (caution libérée), clôt un paiement non payé. |
| GET | `/api/payments` | client | Paiements du client connecté (`X-Profile-Id` posé par la Gateway). |
| POST | `/api/payments/{id}/pay` | client | Paie : `{methode: CARTE \| E_DINAR \| VIREMENT}`. |

La Gateway refuse à un navigateur `POST /api/payments` et `POST /api/payments/{id}/refund`, quelle que soit la casse du chemin : seuls MS2 et MS4 les appellent. MS6 ne répond lui-même à une route que telle qu'elle est écrite.

Un paiement ne change d'état que s'il a encore celui qui vient d'être lu (`UPDATE ... WHERE statut = ...`) : si le client paie pendant que sa commande est annulée, une seule des deux demandes l'emporte. Soit le paiement est clos et le client reçoit `409` sans être débité, soit il est payé puis remboursé par l'annulation. Un second clic sur « Payer », arrivé pendant que le premier se termine, reçoit le paiement déjà enregistré (`200`) : il n'est ni débité deux fois ni refusé.

## Payer

1. MS6 vérifie que le paiement appartient au profil de l'appelant.
2. MS6 demande à MS2, avec le jeton du client, que la réservation attend encore son paiement
   (`GET /api/bookings/{id}`). MS2 est trouvé dans Eureka et ses deux instances sont utilisées à tour
   de rôle : si la première ne répond pas, un second essai atteint l'autre. Réservation annulée :
   `409`, rien n'est débité.
3. Le paiement passe à `COMPLETED`, la caution à `BLOQUEE`.
4. MS6 publie `payment.completed` `{reservationId, paiementId}` sur l'exchange `autoworld.events` ;
   MS2 le consomme et confirme la réservation.

Payer une seconde fois un paiement déjà payé ne débite rien et republie l'événement : une
confirmation perdue pendant une panne de RabbitMQ est ainsi récupérée.

## Payer une commande de pièces

Même parcours, avec MS4 à la place de MS2 :

1. MS6 demande à MS4, avec le jeton du client, que la commande attend encore son paiement
   (`GET /api/parts-orders/{id}`, adresse prise dans Eureka ou `PARTS_URL`). Commande annulée ou
   déjà payée : `409` ; MS4 injoignable : `503`. Dans les deux cas rien n'est débité.
2. Le paiement passe à `COMPLETED` (pas de caution pour des pièces).
3. MS6 publie `PaymentCompleted` `{eventId, version, orderId, paymentId, amount}` sur
   `autoworld.events`, avec l'en-tête `x-actor-sub` (qui a payé). MS4 le consomme, retire le stock
   et passe la commande à `PAYEE`.

Les deux événements ont des clés de routage différentes (`payment.completed` pour une location,
`PaymentCompleted` pour des pièces) : MS2 ne reçoit jamais le paiement d'une commande, ni MS4 celui
d'une réservation. Si le stock a été vendu avant que MS4 ne traite l'événement, MS4 annule la
commande et rembourse le paiement par `POST /api/payments/{id}/refund`.

Une base créée avant l'arrivée des commandes de pièces est mise à niveau au démarrage
(`preparerTable()` ajoute `objet` et `commandeId`).

## Dommages

MS2 publie `damage.reported` au check-out quand des dommages sont constatés. MS6 le consomme sur la
queue durable `paiements.damage-reported` : la caution du paiement passe à `RETENUE`, avec le motif.
