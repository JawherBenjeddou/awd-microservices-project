package tn.esprit.autoworld.vehiclesales.controller;

import java.util.List;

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
import tn.esprit.autoworld.vehiclesales.dto.AcceptationOffreResponse;
import tn.esprit.autoworld.vehiclesales.dto.OffreRequest;
import tn.esprit.autoworld.vehiclesales.dto.OffreResponse;
import tn.esprit.autoworld.vehiclesales.service.OffreAchatService;

@RestController
@RequestMapping({"/api/listings/{annonceId}/offres", "/api/listings/{annonceId}/offers"})
@RequiredArgsConstructor
@Tag(name = "Offres d'achat", description = "Offers on a listing (async events to MS6 through RabbitMQ)")
public class OffreAchatController {

	private final OffreAchatService offreService;

	@Operation(summary = "[ASYNC 1] Make an offer",
			description = "Saves the offer, then publishes vente.offre.creee: MS6 posts it in the buyer/seller conversation.")
	@ApiResponse(responseCode = "201", description = "Offer saved, event published")
	@ApiResponse(responseCode = "409", description = "Listing not open to offers, price rules not met")
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public OffreResponse faireOffre(@PathVariable Long annonceId, @Valid @RequestBody OffreRequest request) {
		return offreService.faireOffre(annonceId, request);
	}

	@Operation(summary = "List the offers of a listing, newest first")
	@GetMapping
	public List<OffreResponse> offres(@PathVariable Long annonceId) {
		return offreService.offres(annonceId);
	}

	@Operation(summary = "[SYNC 4 - MS3 + MS6] [ASYNC 2] Accept an offer",
			description = "Checks in MS3 that the car is not being repaired, reserves the listing, tells the buyer in MS6, "
					+ "then publishes vente.offre.acceptee so MS6 tells the refused buyers.")
	@ApiResponse(responseCode = "200", description = "Offer accepted, listing RESERVEE")
	@ApiResponse(responseCode = "409", description = "Listing not PUBLIEE, offer already handled, or car under repair")
	@ApiResponse(responseCode = "503", description = "MS3 or MS6 unavailable: nothing was changed")
	@PutMapping("/{offreId}/accepter")
	public AcceptationOffreResponse accepter(@PathVariable Long annonceId, @PathVariable Long offreId) {
		return offreService.accepter(annonceId, offreId);
	}

	@Operation(summary = "Refuse an offer")
	@PutMapping("/{offreId}/refuser")
	public OffreResponse refuser(@PathVariable Long annonceId, @PathVariable Long offreId) {
		return offreService.refuser(annonceId, offreId);
	}
}
