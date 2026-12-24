package com.autoworld.repairmaintenance.web;

import java.math.BigDecimal;
import com.autoworld.repairmaintenance.service.CurrentUser;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.autoworld.repairmaintenance.domain.GarageService;
import com.autoworld.repairmaintenance.domain.RepairRequest;
import com.autoworld.repairmaintenance.domain.RepairRequestStatus;
import com.autoworld.repairmaintenance.domain.UrgencyLevel;
import com.autoworld.repairmaintenance.domain.VehicleInfo;
import com.autoworld.repairmaintenance.integration.ListingDto;
import com.autoworld.repairmaintenance.integration.VehicleSalesClient;
import com.autoworld.repairmaintenance.messaging.RepairEventsPublisher;
import com.autoworld.repairmaintenance.repository.GarageServiceRepository;
import com.autoworld.repairmaintenance.repository.RepairRequestRepository;
import com.autoworld.repairmaintenance.service.RepairQuoteService;

@RestController
@RequestMapping("/api/repair-requests")
public class RepairRequestController {

	private final RepairRequestRepository repository;

	private final GarageServiceRepository garageServiceRepository;

	private final VehicleSalesClient vehicleSalesClient;

	private final RepairQuoteService quoteService;

	private final RepairEventsPublisher eventsPublisher;

	public RepairRequestController(RepairRequestRepository repository,
			GarageServiceRepository garageServiceRepository, VehicleSalesClient vehicleSalesClient,
			RepairQuoteService quoteService, RepairEventsPublisher eventsPublisher) {
		this.repository = repository;
		this.garageServiceRepository = garageServiceRepository;
		this.vehicleSalesClient = vehicleSalesClient;
		this.quoteService = quoteService;
		this.eventsPublisher = eventsPublisher;
	}

	@GetMapping
	public List<RepairRequestResponse> list() {
		return repository.findAll().stream()
                .filter(entity -> CurrentUser.professional() || CurrentUser.id().equals(entity.getCustomerId()))
				.sorted((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()))
				.map(entity -> RepairRequestResponse.from(entity, null))
				.toList();
	}

