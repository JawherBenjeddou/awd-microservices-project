package com.autoworld.repairmaintenance.integration.interaction;

import java.math.BigDecimal;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Contrat MS6 interaction-service : synthese des avis d'un garage. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GarageRatingDto(UUID garageId, long count, BigDecimal averageRating) {
}
