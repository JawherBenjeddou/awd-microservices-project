# Module Modération

Owner: **Nader Ayedi**

Un utilisateur signale une annonce de véhicule ; un administrateur rejette le signalement ou retire
l'annonce du marché. Le module donne aussi à l'administrateur les chiffres de tout le service
partagé. Code : [index.js](index.js), table `moderation_report`.

| Méthode | Chemin | Appelant | Rôle |
| --- | --- | --- | --- |
| POST | `/api/reports` | utilisateur | Signale une annonce : `{annonceId, motif, description}`. |
| GET | `/api/reports?statut=` | utilisateur, administrateur | Un utilisateur lit ses signalements, un administrateur les lit tous. Statuts : `EN_ATTENTE`, `ACCEPTE`, `REJETE`. |
| PUT | `/api/reports/{id}/decision` | administrateur | `{decision: RETIRER \| REJETER, commentaire}`. |
| GET | `/api/admin/stats` | administrateur | Conversations, paiements, avis, notifications et signalements de MS6. |

Motifs : `FRAUDE`, `PRIX_ABUSIF`, `CONTENU_INAPPROPRIE`, `DOUBLON`, `VEHICULE_INDISPONIBLE`, `AUTRE`.

## Signaler

MS6 lit l'annonce dans MS1 (adresse prise dans Eureka, jeton de l'utilisateur) : `404` si elle
n'existe pas, `503` si MS1 ne répond pas. Le signalement est refusé (`409`) quand l'annonce est
déjà vendue ou retirée, quand c'est celle de l'appelant, ou quand il a déjà un signalement en
attente sur elle. Le titre et le vendeur de l'annonce sont copiés dans le signalement.

## Décider

- **REJETER** : le signalement passe à `REJETE`, l'annonce reste en ligne, l'auteur est notifié.
- **RETIRER** : MS6 publie `ListingRemoved` `{eventId, version, listingId, vendeurId, titre, motif}`
  sur l'exchange `autoworld.events`, puis clôt en `ACCEPTE` tous les signalements ouverts sur
  l'annonce et notifie leurs auteurs. L'événement est publié **avant** l'enregistrement, et MS6
  attend que RabbitMQ le confirme : sans RabbitMQ la décision est refusée (`503`) au lieu d'être
  notée sans jamais être appliquée.

Une décision se prend dans une transaction qui verrouille les signalements ouverts de l'annonce :
si deux administrateurs décident au même moment, le second reçoit `409` (« déjà traité ») au lieu
d'écraser la décision du premier.

Trois services appliquent `ListingRemoved`, chacun dans sa propre queue durable :

| Service | Queue | Effet |
| --- | --- | --- |
| MS1 | `vente.annonce-retiree` | L'annonce passe à `RETIREE`, ses offres en cours sont refusées. |
| MS4 | `ms4.listing-removed` | Les offres de pièces liées à l'annonce quittent le catalogue. |
| MS6, Notifications | `ms6.notifications.platform` | Le vendeur est prévenu, avec le commentaire de l'administrateur. |

## Qui est administrateur

MS6 ne lit pas le jeton. La Gateway retire les en-têtes `X-Profile-Id`, `X-User-Id` et
`X-User-Roles` envoyés par le client, puis les remplit depuis le jeton Keycloak :
[`identity.js`](../../services/identity.js) décide sur ces en-têtes. Un `X-User-Roles: ADMIN` tapé
dans un navigateur n'a donc aucun effet (vérifié par `scripts/verify.mjs`).
