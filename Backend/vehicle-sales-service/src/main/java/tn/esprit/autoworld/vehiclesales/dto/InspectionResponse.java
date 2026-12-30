package tn.esprit.autoworld.vehiclesales.dto;

import java.math.BigDecimal;
import java.util.UUID;

/** The inspection request created in MS3 and the conversation (MS6) where the seller was told. */
public record InspectionResponse(UUID demandeInspectionId, String statutDemande, UUID garageId, String prestation,
		BigDecimal prixEstime, String devise, Long conversationId) {
}
