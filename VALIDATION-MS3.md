# Soutenance individuelle de MS3 · Réparation et entretien

> Sur `master`, lancer la plateforme avec les commandes du [README](README.md) : le projet Compose s’appelle `autoworld`, les images se construisent depuis les sources et 22 conteneurs démarrent, sur le port 8080. La préparation ci-dessous est celle de la branche `Réparation_entretien`, avec son projet `autoworld-ms3` et ses images. Le déroulé, `validation-ms3.ps1` et `node scripts/verify.mjs --notifications` valent pour les deux.

## Préparation

Depuis la racine de Réparation_entretien, dans PowerShell avec Docker Desktop et Node 20 ou plus récent. Le port 18080 évite le conflit avec WSL. Garder cette fenêtre pour la suite.

```powershell
git branch --show-current
$env:GATEWAY_PORT = '18080'
docker compose pull
docker compose up -d --no-build --wait --wait-timeout 600
docker compose ps
node scripts/verify.mjs
.\validation-ms3.ps1 -GatewayPort 18080
```

Le projet autoworld-ms3 doit afficher 21 conteneurs sains. Le script PowerShell crée puis supprime sa propre catégorie. Pour compiler depuis les sources, remplacer la commande pull par la commande suivante.

```powershell
docker compose build config eureka1 profiles parts rental interactions sales repair gateway frontend
```

Après modification de MS3, exécuter `docker compose build repair` puis `docker compose up -d --no-build repair repair2`.

### Swagger et Keycloak

Placer un jeton de démonstration dans le presse-papiers sans l’afficher.

```powershell
$login = @{ client_id='autoworld-client'; grant_type='password'; username='admin'; password='admin' }
(Invoke-RestMethod -Method Post -Uri 'http://localhost:4200/realms/autoworld/protocol/openid-connect/token' -Body $login).access_token | Set-Clipboard
```

Dans Swagger, cliquer sur Authorize, coller uniquement le jeton et essayer GET /api/garage-services. Vider le presse-papiers avec `Set-Clipboard -Value ' '` et se déconnecter de Swagger après la démonstration.

## Déroulé proposé

