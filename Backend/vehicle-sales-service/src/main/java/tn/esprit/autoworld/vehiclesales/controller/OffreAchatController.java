package tn.esprit.autoworld.vehiclesales.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import tn.esprit.autoworld.vehiclesales.client.dto.ProfileDto;
import tn.esprit.autoworld.vehiclesales.dto.OffreAchatDetails;
import tn.esprit.autoworld.vehiclesales.dto.OffreAchatRequest;
import tn.esprit.autoworld.vehiclesales.dto.OffreAchatUpdateRequest;
import tn.esprit.autoworld.vehiclesales.entity.OffreAchat;
import tn.esprit.autoworld.vehiclesales.service.OffreAchatService;

@RestController
@RequestMapping("/api/offers")
@RequiredArgsConstructor
@Tag(name = "Purchase offers", description = "Offers on listings; buyers and sellers read from MS5 with OpenFeign")
public class OffreAchatController {

	private final OffreAchatService offreService;

	@Operation(summary = "Demo: read a profile from MS5 through OpenFeign")
	@ApiResponse(responseCode = "200", description = "Profile returned by MS5")
	@ApiResponse(responseCode = "404", description = "Unknown profile in MS5")
	@ApiResponse(responseCode = "503", description = "MS5 unavailable")
	@GetMapping("/profiles/{id}")
	public ProfileDto getProfile(@PathVariable Long id) {
		return offreService.findProfile(id);
	}

	@Operation(summary = "List offers, optionally filtered by buyer and/or listing")
	@GetMapping
	public List<OffreAchat> findAll(@RequestParam(required = false) Long acheteurId,
			@RequestParam(required = false) Long annonceId) {
		return offreService.findAll(acheteurId, annonceId);
	}

	@Operation(summary = "Get an offer with its listing and the buyer and seller profiles (2 Feign calls)")
	@ApiResponse(responseCode = "200", description = "Offer found")
	@ApiResponse(responseCode = "404", description = "Offer not found")
	@ApiResponse(responseCode = "503", description = "MS5 unavailable")
	@GetMapping("/{id}")
	public OffreAchatDetails findById(@PathVariable Long id) {
		return offreService.findDetails(id);
	}

	@Operation(summary = "Make an offer on a listing (rules 1 to 5)")
	@ApiResponse(responseCode = "201", description = "Offer created")
	@ApiResponse(responseCode = "400", description = "Invalid input or date in the future")
	@ApiResponse(responseCode = "404", description = "Unknown buyer (MS5) or listing")
	@ApiResponse(responseCode = "409", description = "Listing not published, or offer already made")
	@ApiResponse(responseCode = "502", description = "Unreadable answer from MS5")
	@ApiResponse(responseCode = "503", description = "MS5 unavailable")
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public OffreAchat create(@Valid @RequestBody OffreAchatRequest request) {
		return offreService.create(request);
	}

	@Operation(summary = "Change the amount, the message or the date of an offer")
	@ApiResponse(responseCode = "200", description = "Offer updated")
	@ApiResponse(responseCode = "400", description = "Invalid input or date in the future")
	@ApiResponse(responseCode = "404", description = "Offer not found")
	@PutMapping("/{id}")
	public OffreAchat update(@PathVariable Long id, @Valid @RequestBody OffreAchatUpdateRequest request) {
		return offreService.update(id, request);
	}

	@Operation(summary = "Withdraw an offer")
	@ApiResponse(responseCode = "204", description = "Offer deleted")
	@ApiResponse(responseCode = "404", description = "Offer not found")
	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@PathVariable Long id) {
		offreService.delete(id);
	}
}
