package tn.esprit.autoworld.vehiclesales.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ContactRequest(
		@Schema(example = "12") @NotNull @Positive Long acheteurId,
		@Schema(example = "Bonjour, la voiture est-elle toujours disponible ?") @Size(max = 2000) String message) {
}
