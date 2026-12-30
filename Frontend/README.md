# AutoWorld Angular

Lancer la pile depuis la racine du dépôt avec `docker compose up -d --build`.
Ouvrir http://localhost:4200 : marché et offres (MS1), location (MS2), atelier (MS3), pièces
détachées (MS4), profils et professionnels (MS5), messagerie, paiements, avis, notifications et
modération (MS6).

Chaque microservice a son écran : `app.ts` (marché, atelier, messages et l'en-tête avec les
notifications), `location-tab.ts`, `parts-tab.ts`, `profile-tab.ts` et `moderation-tab.ts`
(réservé à l'administrateur).

Le navigateur utilise uniquement les chemins relatifs `/api/`, `/realms/` et `/resources/`.
Nginx les transmet à la Gateway. En développement, arrêter le conteneur frontend et utiliser
`npm ci` puis `npm start`. Le proxy Angular conserve la même origine.
La session est gardée dans `sessionStorage` : une actualisation de la page la conserve tant que
le jeton est valide.

Tests locaux avec `npm test -- --watch=false` et `npm run build`.

Les photos de démonstration proviennent d’Unsplash
([BMW](https://images.unsplash.com/photo-1555215695-3004980ad54e),
[Audi](https://images.unsplash.com/photo-1606664515524-ed2f786a0bd6),
[Porsche](https://images.unsplash.com/photo-1503376780353-7e6692767b70)).
