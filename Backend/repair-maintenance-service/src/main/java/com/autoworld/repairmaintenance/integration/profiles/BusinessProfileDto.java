package com.autoworld.repairmaintenance.integration.profiles;

import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Contrat MS5 profiles-professionals-service : fiche d'une entreprise. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BusinessProfileDto(UUID id, String name, String type, String status, boolean verified,
		String city) {
}
