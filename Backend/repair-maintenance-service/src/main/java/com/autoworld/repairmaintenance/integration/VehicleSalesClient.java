package com.autoworld.repairmaintenance.integration;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Atelier 3 - client OpenFeign vers MS1. Aucune URL ni port en dur :
 * Spring Cloud LoadBalancer resout "vehicle-sales-service" via le registre Eureka.
 */
@FeignClient(name = "vehicle-sales-service")
public interface VehicleSalesClient {

	@GetMapping("/api/listings/{id}")
	ListingDto findById(@PathVariable("id") Long id);

}
