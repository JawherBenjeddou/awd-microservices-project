package com.autoworld.repairmaintenance.integration;

import java.math.BigDecimal;

/**
 * Atelier 3/4 - DTO distant : sous-ensemble du JSON renvoye par MS1
 * pour GET /api/listings/{id}. Les cles reprennent celles du JSON.
 */
public record ListingDto(Long id, Long vendeurId, String titre, String description, BigDecimal prix,
		Boolean negociable, String statut, VehiculeDto vehicule) {

	/** Atelier 4 - caracteristiques du vehicule necessaires a l'estimation et aux pieces. */
	public record VehiculeDto(Long id, String marque, String modele, Integer annee, Integer kilometrage,
			String carburant, String immatriculation) {
	}

}
