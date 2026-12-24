package tn.esprit.autoworld.vehiclesales.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** A conversation of the Messagerie module (MS6). statut: OUVERTE or ARCHIVEE. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ConversationDto(Long id, Long annonceId, String annonceTitre, Long vendeurId, Long acheteurId,
		String statut) {
}
