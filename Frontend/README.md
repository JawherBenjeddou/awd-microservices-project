# AutoWorld Angular

Lancer la pile depuis la racine du dépôt avec `docker compose up -d --build`.
Ouvrir http://localhost:4200 pour le marché, les offres, la messagerie et les rendez-vous.

Le navigateur utilise uniquement les chemins relatifs `/api/`, `/realms/` et `/resources/`.
Nginx les transmet à la Gateway. En développement, arrêter le conteneur frontend et utiliser
`npm ci` puis `npm start`. Le proxy Angular conserve la même origine.
Le jeton reste en mémoire. Une actualisation nécessite de reprendre la session Keycloak.

Tests locaux avec `npm test -- --watch=false` et `npm run build`.

Les photos de démonstration proviennent d’Unsplash
([BMW](https://images.unsplash.com/photo-1555215695-3004980ad54e),
[Audi](https://images.unsplash.com/photo-1606664515524-ed2f786a0bd6),
[Porsche](https://images.unsplash.com/photo-1503376780353-7e6692767b70)).
