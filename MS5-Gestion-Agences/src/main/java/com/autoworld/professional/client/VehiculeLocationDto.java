package com.autoworld.professional.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Sous-ensemble de VehiculeResponse de MS2. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record VehiculeLocationDto(Long id, Long agenceId, String marque, String modele, String ville,
		boolean actif) {
}
