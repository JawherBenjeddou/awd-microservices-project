package com.autoworld.vehiclerental.client;

/** Reponse supposee de MS6 : POST /api/payments/{id}/refund (contrat propose, a valider avec l'equipe). */
public record PaymentRefundResponse(Long paiementId, String statut) {
}
