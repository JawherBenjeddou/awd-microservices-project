#!/usr/bin/env bash
# Demonstration Atelier 4 + 5 - MS3 securise par Keycloak (a lancer dans Git Bash, depuis la racine du depot)
# Prerequis : pile demarree (Keycloak 8180, Eureka 8761, MS1 8081, stub 18085, MS3 8093 avec lead-minutes=0, RabbitMQ)
set -u

G=http://localhost:8093
MS1=http://localhost:8081
STUB5=http://localhost:18085
RMQ=http://localhost:15672
KEYCLOAK=http://localhost:8180/realms/autoworld
GARAGE_A=44444444-4444-4444-4444-444444444444   # bien note cote stub MS6 (4.3/12)
GARAGE_B=33333333-3333-3333-3333-333333333333   # mal note cote stub MS6 (2.5/4)
CUSTOMER=11111111-1111-1111-1111-111111111111

uuid() { grep -o '"id":"[^"]*"' | head -1 | cut -d'"' -f4; }
step() { echo; echo "================ $* ================"; }

step "[0] Sante MS3"
curl -s $G/actuator/health; echo

step "[0b] Securite Keycloak (Atelier 5)"
echo -n "Sans jeton sur /api/service-categories (401 attendu) : "
curl -s -o /dev/null -w "[%{http_code}]\n" $G/api/service-categories
TOKEN=$(curl -s -X POST "$KEYCLOAK/protocol/openid-connect/token" \
  -d "grant_type=password" -d "client_id=autoworld-client" \
  -d "username=user" -d "password=password" | grep -o '"access_token":"[^"]*"' | cut -d'"' -f4)
if [ -z "$TOKEN" ]; then
  echo "ECHEC : jeton non obtenu aupres de $KEYCLOAK (Keycloak est-il demarre sur le port 8180 ?)"
  exit 1
fi
AUTH="Authorization: Bearer $TOKEN"
echo "Jeton utilisateur 'user' obtenu (${#TOKEN} caracteres), role USER"
echo -n "Avec jeton sur /api/service-categories (200 attendu) : "
curl -s -o /dev/null -w "[%{http_code}]\n" -H "$AUTH" $G/api/service-categories

RAPPEL_AT=$(date -d '+2 minutes' +%Y-%m-%dT%H:%M:%S)
echo "Heure du rendez-vous / rappel : $RAPPEL_AT"

step "[1] Prestations (A = garage bien note, B = garage mal note)"
CAT=$(curl -s -H "$AUTH" $G/api/service-categories | tr '}' '\n' | grep Freinage | grep -o '"id":"[^"]*"' | head -1 | cut -d'"' -f4)
echo "Categorie Freinage : $CAT"

SA=$(curl -s -X POST -H "$AUTH" $G/api/garage-services -H "Content-Type: application/json" -d "{
  \"garageId\":\"$GARAGE_A\",\"name\":\"Remplacement plaquettes\",\"basePrice\":150.00,
  \"currency\":\"TND\",\"estimatedDurationMinutes\":90,\"categoryId\":\"$CAT\"}" | uuid)
echo "Prestation A : $SA"

SB=$(curl -s -X POST -H "$AUTH" $G/api/garage-services -H "Content-Type: application/json" -d "{
  \"garageId\":\"$GARAGE_B\",\"name\":\"Diagnostic freinage\",\"basePrice\":80.00,
  \"currency\":\"TND\",\"estimatedDurationMinutes\":60,\"categoryId\":\"$CAT\"}" | uuid)
echo "Prestation B : $SB"

step "[2] F1 - annonce MS1 + demande MS3 (enrichissement Feign)"
LID=$(curl -s -X POST $MS1/api/listings -H "Content-Type: application/json" -d '{
  "vendeurId":10,"titre":"BMW Serie 3 320d - demo","description":"Berline diesel","prix":45900.00,
  "negociable":true,"statut":"PUBLIEE",
  "vehicule":{"marque":"BMW","modele":"Serie 3","annee":2019,"kilometrage":78000,"carburant":"DIESEL"}}' \
  | grep -o '"id":[0-9]*' | head -1 | cut -d: -f2)
echo "Annonce MS1 : $LID"

