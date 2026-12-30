# Module Paiements

Owner: **Jihen BJAOUI**

Paiement d'une réservation de location (MS2, `vehicle-rental-service`). Le paiement est simulé :
aucune banque n'est appelée. Code : [payments.js](payments.js), table `paiements_payment`.

| Méthode | Chemin | Appelant | Rôle |
| --- | --- | --- | --- |
| POST | `/api/payments` | MS2 (OpenFeign) | Ouvre le paiement d'une réservation : `{reservationId, clientId, montantLocation, caution, description}` → `{paiementId}`. Tant que le paiement n'est pas réglé, un second appel pour la même réservation rend le même identifiant. |
| GET | `/api/payments/{id}` | MS2 (OpenFeign), client | `{paiementId, statut, ...}` ; statut `PENDING`, `COMPLETED`, `REFUNDED` ou `CANCELLED`. |
| POST | `/api/payments/{id}/refund` | MS2 (OpenFeign) | Réservation annulée : rembourse un paiement payé (caution libérée), clôt un paiement non payé. |
| GET | `/api/payments` | client | Paiements du client connecté (`X-Profile-Id` posé par la Gateway). |
| POST | `/api/payments/{id}/pay` | client | Paie : `{methode: CARTE \| E_DINAR \| VIREMENT}`. |

La Gateway refuse à un navigateur `POST /api/payments` et `POST /api/payments/{id}/refund` : seul MS2 les appelle.

## Payer

1. MS6 vérifie que le paiement appartient au profil de l'appelant.
2. MS6 demande à MS2, avec le jeton du client, que la réservation attend encore son paiement
   (`GET /api/bookings/{id}`, adresse `RENTAL_URL`). Réservation annulée : `409`, rien n'est débité.
3. Le paiement passe à `COMPLETED`, la caution à `BLOQUEE`.
4. MS6 publie `payment.completed` `{reservationId, paiementId}` sur l'exchange `autoworld.events` ;
   MS2 le consomme et confirme la réservation.

Payer une seconde fois un paiement déjà payé ne débite rien et republie l'événement : une
confirmation perdue pendant une panne de RabbitMQ est ainsi récupérée.

## Dommages

MS2 publie `damage.reported` au check-out quand des dommages sont constatés. MS6 le consomme sur la
queue durable `paiements.damage-reported` : la caution du paiement passe à `RETENUE`, avec le motif.
