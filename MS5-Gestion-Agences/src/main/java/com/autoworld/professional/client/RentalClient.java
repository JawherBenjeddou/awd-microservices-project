package com.autoworld.professional.client;

import java.util.List;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Appel synchrone MS5 -> MS2 (endpoint existant de MS2). */
@FeignClient(name = "${autoworld.services.rental.name:vehicle-rental-service}",
		url = "${autoworld.services.rental.url:}")
public interface RentalClient {

	@GetMapping("/api/rentals/vehicles")
	List<VehiculeLocationDto> vehicules(@RequestParam(name = "actif", required = false) Boolean actif);
}
