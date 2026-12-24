package com.autoworld.repairmaintenance.integration.interaction;

import java.util.UUID;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Atelier 4 - F4 : reputation du garage aupres de MS6 (avis).
 * URL vide par defaut : resolution via Eureka (lb).
 */
@FeignClient(name = "interaction-service", url = "${integration.interaction.url:}")
public interface InteractionClient {

	@GetMapping("/api/reviews/garages/{garageId}/summary")
	GarageRatingDto garageRating(@PathVariable("garageId") UUID garageId);

}
