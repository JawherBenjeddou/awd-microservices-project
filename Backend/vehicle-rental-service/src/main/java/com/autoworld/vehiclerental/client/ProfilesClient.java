package com.autoworld.vehiclerental.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "${autoworld.services.profiles.name:professional-service}",
		url = "${autoworld.services.profiles.url:}", fallbackFactory = ProfilesClientFallbackFactory.class)
public interface ProfilesClient {

	@GetMapping("/api/pros/{id}/verified")
	Boolean estVerifiee(@PathVariable("id") Long agenceId);

	/** Profil de l'agence (detail enrichi d'une reservation). */
	@GetMapping("/api/pros/{id}")
	ProfessionalProfileResponse profil(@PathVariable("id") Long agenceId);
}
