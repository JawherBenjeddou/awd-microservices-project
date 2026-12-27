# ASYNC 2 — Offre acceptée → les autres acheteurs sont prévenus (RabbitMQ → MS6)

**Besoin métier :** les acheteurs dont l'offre n'est pas retenue doivent le savoir, sans que la réponse au vendeur attende l'envoi de tous ces messages.

**Fonctionnement :** déclenché par l'acceptation de l'offre ([04-sync4-accepter-offre.md](04-sync4-accepter-offre.md)). MS1 publie `vente.offre.acceptee` avec la liste des offres refusées. MS6 consomme `messagerie.offre-acceptee` et écrit à chaque acheteur refusé dans sa propre conversation.

**Console MS1 : publication**

```text
23:35:24.237 INFO  [RabbitMQ] Evenement publie sur autoworld.vente avec la cle vente.offre.acceptee : OffreAccepteeEvent[evenementId=c32138ff-f590-4745-a309-f105b33e5b65, annonceId=1, annonceTitre=Renault Clio 5 - tres bon etat, vendeurId=7, offreAccepteeId=2, acheteurRetenuId=15, montantAccepte=46000.00, offresRefusees=[OffreRefusee[offreId=3, acheteurId=12, montant=45500.00]], dateAcceptation=2026-12-10T23:35:24]
23:35:24.254 INFO  [RabbitMQ] Evenement publie sur autoworld.vente avec la cle vente.offre.creee : OffreCreeeEvent[evenementId=eb68b3ed-a27e-4cb2-a950-ecf310f7ed00, offreId=4, annonceId=2, annonceTitre=Peugeot 208 Allure, prixAffiche=39000.00, vendeurId=9, acheteurId=12, montant=35000, ecartPourcentage=-10.3, message=null, dateOffre=2026-12-10T23:35:24]
```

**Console MS6 : consommation**

```text
===========================
   NOUVELLE NOTIFICATION : vente.offre.acceptee
===========================
Annonce #1 "Renault Clio 5 - tres bon etat" reservee pour l'acheteur 15 (46000 TND)
-> acheteur 12 prevenu (offre #3, conversation #1)
===========================
===========================
   NOUVELLE NOTIFICATION : vente.offre.creee
===========================
Annonce #2 "Peugeot 208 Allure" : offre #4 de l'acheteur 12
Nouvelle offre de 35000 TND (prix affiche 39000 TND, -10.3 %).
-> message ajoute a la conversation #3 (vendeur 9)
===========================
```

- OK — MS6 a consommé vente.offre.acceptee

### Messages vus par l'acheteur 12 (offre refusée)

```bash
curl -X GET "http://localhost:8086/api/interactions/messagerie/conversations/1/messages?userId=12"
```

Réponse : **HTTP 200**

```json
{
  "conversation": {
    "id": 1,
    "annonceId": 1,
    "annonceTitre": "Renault Clio 5 - tres bon etat",
    "vendeurId": 7,
    "acheteurId": 12,
    "statut": "OUVERTE",
    "dernierMessageLe": "2026-12-10T22:35:24.000Z",
    "creeLe": "2026-12-10T22:35:21.000Z"
  },
  "messages": [
    {
      "id": 1,
      "conversationId": 1,
      "auteurId": 12,
      "type": "TEXTE",
      "contenu": "Bonjour, la voiture est-elle toujours disponible ?",
      "envoyeLe": "2026-12-10T22:35:21.000Z"
    },
    {
      "id": 2,
      "conversationId": 1,
      "auteurId": 12,
      "type": "TEXTE",
      "contenu": "Je peux passer samedi ?",
      "envoyeLe": "2026-12-10T22:35:21.000Z"
    },
    {
      "id": 3,
      "conversationId": 1,
      "auteurId": null,
      "type": "SYSTEME",
      "contenu": "L'acheteur a demande une inspection avant achat : Remplacement plaquettes de frein (420 TND) chez un garage partenaire. Reference MS3 : a9d49510-6d53-4491-80e9-665de2840cab. Merci de convenir d'un rendez-vous pour presenter le vehicule.",
      "envoyeLe": "2026-12-10T22:35:21.000Z"
    },
    {
      "id": 4,
      "conversationId": 1,
      "auteurId": null,
      "type": "SYSTEME",
      "contenu": "Nouvelle offre de 45000 TND (prix affiche 48500 TND, -7.2 %). Message de l'acheteur : \"Paiement comptant\"",
      "envoyeLe": "2026-12-10T22:35:21.000Z"
    },
    {
      "id": 6,
      "conversationId": 1,
      "auteurId": null,
      "type": "SYSTEME",
      "contenu": "Nouvelle offre de 45500 TND (prix affiche 48500 TND, -6.2 %).",
      "envoyeLe": "2026-12-10T22:35:21.000Z"
    },
    {
      "id": 8,
      "conversationId": 1,
      "auteurId": null,
      "type": "SYSTEME",
      "contenu": "Le vendeur a retenu une autre offre pour \"Renault Clio 5 - tres bon etat\". Votre offre de 45500 TND n'a pas ete retenue.",
      "envoyeLe": "2026-12-10T22:35:24.000Z"
    }
  ]
}
```

- OK — Messages vus par l'acheteur 12 (offre refusée) → HTTP 200
- OK — Message « Votre offre de 45500 TND n'a pas ete retenue »
