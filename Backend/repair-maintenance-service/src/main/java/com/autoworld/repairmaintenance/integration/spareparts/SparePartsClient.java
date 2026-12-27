package com.autoworld.repairmaintenance.integration.spareparts;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Atelier 4 - C5 : pieces compatibles et stock aupres de MS4.
 * URL vide par defaut : resolution via Eureka (lb).
 */
@FeignClient(name = "spare-parts-service", url = "${integration.spare-parts.url:}")
public interface SparePartsClient {

	@GetMapping("/api/parts/compatible")
	CompatiblePartsResponse compatibleParts(@RequestParam("marque") String marque,
			@RequestParam("modele") String modele, @RequestParam("annee") Integer annee);

	@PostMapping("/api/parts/availability")
	PartAvailabilityResponse availability(@RequestBody PartAvailabilityRequest request);

}
