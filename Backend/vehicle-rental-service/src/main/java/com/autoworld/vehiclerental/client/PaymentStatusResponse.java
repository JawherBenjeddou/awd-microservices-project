package com.autoworld.vehiclerental.client;

/** Reponse supposee de MS6 : GET /api/payments/{id} (contrat propose, a valider avec l'equipe). */
public record PaymentStatusResponse(Long paiementId, String statut) {
}
