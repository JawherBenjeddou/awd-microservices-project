# AutoWorld MS5 - Gestion des agences

Nom Eureka : `professional-service` (attendu par MS2) - port **8085** - base MySQL `agency_db`.

## Communications

| Type | Sens | Contrat |
|---|---|---|
| Synchrone 1 | MS2 -> MS5 | `GET /api/pros/{id}/verified` -> `true` / `false` |
| Synchrone 2 | MS5 -> MS2 | `GET /api/rentals/vehicles` (flotte ; bloque la suppression d'une agence) |
| Asynchrone 1 | MS5 -> MS2 | `professional.verified` `{agenceId, verified}` |
| Asynchrone 2 | MS2 -> MS5 | `damage.reported` -> incident ; suspension au seuil (3) |

Exchange `autoworld.events` ; queue `agency.damage-reported` (erreurs : `agency.damage-reported.dlq`).
MS5 publie aussi `agency.created|activated|deactivated|deleted` (queue `agency.events.audit`).

## Demarrage et tests (PowerShell 5.1, depuis le dossier Backend)

Prerequis : Docker Desktop demarre, MySQL demarre, ports 8761, 8080, 8082, 8085 libres.

```powershell
.\start-services.bat
# attendre environ 90 s
powershell -ExecutionPolicy Bypass -File .\test-integration.ps1
```

Resultats : `Backend\test-results.txt`. Logs : `Backend\logs\*.log`.

Lignes a chercher dans les logs de MS5 :

```powershell
Select-String -Path .\logs\ms5.log -Pattern "\[SYNC\]|\[ASYNC\]|SUSPENDUE"
```

## URLs

- Eureka : http://localhost:8761
- Swagger central (MS2 et MS5) : http://localhost:8080/swagger-ui.html
- Swagger MS5 : http://localhost:8085/swagger-ui/index.html
- Health MS5 : http://localhost:8085/actuator/health
- API MS5 via Gateway : http://localhost:8080/api/pros
- RabbitMQ : http://localhost:15672 (guest / guest)

## Limites

- Pas d'authentification (Keycloak) sur MS5.
- Si RabbitMQ tombe au moment d'une publication, l'evenement est journalise puis perdu.
- MS6 (paiement) absent : le script de test met la reservation a CONFIRMEE directement en base
  pour pouvoir faire le depart et le retour. Aucun code de paiement n'est modifie.
