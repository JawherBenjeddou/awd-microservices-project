package com.autoworld.vehiclerental.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record EtatDesLieuxRequest(
		@Min(0) int kilometrage,
		@Min(0) @Max(100) int niveauCarburant,
		String dommages,
		String photosUrl) {
}
