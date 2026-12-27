package com.autoworld.vehiclerental.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Client OpenFeign vers MS5 (profiles-professionals-service). Une agence de location est un profil
 * professionnel de MS5 ; son identifiant est l'agenceId des vehicules.
 */
@FeignClient(name = "${autoworld.services.profiles.name:profiles-professionals-service}",
		url = "${autoworld.services.profiles.url:}", fallbackFactory = ProfilesClientFallbackFactory.class)
public interface ProfilesClient {

	/** Statut de verification publie par MS5 (public) : {proId, verified, statut, type, raisonSociale}. */
	@GetMapping("/api/pros/{id}/verified")
	VerificationStatusResponse statutVerification(@PathVariable("id") Long agenceId);

	/** Seule une agence de location verifiee publie des vehicules (un garage verifie ne le peut pas). */
	default Boolean estVerifiee(Long agenceId) {
		VerificationStatusResponse statut = statutVerification(agenceId);
		return statut != null && Boolean.TRUE.equals(statut.verified())
				&& (statut.type() == null || "AGENCE_LOCATION".equals(statut.type()));
	}

	/** Agence du professionnel connecte (jeton relaye) : 404 s'il n'a pas de profil professionnel. */
	@GetMapping("/api/pros/me")
	ProfessionalProfileResponse monAgence();

	/** Profil de l'agence (detail enrichi d'une reservation). */
	@GetMapping("/api/pros/{id}")
	ProfessionalProfileResponse profil(@PathVariable("id") Long agenceId);
}
