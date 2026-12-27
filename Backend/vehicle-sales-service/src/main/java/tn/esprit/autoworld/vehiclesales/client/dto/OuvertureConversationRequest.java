package tn.esprit.autoworld.vehiclesales.client.dto;

/** Body of POST /api/interactions/messagerie/conversations on MS6. */
public record OuvertureConversationRequest(Long annonceId, String annonceTitre, Long vendeurId, Long acheteurId,
		String premierMessage) {
}
