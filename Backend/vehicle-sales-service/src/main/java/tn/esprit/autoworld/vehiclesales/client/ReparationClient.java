package tn.esprit.autoworld.vehiclesales.client;

import java.util.List;
import java.util.UUID;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import tn.esprit.autoworld.vehiclesales.client.dto.DemandeReparationDto;
import tn.esprit.autoworld.vehiclesales.client.dto.NouvelleDemandeReparationDto;
import tn.esprit.autoworld.vehiclesales.client.dto.PrestationGarageDto;

/**
 * Synchronous calls to MS3 (repair-maintenance-service). The name is the service name in Eureka:
 * Spring Cloud LoadBalancer picks one of its instances, so no address is hard-coded.
 */
@FeignClient(name = "repair-maintenance-service")
public interface ReparationClient {

	@GetMapping("/api/repair-requests")
	List<DemandeReparationDto> listerDemandes();

	@PostMapping("/api/repair-requests")
	DemandeReparationDto creerDemande(@RequestBody NouvelleDemandeReparationDto demande);

	/** Compensation: removes a request created by MS1 when the rest of the operation fails. */
	@DeleteMapping("/api/repair-requests/{id}")
	void supprimerDemande(@PathVariable("id") UUID id);

	@GetMapping("/api/garage-services/{id}")
	PrestationGarageDto trouverPrestation(@PathVariable("id") UUID id);
}
