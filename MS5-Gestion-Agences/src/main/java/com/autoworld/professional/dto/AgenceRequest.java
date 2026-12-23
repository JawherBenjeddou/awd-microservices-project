package com.autoworld.professional.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record AgenceRequest(
		@NotBlank String nom,
		@NotBlank String ville,
		String adresse,
		String telephone,
		@NotBlank @Email String email) {
}
