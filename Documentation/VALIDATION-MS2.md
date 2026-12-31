# Validation de MS2 — Location de véhicules

## 1. Démarrer

Toutes les commandes se lancent à la racine du dépôt, avec Docker Desktop démarré.

### Mode A — tout dans Docker

```powershell
docker compose build config eureka1 profiles parts rental interactions sales repair gateway frontend
docker compose up -d --no-build --wait --wait-timeout 900
```

MS2 tourne en deux instances, `rental` (8082) et `rental2` (8083). Leurs ports restent internes.

### Mode B — MS2 dans IntelliJ, le reste dans Docker

```powershell
docker compose stop rental rental2
docker compose -f docker-compose.yml -f docker-compose.intellij.yml up -d --build --wait --wait-timeout 900
```

Ouvrir `Backend/vehicle-rental-service` dans IntelliJ, puis lancer dans cet ordre :

1. `VehicleRentalServiceApplication` (8082) et attendre « Started » ;
2. `MS2-instance-B-8083`.

Si Windows demande l’autorisation réseau pour Java, accepter : la Gateway est dans Docker et doit joindre ces ports.
Ne pas lancer MS3 hors de Docker en même temps : il utilise aussi le port 8083.

Le mode B demande Docker Compose 2.24.4 ou plus (`docker compose version`).

## 2. Tester

| Outil | Commande ou adresse |
|---|---|
| Tests de MS2, sans Docker | `cd Backend\vehicle-rental-service` puis `.\mvnw.cmd clean test` |
| Vérification de bout en bout | `node scripts/verify.mjs --rental` |
| Postman | importer `Documentation/Postman/ms2-location.postman_collection.json`, exécuter les dossiers 0 à 5 dans l’ordre |
| Écran | http://localhost:4200 → Location (`user` / `password`, `admin` / `admin`) |

Dans le dossier 5, la requête « Repli » n’est verte que si les deux instances de MS2 sont arrêtées.
Le dossier 6 (Actuator) appelle MS2 directement : il demande le mode B.

## 3. Consignes et preuves

| Consigne | Où la montrer | Capture |
|---|---|---|
| 2 instances de MS2, 2 Eureka | http://localhost:8761 et http://localhost:8762 | `VEHICLE-RENTAL-SERVICE` : UP (2) |
| Point d’accès unique | Postman, port 8080 | une requête MS2 par la Gateway |
| Swagger centralisé | http://localhost:8080/swagger-ui.html | la liste, MS2 et MS6 - Interactions compris |
| Actuator | http://localhost:8082/actuator/health (mode B) | `UP`, avec `db` et `rentalBooking` |
| 2 synchrones avec un MS | dossier 1 | publier (MS5), réserver (MS6) |
| 2 synchrones avec deux MS | dossier 2 | dossier complet, changement de véhicule |
| 3 asynchrones | dossier 3 et http://localhost:15672 | files `vehicle-rental.*` et `paiements.damage-reported` |
| Random sur MS2 | dossier 5, `X-Instance-Port` | 8082 et 8083 sans ordre fixe |
| Weighted sur MS1 | dossier 5, `X-Instance-Port` | 3 réponses de 8081 pour 1 de 8091 |
| Circuit breaker | étape 4 | réponse de repli, puis état `OPEN` |
| Keycloak | dossier 0 | 401 sans jeton, 403 pour un client |

## 4. Circuit breaker

1. Arrêter les deux instances : `docker compose stop rental rental2`, ou le bouton Stop d’IntelliJ (mode B).
2. Envoyer 3 fois `GET http://localhost:8080/api/rentals/vehicles` avec le jeton : HTTP 503 et `"degraded": true`.
3. `GET http://localhost:8080/actuator/circuitbreakers` : `vehicleRental` est à `OPEN`.
4. Redémarrer MS2, attendre 30 s, renvoyer la requête deux fois : l’état revient à `CLOSED`.

## 5. Questions probables

- **Pourquoi deux appels synchrones dans le changement de véhicule ?** La réponse est nécessaire tout de suite : MS5 dit si l’agence est vérifiée, MS6 clôt l’ancien paiement et ouvre le nouveau. Si MS6 ne répond pas pour la clôture, la transaction est annulée et rien ne change.
- **Pourquoi le paiement est-il asynchrone ?** Si MS2 est arrêté quand MS6 publie `payment.completed`, le message attend dans la file durable et la réservation est confirmée au redémarrage.
- **Que se passe-t-il avec deux instances et une file ?** Les deux écoutent la même file : chaque message est traité par une seule.
- **Que fait `professional.verified` ?** Une agence suspendue disparaît de la recherche, ses réservations non payées sont annulées, les réservations payées restent et le client peut changer de véhicule.
- **Pourquoi deux clients ne peuvent-ils pas réserver le même véhicule ?** La ligne du véhicule est verrouillée (`select ... for update`), même entre deux instances, car elles partagent la base.
- **Pourquoi Weighted ?** Une machine plus puissante peut recevoir plus de requêtes. Le poids est une métadonnée Eureka de chaque instance.
