package tn.esprit.autoworld.vehiclesales.dto;

import tn.esprit.autoworld.vehiclesales.entity.StatutAnnonce;

/**
 * Result of accepting an offer: the accepted offer, the new listing status (RESERVEE), how many
 * other offers were refused, and the conversation (MS6) where the buyer was told.
 */
public record AcceptationOffreResponse(OffreResponse offre, StatutAnnonce statutAnnonce, int offresRefusees,
		Long conversationId) {
}
