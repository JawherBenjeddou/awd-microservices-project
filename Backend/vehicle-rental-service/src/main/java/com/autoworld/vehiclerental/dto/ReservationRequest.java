package com.autoworld.vehiclerental.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ReservationRequest(
		@NotNull @Positive Long vehiculeId,
		@NotBlank String clientId,
		@NotNull LocalDate dateDebut,
		@NotNull LocalDate dateFin) {
}