	@GetMapping("/{id}")
	public RepairRequestResponse get(@PathVariable UUID id) {
		RepairRequest entity = find(id);
		CurrentUser.check(entity.getCustomerId());
		return RepairRequestResponse.from(entity, fetchListing(entity));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public RepairRequestResponse create(@RequestBody RepairRequestRequest request) {
		RepairRequest entity = new RepairRequest();
		ListingDto listing = apply(entity, request, true);
		return RepairRequestResponse.from(repository.save(entity), listing);
	}

	@PutMapping("/{id}")
	public RepairRequestResponse update(@PathVariable UUID id, @RequestBody RepairRequestRequest request) {
		RepairRequest entity = find(id);
		RepairRequestStatus previous = entity.getStatus();
		ListingDto listing = apply(entity, request, false);
		RepairRequest saved = repository.save(entity);
		eventsPublisher.publishStatusChanged(saved, previous);
		return RepairRequestResponse.from(saved, listing);
	}

	/** Atelier 4 / F2 : estimation automatique du devis a partir du vehicule de l'annonce (MS1). */
	@PostMapping("/{id}/estimate")
	public RepairQuoteService.EstimateResponse estimate(@PathVariable UUID id,
			@RequestBody EstimateRequest request) {
		return quoteService.estimate(id, request.garageServiceId());
	}

	/** Atelier 4 / F3 : devis complet main d'oeuvre + pieces (MS5 + MS4). */
	@PostMapping("/{id}/quote")
	public RepairQuoteService.QuoteResponse quote(@PathVariable UUID id,
			@RequestBody QuoteRequest request) {
		return quoteService.fullQuote(id, request.garageServiceId(), request.parts());
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@PathVariable UUID id) {
		if (!repository.existsById(id)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Demande de reparation introuvable: " + id);
		}
		repository.deleteById(id);
	}

	private RepairRequest find(UUID id) {
		return repository.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
				"Demande de reparation introuvable: " + id));
	}

	private ListingDto apply(RepairRequest entity, RepairRequestRequest request, boolean creating) {
		if (request.problemDescription() == null || request.problemDescription().isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La description du probleme est obligatoire");
		}
		if (creating) entity.setCustomerId(CurrentUser.id());
		entity.setGarageId(request.garageId());
		entity.setVehicleListingId(request.vehicleListingId());
		entity.setProblemDescription(request.problemDescription().trim());
		entity.setUrgency(request.urgency() == null ? UrgencyLevel.MEDIUM : request.urgency());
		if (!creating && request.status() != null) {
			entity.setStatus(request.status());
		}
		if (!creating) entity.setQuotedPrice(request.quotedPrice());
		entity.setCurrency(request.currency());
		entity.setGarageComment(request.garageComment());
		entity.setGarageService(resolveGarageService(request.garageServiceId()));
		if (request.vehicle() != null) {
			entity.setVehicle(toVehicleInfo(request.vehicle()));
		}
		else if (creating) {
			entity.setVehicle(new VehicleInfo());
		}
		ListingDto listing = fetchListing(entity);
        if (listing != null && listing.vehicule() != null && request.vehicle() == null) {
            var v = listing.vehicule();
            entity.setVehicle(toVehicleInfo(new VehicleInfoRequest(v.marque(), v.modele(), v.annee(),
                    v.immatriculation(), v.kilometrage())));
        }
        return listing;
	}

	/** Atelier 3 - appel synchrone OpenFeign ; les erreurs sont traduites par RemoteServiceExceptionHandler. */
	private ListingDto fetchListing(RepairRequest entity) {
		return entity.getVehicleListingId() == null ? null
				: vehicleSalesClient.findById(entity.getVehicleListingId());
	}

	private GarageService resolveGarageService(UUID garageServiceId) {
		if (garageServiceId == null) {
			return null;
		}
		return garageServiceRepository.findById(garageServiceId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
						"Prestation inconnue: " + garageServiceId));
	}

	private VehicleInfo toVehicleInfo(VehicleInfoRequest request) {
		VehicleInfo vehicle = new VehicleInfo();
		vehicle.setVehicleBrand(request.vehicleBrand());
		vehicle.setVehicleModel(request.vehicleModel());
		vehicle.setVehicleYear(request.vehicleYear());
		vehicle.setLicensePlate(request.licensePlate());
		vehicle.setMileageKm(request.mileageKm());
		return vehicle;
	}

	public record VehicleInfoRequest(String vehicleBrand, String vehicleModel, Integer vehicleYear,
			String licensePlate, Integer mileageKm) {
	}

	public record EstimateRequest(UUID garageServiceId) {
	}

	public record QuoteRequest(UUID garageServiceId, List<RepairQuoteService.PartLine> parts) {
	}

	public record RepairRequestRequest(UUID customerId, UUID garageId, Long vehicleListingId, String problemDescription,
			UrgencyLevel urgency, RepairRequestStatus status, BigDecimal quotedPrice, String currency,
			String garageComment, UUID garageServiceId, VehicleInfoRequest vehicle) {
	}

	public record RepairRequestResponse(UUID id, UUID customerId, UUID garageId, Long vehicleListingId,
			String listingTitle, BigDecimal listingPrice, String problemDescription, UrgencyLevel urgency,
			RepairRequestStatus status, BigDecimal quotedPrice, String currency, String garageComment,
			UUID garageServiceId, String garageServiceName, VehicleInfoRequest vehicle, Instant createdAt,
			Instant updatedAt) {

		static RepairRequestResponse from(RepairRequest entity, ListingDto listing) {
			VehicleInfo v = entity.getVehicle();
			VehicleInfoRequest vehicle = v == null ? null
					: new VehicleInfoRequest(v.getVehicleBrand(), v.getVehicleModel(), v.getVehicleYear(),
							v.getLicensePlate(), v.getMileageKm());
			return new RepairRequestResponse(entity.getId(), entity.getCustomerId(), entity.getGarageId(),
					entity.getVehicleListingId(), listing == null ? null : listing.titre(),
					listing == null ? null : listing.prix(), entity.getProblemDescription(), entity.getUrgency(),
					entity.getStatus(), entity.getQuotedPrice(), entity.getCurrency(), entity.getGarageComment(),
					entity.getGarageService() == null ? null : entity.getGarageService().getId(),
					entity.getGarageService() == null ? null : entity.getGarageService().getName(), vehicle,
					entity.getCreatedAt(), entity.getUpdatedAt());
		}

	}

}
