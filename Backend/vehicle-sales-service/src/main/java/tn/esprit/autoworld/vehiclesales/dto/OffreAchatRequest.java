package tn.esprit.autoworld.vehiclesales.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Body of POST /api/offers. dateOffre is optional: now when missing. */
public record OffreAchatRequest(
		@Schema(description = "Buyer profile id in MS5 (1, 2 or 3 exist)", example = "1")
		@NotNull @Positive Long acheteurId,

		@Schema(description = "Listing id in MS1; the listing must be PUBLIEE", example = "1")
		@NotNull @Positive Long annonceId,

		@Schema(example = "46000")
		@NotNull @Positive BigDecimal montant,

		@Schema(example = "Interested, can we meet?")
		@Size(max = 1000) String message,

		@Schema(description = "Optional, now when missing; cannot be in the future", example = "2026-12-01T09:00:00")
		LocalDateTime dateOffre) {
}
