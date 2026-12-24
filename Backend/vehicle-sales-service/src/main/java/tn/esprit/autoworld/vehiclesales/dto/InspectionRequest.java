package tn.esprit.autoworld.vehiclesales.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** garageServiceId: a service of a partner garage, from GET /api/garage-services on MS3. */
public record InspectionRequest(
		@Schema(example = "12") @NotNull @Positive Long acheteurId,
		@NotNull UUID garageServiceId,
		@Schema(example = "Verifier l'embrayage et les freins") @Size(max = 500) String commentaire) {
}