REQ=$(curl -s -X POST -H "$AUTH" $G/api/repair-requests -H "Content-Type: application/json" -d "{
  \"customerId\":\"$CUSTOMER\",\"garageId\":\"$GARAGE_A\",\"vehicleListingId\":$LID,
  \"problemDescription\":\"Bruit moteur au demarrage et voyant frein allume\",\"urgency\":\"HIGH\"}" | uuid)
echo "Demande MS3 : $REQ"
echo -n "Enrichissement : "
curl -s -H "$AUTH" $G/api/repair-requests/$REQ | grep -o '"listingTitle":"[^"]*"'

step "[3] F2 - estimation automatique (MS1)"
curl -s -X POST -H "$AUTH" $G/api/repair-requests/$REQ/estimate -H "Content-Type: application/json" \
  -d "{\"garageServiceId\":\"$SA\"}"; echo
echo "Attendu : estimatedPrice 212.63 | durationMinutes 108"

step "[4] F3 - devis complet (MS5 + MS4)"
echo -n "Devis : "
curl -s -X POST -H "$AUTH" $G/api/repair-requests/$REQ/quote -H "Content-Type: application/json" \
  -d "{\"garageServiceId\":\"$SA\",\"parts\":[{\"partId\":101,\"quantity\":2},{\"partId\":102,\"quantity\":1}]}"; echo
echo "Attendu : totalPrice 425.50"
echo -n "Stock insuffisant (409 attendu) : "
curl -s -o - -w " [%{http_code}]\n" -X POST -H "$AUTH" $G/api/repair-requests/$REQ/quote \
  -H "Content-Type: application/json" -d "{\"garageServiceId\":\"$SA\",\"parts\":[{\"partId\":104,\"quantity\":1}]}"
echo -n "Piece incompatible (409 attendu) : "
curl -s -o - -w " [%{http_code}]\n" -X POST -H "$AUTH" $G/api/repair-requests/$REQ/quote \
  -H "Content-Type: application/json" -d "{\"garageServiceId\":\"$SA\",\"parts\":[{\"partId\":999,\"quantity\":1}]}"

step "[5] F4 - rendez-vous verifie (MS5 + MS6)"
# Reset des files de rappel : un message anterieur a TTL plus long bloquerait la tete de file
# (la TTL RabbitMQ n'est evaluee que pour le message en tete). La demo part donc d'une file vide.
curl -s -u autoworld:autoworld -X DELETE "$RMQ/api/queues/%2F/ms3.appointment.reminder.delay/contents" > /dev/null

echo -n "Garage B mal note (409 attendu) : "
curl -s -o - -w " [%{http_code}]\n" -X POST -H "$AUTH" $G/api/appointments -H "Content-Type: application/json" -d "{
  \"customerId\":\"$CUSTOMER\",\"garageId\":\"$GARAGE_B\",\"garageServiceId\":\"$SB\",
  \"scheduledAt\":\"$RAPPEL_AT\"}"

APPT_B=$(curl -s -X POST -H "$AUTH" $G/api/appointments -H "Content-Type: application/json" -d "{
  \"customerId\":\"$CUSTOMER\",\"garageId\":\"$GARAGE_B\",\"garageServiceId\":\"$SB\",
  \"scheduledAt\":\"$RAPPEL_AT\",\"confirmLowRating\":true}" | uuid)
echo "Garage B confirme malgre la note (201 attendu) : RDV $APPT_B"

APPT_A=$(curl -s -X POST -H "$AUTH" $G/api/appointments -H "Content-Type: application/json" -d "{
  \"customerId\":\"$CUSTOMER\",\"garageId\":\"$GARAGE_A\",\"garageServiceId\":\"$SA\",
  \"repairRequestId\":\"$REQ\",\"scheduledAt\":\"$RAPPEL_AT\",\"notes\":\"Voyant frein allume\"}" | uuid)
echo "Garage A : RDV $APPT_A (log MS3 : 'Rappel planifie ... dans N s')"

