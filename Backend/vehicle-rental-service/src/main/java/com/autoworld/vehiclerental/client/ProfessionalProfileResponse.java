package com.autoworld.vehiclerental.client;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Reponse de MS5 : GET /api/pros/{id}. MS5 nomme l'agence "raisonSociale" et donne son "statut"
 * (VERIFIE, EN_ATTENTE, REJETE, SUSPENDU) ; MS2 expose id, nom, ville et verified. Les autres
 * champs (adresse, horaires, promotions...) sont ignores pour rester tolerant aux evolutions.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProfessionalProfileResponse(Long id, String nom, String ville, Boolean verified) {

	@JsonCreator
	public ProfessionalProfileResponse(@JsonProperty("id") Long id,
			@JsonProperty("nom") @JsonAlias("raisonSociale") String nom,
			@JsonProperty("ville") String ville,
			@JsonProperty("verified") Boolean verified,
			@JsonProperty("statut") String statut) {
		this(id, nom, ville, verified != null ? verified : (statut == null ? null : "VERIFIE".equals(statut)));
	}
}
