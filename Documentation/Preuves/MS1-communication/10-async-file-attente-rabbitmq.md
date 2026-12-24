# Asynchrone : MS6 arrêté → les messages attendent dans RabbitMQ

Étape 4 de l'atelier RabbitMQ : le consommateur (MS6) est arrêté (voir [09-sync3-compensation.md](09-sync3-compensation.md), étape 1). MS1 publie un événement, le message reste **Ready** dans sa queue durable ; au redémarrage, MS6 le consomme.


## 1. Offre publiée pendant que MS6 est arrêté

### L'acheteur 40 fait une offre de 20 000 sur l'annonce D

```bash
curl -X POST "http://localhost:8081/api/listings/5/offres" \
  -H "Content-Type: application/json" \
  -d '{"acheteurId": 40, "montant": 20000}'
```

Réponse : **HTTP 201**

```json
{
  "id": 6,
  "annonceId": 5,
  "acheteurId": 40,
  "montant": 20000,
  "message": null,
  "statut": "EN_ATTENTE",
  "dateOffre": "2026-12-10T23:35:51"
}
```

- OK — L'acheteur 40 fait une offre de 20 000 sur l'annonce D → HTTP 201

Queue `messagerie.offre-creee` (API de RabbitMQ) :

```json
{
  "name": "messagerie.offre-creee",
  "durable": true,
  "messages_ready": 1,
  "messages_unacknowledged": 0,
  "consumers": 0
}
```

- OK — 1 message Ready, 0 consommateur

**Console MS1**

```text
23:35:51.877 INFO  [RabbitMQ] Evenement publie sur autoworld.vente avec la cle vente.offre.creee : OffreCreeeEvent[evenementId=a9aa5f15-4c9d-453a-91f4-4c30a3b292bb, offreId=6, annonceId=5, annonceTitre=Kia Picanto - citadine, prixAffiche=21000.00, vendeurId=7, acheteurId=40, montant=20000, ecartPourcentage=-4.8, message=null, dateOffre=2026-12-10T23:35:51]
```


## 2. Redémarrage de MS6

**Console MS6 au redémarrage**

```text
[db] database ready
[http] interaction-service listening on port 8086
registered with eureka:  INTERACTION-SERVICE/interaction-service:8086
[messagerie] ecoute de la queue messagerie.offre-creee (autoworld.vente / vente.offre.creee)
[messagerie] ecoute de la queue messagerie.offre-acceptee (autoworld.vente / vente.offre.acceptee)
[messagerie] ecoute de la queue messagerie.annonce-vendue (autoworld.vente / vente.annonce.vendue)
[rabbitmq] connected, consumers ready
===========================
   NOUVELLE NOTIFICATION : vente.offre.creee
===========================
Annonce #5 "Kia Picanto - citadine" : offre #6 de l'acheteur 40
Nouvelle offre de 20000 TND (prix affiche 21000 TND, -4.8 %).
-> message ajoute a la conversation #6 (vendeur 7)
===========================
```

```json
{
  "name": "messagerie.offre-creee",
  "messages_ready": 0,
  "messages_unacknowledged": 0,
  "consumers": 1
}
```

- OK — Le message en attente a été consommé au redémarrage (Ready 0, 1 consommateur)
