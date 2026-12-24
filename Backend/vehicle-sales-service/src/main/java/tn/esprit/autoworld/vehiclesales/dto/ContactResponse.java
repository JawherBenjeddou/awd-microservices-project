package tn.esprit.autoworld.vehiclesales.dto;

/** nouvelleConversation is false when the buyer had already contacted the seller about this listing. */
public record ContactResponse(Long conversationId, boolean nouvelleConversation, Long annonceId, Long vendeurId,
		Long acheteurId, String statutConversation) {
}
