# Module Avis

Owner: **Azmi Ghabi**

Avis des clients sur un garage, après une réparation terminée (MS3, `repair-maintenance-service`).
Code : [reviews.js](reviews.js), table `Reviews` (un avis par rendez-vous).

| Méthode | Chemin | Rôle |
| --- | --- | --- |
| POST | `/api/reviews` | Publie un avis : `{appointmentId, rating (1 à 5), comment}`. |
| GET | `/api/reviews/garages/{garageId}` | Les 50 derniers avis d'un garage : note, commentaire, date. |
| GET | `/api/reviews/garages/{garageId}/summary` | `{garageId, count, averageRating}`. MS3 l'appelle (OpenFeign) pour afficher la note d'un garage et avertir avant une réservation chez un garage mal noté. |

## Publier un avis

1. MS6 demande à MS3, avec le jeton du client, si ce rendez-vous peut être noté
   (`GET /api/internal/review/{appointmentId}`, adresse `REPAIR_URL`). MS3 vérifie le jeton, le
   propriétaire du rendez-vous et son statut terminé, puis renvoie le client et le garage.
2. L'avis est enregistré. Un second avis sur le même rendez-vous est refusé (`409`).
3. MS6 publie `review.posted` `{reviewId, garageId, note}` sur l'exchange `autoworld.events` : MS5
   le consomme et recalcule la note moyenne du professionnel.

Sans MS3, la publication répond `503` et rien n'est enregistré.
