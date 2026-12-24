package tn.esprit.autoworld.vehiclesales.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import tn.esprit.autoworld.vehiclesales.dto.ContactRequest;
import tn.esprit.autoworld.vehiclesales.dto.ContactResponse;
import tn.esprit.autoworld.vehiclesales.dto.HistoriqueEntretienResponse;
import tn.esprit.autoworld.vehiclesales.dto.InspectionRequest;
import tn.esprit.autoworld.vehiclesales.dto.InspectionResponse;
import tn.esprit.autoworld.vehiclesales.entity.AnnonceVente;
import tn.esprit.autoworld.vehiclesales.service.AnnonceVenteService;
import tn.esprit.autoworld.vehiclesales.service.HistoriqueEntretienService;
import tn.esprit.autoworld.vehiclesales.service.MiseEnRelationService;

@RestController
@RequestMapping("/api/listings/{id}")
@RequiredArgsConstructor
@Tag(name = "Interactions inter-services", description = "Features of MS1 that call MS3 and MS6")
public class AnnonceInteractionController {

	private final HistoriqueEntretienService historiqueService;

	private final MiseEnRelationService miseEnRelationService;

	private final AnnonceVenteService annonceService;

	@Operation(summary = "[SYNC 1 - MS3] Maintenance history and reliability score of the vehicle")
	@ApiResponse(responseCode = "200", description = "Report built from the MS3 repair requests")
	@ApiResponse(responseCode = "503", description = "MS3 unavailable")
	@GetMapping("/historique-entretien")
	public HistoriqueEntretienResponse historiqueEntretien(@PathVariable Long id) {
		return historiqueService.historique(id);
	}

	@Operation(summary = "[SYNC 2 - MS6] Contact the seller",
			description = "Opens the buyer/seller conversation in MS6, or returns the existing one.")
	@ApiResponse(responseCode = "200", description = "Conversation opened or found")
	@ApiResponse(responseCode = "409", description = "Listing not on sale, or the buyer is the seller")
	@ApiResponse(responseCode = "503", description = "MS6 unavailable")
	@PostMapping("/contact")
	public ContactResponse contacter(@PathVariable Long id, @Valid @RequestBody ContactRequest request) {
		return miseEnRelationService.contacterVendeur(id, request);
	}

	@Operation(summary = "[SYNC 3 - MS3 + MS6] Book a pre-purchase inspection",
			description = "Checks the garage service in MS3, creates the inspection request in MS3, then tells the seller "
					+ "in MS6. If MS6 fails, the MS3 request is deleted (compensation).")
	@ApiResponse(responseCode = "201", description = "Inspection requested, seller told")
	@ApiResponse(responseCode = "404", description = "Listing or garage service not found")
	@ApiResponse(responseCode = "409", description = "Listing not on sale, buyer is the seller, service inactive")
	@ApiResponse(responseCode = "503", description = "MS3 or MS6 unavailable")
	@PostMapping("/inspection")
	@ResponseStatus(HttpStatus.CREATED)
	public InspectionResponse inspection(@PathVariable Long id, @Valid @RequestBody InspectionRequest request) {
		return miseEnRelationService.demanderInspection(id, request);
	}

	@Operation(summary = "[ASYNC 3] Confirm the sale",
			description = "RESERVEE -> VENDUE, then publishes vente.annonce.vendue: MS6 closes every conversation about the listing.")
	@ApiResponse(responseCode = "200", description = "Listing VENDUE, event published")
	@ApiResponse(responseCode = "409", description = "Listing not RESERVEE")
	@PutMapping({"/vente", "/sold"})
	public AnnonceVente vendre(@PathVariable Long id) {
		return annonceService.vendre(id);
	}
}
