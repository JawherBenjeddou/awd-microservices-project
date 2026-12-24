package tn.esprit.autoworld.vehiclesales.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record OffreRequest(
		@Schema(example = "12") @NotNull @Positive Long acheteurId,
		@Schema(example = "45000") @NotNull @Positive BigDecimal montant,
		@Schema(example = "Je peux passer voir la voiture samedi") @Size(max = 1000) String message) {
}
