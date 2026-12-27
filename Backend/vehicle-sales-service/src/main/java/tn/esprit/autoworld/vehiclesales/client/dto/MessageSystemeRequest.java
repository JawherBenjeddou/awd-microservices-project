package tn.esprit.autoworld.vehiclesales.client.dto;

/** Body of POST /api/interactions/messagerie/conversations/systeme on MS6. */
public record MessageSystemeRequest(Long annonceId, String annonceTitre, Long vendeurId, Long acheteurId,
		String contenu) {
}
