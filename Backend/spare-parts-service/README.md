# AutoWorld MS4 · Compatibilité par OpenFeign

Ce module contient le MS4 porté sur la branche `piècesdétachées-ms4-mouhamedazizbarhoumi`. Il utilise Spring Boot 3.5.16, Spring Cloud 2025.0.3 et Java 17. Le nom Eureka collectif reste `spare-parts-service`.

- `GET /api/parts/{id}/compatibility?listingId=1` utilise le contrat MS1 `vehicle-sales-service /api/listings/{id}`.
- `GET /api/parts/{id}/compatibility?repairRequestId={uuid}` utilise le contrat MS3 `repair-maintenance-service /api/repair-requests/{id}`.
- Les deux contrats sont documentés dans les [branches du dépôt collectif](https://github.com/JawherBenjeddou/awd-microservices-project/branches). Les noms Eureka remplacent les adresses des fournisseurs dans Feign.
- Les erreurs 400, 404, 409, 502 et 503 sont documentées dans Swagger. Le client MS1 utilise le Round Robin, le circuit Resilience4j et un fallback. Le décodeur d’erreurs est commun aux deux clients.

## Lancement

```powershell
mvn -f Backend/spare-parts-service/pom.xml package
```

Pour les deux instances MariaDB, activer `mariadb,demo` sur 8084 et 8094 avec les identifiants locaux de `parts_db` dans `MS4_DB_USER` et `MS4_DB_PASSWORD`. Le profil par défaut utilise H2. Pour passer par la Gateway locale de validation, ajouter `--spring.application.name=parts-service` au lancement des deux MS4.

Importer la [collection Postman](AutoWorld-MS4-Feign.postman_collection.json). Renseigner les identifiants des vraies annonces et demandes de réparation de l’environnement de démonstration. Exécuter les dossiers via Gateway 8088 en fonction de l’état des fournisseurs dans Eureka. Les UUID préremplis correspondent aux H2 locales de la validation.

Le paiement MS6 demeure indisponible en attente du contrat REST collectif. La vérification de compatibilité consultative s’appuie sur les offres et le stock du MS4.