1. **Exécution et API · 1 point.** Montrer les conteneurs repair, repair2 et repair-db. Ouvrir [Eureka 1](http://localhost:8761) et [Eureka 2](http://localhost:8762). Chercher REPAIR-MAINTENANCE-SERVICE et ses deux instances UP. Expliquer que la Gateway utilise lb://repair-maintenance-service. Dans le script, montrer les réponses 401 sans jeton, 403 avec USER, 400 pour un nom absent, 201 à la création, 200 en lecture et modification, 204 à la suppression et 404 après suppression. Repérer les ports 8083 et 8093 dans X-Instance-Port.
2. **Documentation · 1 point.** Ouvrir [Swagger via la Gateway](http://localhost:18080/swagger-ui.html), choisir MS3 et montrer [le JSON OpenAPI](http://localhost:18080/repair-maintenance/v3/api-docs). Développer POST /api/repair-requests/{id}/quote, le schéma des pièces et la réponse. Vérifier que les appels restent sur 18080. Montrer le schéma bearerAuth, puis les réponses 401, 403 et 409.
3. **Git · 1 point.** Montrer les commandes ci-dessous, puis ouvrir un changement précis et expliquer sa motivation. Distinguer ses propres développements des apports intégrés.

```powershell
git log origin/Réparation_entretien --no-merges --format="%h %ad %an %s" --date=short -- Backend/repair-maintenance-service
git show --stat e67052e
git show --stat e74c240
git log --oneline origin/master..HEAD
```

## Questions et modification en direct · 4 points

| Question | Réponse à expliquer avec le code |
|---|---|
| Pourquoi appeler MS1 deux fois dans deux fonctionnalités différentes ? | RepairRequestController reprend les données du véhicule de l’annonce à la création. RepairQuoteService.estimate calcule un montant et une durée à partir du véhicule. Le prix de base est multiplié par des coefficients d’âge, kilométrage, carburant et urgence, puis arrondi à deux décimales. |
| Quelles opérations consultent plusieurs services ? | fullQuote vérifie le garage chez MS5 et la compatibilité et la disponibilité des pièces chez MS4. La réservation vérifie le professionnel chez MS5 et consulte les avis chez MS6. |
| Pourquoi un 409 à la réservation ? | Le créneau peut être occupé. Autre cas, dès trois avis, une note strictement inférieure à 3,5 exige confirmLowRating=true. Une note égale à 3,5 passe. |
| Comment empêcher deux réservations simultanées ? | AppointmentService verrouille en base les lignes du garage avant de contrôler les chevauchements. Les deux répliques partagent PostgreSQL. Une transaction enregistre ensemble la demande et le rendez-vous. Un verrou Java local ne couvrirait qu’une JVM. |
| Où intervient Keycloak ? | Keycloak émet le JWT. Spring valide le jeton et convertit realm_access.roles en autorités ROLE_*. Le client est identifié par le jeton. Pour les catégories, PRO ou ADMIN peut créer, seul ADMIN peut supprimer. |
| Comment fonctionnent les rappels ? | Après validation de la transaction, MS3 publie un message différé. Après expiration, RabbitMQ le redirige vers la file de traitement. AppointmentReminderListener relit le rendez-vous et ignore ceux qui ne sont plus confirmés. |
| Que se passe-t-il si RabbitMQ tombe ? | RepairEventsPublisher journalise les exceptions AMQP. Un enregistrement déjà validé peut perdre sa notification. Une amélioration serait de persister l’événement avec les données métier, puis de réessayer la publication avec déduplication côté consommateur. |

**Exercice en direct.** Dans AppointmentService, passer MIN_REVIEWS_FOR_RATING de 3 à 5. Prédire les cas avant de tester avec une note de 3,2 sans confirmation. Quatre avis passent ce contrôle et cinq déclenchent un 409. Avec confirmation, le contrôle de réputation passe. Vérifier aussi le cas limite 3,5. Recompiler et redéployer les deux instances pour éviter des réponses différentes.

## Valeur ajoutée · 2 points

**Tolérance aux pannes.** Montrer les ports 8083 et 8093 dans le script PowerShell. Arrêter une seule réplique avec `docker compose stop repair2`, puis refaire plusieurs GET /api/garage-services dans Swagger. Inspecter X-Instance-Port. La réplique 8083 assure seule les lectures. Relancer `docker compose start repair2`, attendre son retour dans Eureka et répéter le script. La Gateway réessaie les GET jusqu’à trois fois en cas de panne transitoire. Elle ne rejoue pas les POST de réservation. La première lecture peut être plus lente pendant la mise à jour du registre.

Sur une base de démonstration, lancer `node scripts/verify.mjs --workflow`. Le scénario crée des données. Montrer dans le script les deux réservations concurrentes du même créneau, les codes attendus 201 et 409 et le contrôle d’une seule demande créée. Expliquer ensuite pourquoi MS1 bloque l’acceptation d’une offre pendant la réparation, puis montrer l’historique après intervention. Présenter cette fonctionnalité comme une intégration d’équipe en précisant sa contribution personnelle.

Pour RabbitMQ, ouvrir [la console](http://localhost:15672) et lancer `docker compose exec -T rabbitmq rabbitmqctl list_queues name consumers messages_ready`. Distinguer la suspension du garage reçue de MS5, les changements de statut et annulations publiés par MS3, et les rappels différés. Montrer un consommateur sur chacune des files ms6.notifications.repair et ms6.notifications.appointment. MS6 enregistre chaque notification en MySQL avant acquittement. La clé primaire eventId évite les doublons.

Exécuter `node scripts/verify.mjs --notifications` pour réserver à moins de 24 heures, recevoir un rappel immédiat et annuler le rendez-vous. Le script contrôle les notifications sur GET /api/interactions/notifications et vérifie leur absence pour un autre compte. Le test immédiat ne mesure pas le délai de plusieurs jours des autres rappels.

Sur données jetables uniquement, `node scripts/verify.mjs --suspension` suspend puis réactive le Garage du Port. Les demandes et rendez-vous ouverts annulés ne sont pas restaurés. Observer le résultat avec `docker compose logs --tail 100 repair repair2 interactions`.

Pour finir, utiliser `docker compose stop` dans le dossier de la démonstration afin de conserver les données.
