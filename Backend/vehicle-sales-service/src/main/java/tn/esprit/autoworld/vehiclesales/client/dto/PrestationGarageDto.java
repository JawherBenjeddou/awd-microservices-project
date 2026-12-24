package tn.esprit.autoworld.vehiclesales.client.dto;

import java.math.BigDecimal;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** A garage service as returned by MS3 (GET /api/garage-services/{id}). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PrestationGarageDto(UUID id, UUID garageId, String name, String description, BigDecimal basePrice,
		String currency, Integer estimatedDurationMinutes, boolean active, String categoryName) {
}