step "[6] A1 - suspension du garage A via RabbitMQ"
curl -s -X POST "$STUB5/simulate/garage-status?garageId=$GARAGE_A&status=SUSPENDED" > /dev/null
sleep 3
echo -n "Demande : "
curl -s -H "$AUTH" $G/api/repair-requests/$REQ | grep -o '"status":"[^"]*"'
echo -n "RDV A : "
curl -s -H "$AUTH" $G/api/appointments | tr '}' '\n' | grep "$APPT_A" | grep -o '"status":"[^"]*"'
echo "Attendu : REJECTED / CANCELLED (log MS3 : 'Evenement ... deja traite' au rejeu)"

step "[7] A2 - evenements publies vers MS6 (jeton propage dans l'en-tete AMQP)"
echo "ms6.notifications.repair :"
curl -s -u autoworld:autoworld -X POST "$RMQ/api/queues/%2F/ms6.notifications.repair/get" \
  -H "Content-Type: application/json" -d '{"count":1,"ackmode":"ack_requeue_true","encoding":"auto"}' \
  | grep -o '"routing_key":"[^"]*"\|"Authorization":"Bearer'
echo "ms6.notifications.appointment :"
curl -s -u autoworld:autoworld -X POST "$RMQ/api/queues/%2F/ms6.notifications.appointment/get" \
  -H "Content-Type: application/json" -d '{"count":3,"ackmode":"ack_requeue_true","encoding":"auto"}' \
  | grep -o '"routing_key":"[^"]*"\|"Authorization":"Bearer'

step "[8] A3 - rappel differe (TTL + DLX), annulation-safe"
BEFORE=$(curl -s -u autoworld:autoworld "$RMQ/api/queues/%2F/ms3.appointment.reminder" \
  | grep -o '"deliver_get":[0-9]*' | head -1 | cut -d: -f2)

echo "Attente jusqu'a $RAPPEL_AT (les 2 rappels ont la meme echeance)..."
TARGET=$(( $(date -d "$RAPPEL_AT" +%s) + 5 ))
while [ "$(date +%s)" -lt "$TARGET" ]; do sleep 2; done

echo -n "Remise des rappels aux listeners : "
DELIVERED=0
for i in $(seq 1 12); do
  sleep 2
  NOW=$(curl -s -u autoworld:autoworld "$RMQ/api/queues/%2F/ms3.appointment.reminder" \
    | grep -o '"deliver_get":[0-9]*' | head -1 | cut -d: -f2)
  DELIVERED=$(( NOW - BEFORE ))
  [ "$DELIVERED" -ge 2 ] && break
done
echo "$DELIVERED (TTL expiree -> DLX -> ms3.appointment.reminder)"
echo "Regarder la console MS3 :"
echo "  RAPPEL: rendez-vous $APPT_B ...        (rappel recu)"
echo "  Rappel annule: rendez-vous $APPT_A ... CANCELLED (annulation respectee)"

step "[9] Reactivation du garage A"
curl -s -X POST "$STUB5/simulate/garage-status?garageId=$GARAGE_A&status=ACTIVE" > /dev/null
sleep 3
echo -n "Prestation A active : "
curl -s -H "$AUTH" $G/api/garage-services/$SA | grep -o '"active":[a-z]*'
echo "Log MS3 attendu : 'Garage 44444444-... reactive: 1 prestations reactivent'"

step "[10] Droits - DELETE reserve au role ADMIN"
ADMIN=$(curl -s -X POST "$KEYCLOAK/protocol/openid-connect/token" \
  -d "grant_type=password" -d "client_id=autoworld-client" \
  -d "username=admin" -d "password=admin" | grep -o '"access_token":"[^"]*"' | cut -d'"' -f4)
TMP_CAT=$(curl -s -X POST -H "$AUTH" -H "Content-Type: application/json" \
  -d '{"name":"Securite-Test","description":"categorie jetable pour tester 403 puis 204"}' \
  $G/api/service-categories | uuid)
echo "Categorie jetable : $TMP_CAT"
echo -n "DELETE avec jeton USER (403 attendu) : "
curl -s -o /dev/null -w "[%{http_code}]\n" -X DELETE -H "$AUTH" $G/api/service-categories/$TMP_CAT
echo -n "DELETE avec jeton ADMIN (204 attendu) : "
curl -s -o /dev/null -w "[%{http_code}]\n" -X DELETE -H "Authorization: Bearer $ADMIN" $G/api/service-categories/$TMP_CAT

echo
echo "FIN DE LA DEMONSTRATION"
