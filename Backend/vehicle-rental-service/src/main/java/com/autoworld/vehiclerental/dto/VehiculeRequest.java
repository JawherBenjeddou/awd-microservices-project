package com.autoworld.vehiclerental.dto;

import com.autoworld.vehiclerental.entity.CategorieLocation;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record VehiculeRequest(
		@NotNull @Positive Long agenceId,
		@NotBlank String marque,
		@NotBlank String modele,
		@Min(1886) @Max(2100) int annee,
		@NotNull CategorieLocation categorie,
		@Min(1) @Max(100) int nbPlaces,
		@NotBlank String ville) {
}
