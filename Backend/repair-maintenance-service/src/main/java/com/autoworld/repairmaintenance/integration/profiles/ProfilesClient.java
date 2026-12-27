package com.autoworld.repairmaintenance.integration.profiles;

import java.util.UUID;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Atelier 4 - C3 : verification du garage aupres de MS5.
 * URL vide par defaut : resolution via Eureka (lb).
 */
@FeignClient(name = "profiles-professionals-service", url = "${integration.profiles.url:}")
public interface ProfilesClient {

	@GetMapping("/api/business-profiles/{id}")
	BusinessProfileDto findBusinessProfile(@PathVariable("id") UUID id);

}
