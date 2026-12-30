package tn.esprit.autoworld.vehiclesales.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import tn.esprit.autoworld.vehiclesales.client.dto.ProfileDto;

/**
 * OpenFeign client to MS5 (profiles-professionals-service).
 * name = the service name in Eureka: no URL and no port written here. Spring Cloud LoadBalancer
 * replaces the name with the address of one registered instance.
 */
@FeignClient(name = "profiles-professionals-service")
public interface ProfileClient {

    /** id = profile id of the seller. true when this user owns a professional profile verified by an admin. */
    @GetMapping("/api/profiles/{id}/pro-verified")
    boolean verified(@PathVariable("id") Long id);

	/** Exact path of the MS5 controller. 404 there becomes FeignException.NotFound here. */
	@GetMapping("/api/profiles/{id}")
	ProfileDto findById(@PathVariable("id") Long id);
}
