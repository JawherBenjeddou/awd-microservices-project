package tn.esprit.autoworld.vehiclesales.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Body of PUT /api/offers/{id}: only the fields sent are changed. */
public record OffreAchatUpdateRequest(
		@Schema(example = "46500")
		@Positive BigDecimal montant,

		@Schema(example = "Final offer")
		@Size(max = 1000) String message,

		@Schema(description = "Cannot be in the future", example = "2026-12-02T10:00:00")
		LocalDateTime dateOffre) {
}
