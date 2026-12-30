package com.autoworld.vehiclerental.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Reponse de MS5 : GET /api/pros/{id}/verified. Seul "verified" decide de la publication d'un vehicule. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record VerificationStatusResponse(Long proId, Boolean verified, String statut, String type,
		String raisonSociale) {
}
