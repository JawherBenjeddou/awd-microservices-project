package com.autoworld.repairmaintenance.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.autoworld.repairmaintenance.domain.GarageService;
import com.autoworld.repairmaintenance.domain.RepairRequest;
import com.autoworld.repairmaintenance.domain.RepairRequestStatus;
import com.autoworld.repairmaintenance.domain.UrgencyLevel;
import com.autoworld.repairmaintenance.domain.VehicleInfo;
import com.autoworld.repairmaintenance.integration.ListingDto;
import com.autoworld.repairmaintenance.integration.VehicleSalesClient;
import com.autoworld.repairmaintenance.integration.profiles.BusinessProfileDto;
import com.autoworld.repairmaintenance.integration.profiles.ProfilesClient;
import com.autoworld.repairmaintenance.integration.spareparts.CompatiblePartDto;
import com.autoworld.repairmaintenance.integration.spareparts.CompatiblePartsResponse;
import com.autoworld.repairmaintenance.integration.spareparts.PartAvailabilityRequest;
import com.autoworld.repairmaintenance.integration.spareparts.PartAvailabilityResponse;
import com.autoworld.repairmaintenance.integration.spareparts.SparePartsClient;
import com.autoworld.repairmaintenance.messaging.RepairEventsPublisher;
import com.autoworld.repairmaintenance.repository.GarageServiceRepository;
import com.autoworld.repairmaintenance.repository.RepairRequestRepository;

/**
 * Atelier 4 - logique metier des devis :
 * F2 estimation automatique a partir du vehicule de l'annonce (MS1) ;
 * F3 devis complet main d'oeuvre + pieces (MS5 verifie le garage, MS4 la compatibilite et le stock).
 */
@Service
public class RepairQuoteService {

	private static final Logger log = LoggerFactory.getLogger(RepairQuoteService.class);

	private final RepairRequestRepository repairRequestRepository;

	private final GarageServiceRepository garageServiceRepository;

	private final VehicleSalesClient vehicleSalesClient;

	private final ProfilesClient profilesClient;

	private final SparePartsClient sparePartsClient;

	private final RepairEventsPublisher publisher;

	public RepairQuoteService(RepairRequestRepository repairRequestRepository,
			GarageServiceRepository garageServiceRepository, VehicleSalesClient vehicleSalesClient,
			ProfilesClient profilesClient, SparePartsClient sparePartsClient, RepairEventsPublisher publisher) {
		this.repairRequestRepository = repairRequestRepository;
		this.garageServiceRepository = garageServiceRepository;
		this.vehicleSalesClient = vehicleSalesClient;
		this.profilesClient = profilesClient;
		this.sparePartsClient = sparePartsClient;
		this.publisher = publisher;
	}

	public EstimateResponse estimate(UUID repairRequestId, UUID garageServiceId) {
		RepairRequest entity = findRequest(repairRequestId);
		requireEstimable(entity);
		GarageService service = requireService(entity, garageServiceId);
		VehicleContext vehicle = resolveListingVehicle(entity);
		Estimation estimation = computeEstimate(service, vehicle, entity.getUrgency());

		RepairRequestStatus previous = entity.getStatus();
		entity.setGarageService(service);
		entity.setQuotedPrice(estimation.total());
		entity.setCurrency(currencyOf(service));
		entity.setStatus(RepairRequestStatus.QUOTED);
		entity.setGarageComment(estimation.summary());
		RepairRequest saved = repairRequestRepository.save(entity);
		publisher.publishStatusChanged(saved, previous);

		log.info("F2 estimation: demande {} -> {} {} (duree {} min)", saved.getId(), estimation.total(),
				saved.getCurrency(), estimation.durationMinutes());
		return new EstimateResponse(saved.getId(), saved.getStatus(), service.getId(), service.getName(),
				estimation.basePrice(), estimation.ageFactor(), estimation.mileageFactor(),
				estimation.fuelFactor(), estimation.urgencyFactor(), estimation.total(), saved.getCurrency(),
				estimation.durationMinutes(), vehicle.marque(), vehicle.modele(), vehicle.annee(),
				vehicle.kilometrage(), vehicle.carburant(), estimation.summary());
	}

	public QuoteResponse fullQuote(UUID repairRequestId, UUID garageServiceId, List<PartLine> parts) {
		if (parts == null || parts.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Au moins une piece est requise pour un devis complet");
		}
		for (PartLine line : parts) {
			if (line == null || line.partId() == null || line.quantity() == null || line.quantity() <= 0) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
						"Chaque ligne de piece doit contenir partId et une quantite positive");
			}
		}

		RepairRequest entity = findRequest(repairRequestId);
		requireEstimable(entity);
		GarageService service = requireService(entity, garageServiceId);
		UUID garageId = requireGarageId(entity);
		VehicleContext vehicle = resolveVehicle(entity);
		if (isBlank(vehicle.marque()) || isBlank(vehicle.modele()) || vehicle.annee() == null) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Vehicule incomplet (marque, modele, annee) : compatibilite des pieces impossible");
		}

		BusinessProfileDto garage = profilesClient.findBusinessProfile(garageId);
		if (garage == null) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Garage introuvable dans profiles-professionals-service: " + garageId);
		}
		if (!"GARAGE".equalsIgnoreCase(garage.type())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Le profil " + garage.name() + " n'est pas un garage (type " + garage.type() + ")");
		}
		if (!"ACTIVE".equalsIgnoreCase(garage.status())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Garage " + garage.name() + " non actif (statut " + garage.status() + ")");
		}

		CompatiblePartsResponse compatible = sparePartsClient.compatibleParts(vehicle.marque(), vehicle.modele(),
				vehicle.annee());
		Set<Long> compatibleIds = compatible.itemsOrEmpty().stream().map(CompatiblePartDto::partId)
				.collect(Collectors.toSet());
		List<Long> incompatible = parts.stream().map(PartLine::partId).filter(id -> !compatibleIds.contains(id))
				.toList();
		if (!incompatible.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Pieces incompatibles avec " + vehicle.marque() + " " + vehicle.modele() + " "
							+ vehicle.annee() + ": " + incompatible);
		}

		PartAvailabilityResponse availability = sparePartsClient
				.availability(new PartAvailabilityRequest(parts.stream()
						.map(line -> new PartAvailabilityRequest.Item(line.partId(), line.quantity())).toList()));
		if (availability == null || !availability.allAvailable()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Stock insuffisant pour: " + unavailableDetails(availability));
		}

		BigDecimal labor = money(service.getBasePrice());
		BigDecimal partsTotal = money(availability.total());
		BigDecimal total = labor.add(partsTotal).setScale(2, RoundingMode.HALF_UP);
		String currency = currencyOf(service);

		RepairRequestStatus previous = entity.getStatus();
		entity.setGarageService(service);
		entity.setQuotedPrice(total);
		entity.setCurrency(currency);
		entity.setStatus(RepairRequestStatus.QUOTED);
		entity.setGarageComment("Devis complet: main d'oeuvre " + labor + " + pieces " + partsTotal + " = " + total
				+ " " + currency + " (garage " + garage.name() + " verifie actif)");
		RepairRequest saved = repairRequestRepository.save(entity);
		publisher.publishStatusChanged(saved, previous);

		log.info("F3 devis complet: demande {} -> {} {} (main d'oeuvre {}, pieces {})", saved.getId(), total,
				currency, labor, partsTotal);
		return new QuoteResponse(saved.getId(), saved.getStatus(), garageId, garage.name(), garage.status(), labor,
				partsTotal, total, currency, service.getEstimatedDurationMinutes(), vehicle.marque(),
				vehicle.modele(), vehicle.annee(), availability.lines() == null ? List.of() : availability.lines());
	}

	private RepairRequest findRequest(UUID id) {
		return repairRequestRepository.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
				"Demande de reparation introuvable: " + id));
	}

	private void requireEstimable(RepairRequest entity) {
		if (entity.getStatus() != RepairRequestStatus.SUBMITTED
				&& entity.getStatus() != RepairRequestStatus.QUOTED) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Demande au statut " + entity.getStatus() + ": un devis n'est possible que pour SUBMITTED ou QUOTED");
		}
	}

	private GarageService requireService(RepairRequest entity, UUID garageServiceId) {
		if (garageServiceId == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "garageServiceId est obligatoire");
		}
		GarageService service = garageServiceRepository.findById(garageServiceId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
						"Prestation inconnue: " + garageServiceId));
		if (!service.isActive()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Prestation inactive: " + service.getName());
		}
		if (entity.getGarageId() == null) {
			entity.setGarageId(service.getGarageId());
		} else if (service.getGarageId() != null && !service.getGarageId().equals(entity.getGarageId())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"La prestation appartient au garage " + service.getGarageId() + ", pas a " + entity.getGarageId());
		}
		return service;
	}

	private UUID requireGarageId(RepairRequest entity) {
		if (entity.getGarageId() == null) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"La demande n'a pas de garage associe : devis complet impossible");
		}
		return entity.getGarageId();
	}

	private VehicleContext resolveListingVehicle(RepairRequest entity) {
		if (entity.getVehicleListingId() == null) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Estimation impossible: la demande n'est pas liee a une annonce (vehicleListingId)");
		}
		ListingDto listing = vehicleSalesClient.findById(entity.getVehicleListingId());
		ListingDto.VehiculeDto vehicule = listing == null ? null : listing.vehicule();
		if (vehicule == null) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"L'annonce " + entity.getVehicleListingId() + " ne contient pas les caracteristiques du vehicule");
		}
		return new VehicleContext(vehicule.marque(), vehicule.modele(), vehicule.annee(), vehicule.kilometrage(),
				vehicule.carburant());
	}

	private VehicleContext resolveVehicle(RepairRequest entity) {
		if (entity.getVehicleListingId() != null) {
			return resolveListingVehicle(entity);
		}
		VehicleInfo vehicle = entity.getVehicle();
		if (vehicle == null) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Aucune information vehicule sur la demande");
		}
		return new VehicleContext(vehicle.getVehicleBrand(), vehicle.getVehicleModel(), vehicle.getVehicleYear(),
				vehicle.getMileageKm(), null);
	}

	private Estimation computeEstimate(GarageService service, VehicleContext vehicle, UrgencyLevel urgency) {
		BigDecimal base = money(service.getBasePrice());

		BigDecimal ageFactor = BigDecimal.ONE;
		if (vehicle.annee() != null) {
			int age = LocalDate.now().getYear() - vehicle.annee();
			if (age >= 10) {
				ageFactor = new BigDecimal("1.15");
			} else if (age >= 6) {
				ageFactor = new BigDecimal("1.08");
			}
		}

		BigDecimal mileageFactor = BigDecimal.ONE;
		if (vehicle.kilometrage() != null) {
			if (vehicle.kilometrage() > 200000) {
				mileageFactor = new BigDecimal("1.20");
			} else if (vehicle.kilometrage() > 120000) {
				mileageFactor = new BigDecimal("1.10");
			}
		}

		BigDecimal fuelFactor = BigDecimal.ONE;
		String fuel = vehicle.carburant() == null ? "" : vehicle.carburant().toUpperCase(Locale.ROOT);
		if ("ELECTRIQUE".equals(fuel) || "HYBRIDE".equals(fuel)) {
			fuelFactor = new BigDecimal("1.10");
		} else if ("DIESEL".equals(fuel)) {
			fuelFactor = new BigDecimal("1.05");
		}

		UrgencyLevel level = urgency == null ? UrgencyLevel.MEDIUM : urgency;
		BigDecimal urgencyFactor = switch (level) {
		case HIGH -> new BigDecimal("1.25");
		case LOW -> new BigDecimal("0.95");
		default -> BigDecimal.ONE;
		};

		BigDecimal total = base.multiply(ageFactor).multiply(mileageFactor).multiply(fuelFactor)
				.multiply(urgencyFactor).setScale(2, RoundingMode.HALF_UP);

		int baseDuration = service.getEstimatedDurationMinutes() == null ? 60
				: service.getEstimatedDurationMinutes();
		int duration = switch (level) {
		case HIGH -> (int) Math.round(baseDuration * 1.2);
		case LOW -> (int) Math.round(baseDuration * 0.9);
		default -> baseDuration;
		};

		String summary = "Devis auto: base " + base + " x age " + ageFactor + " x km " + mileageFactor
				+ " x carburant " + fuelFactor + " x urgence " + urgencyFactor + " = " + total + " "
				+ currencyOf(service) + " (duree ~" + duration + " min)";
		return new Estimation(base, ageFactor, mileageFactor, fuelFactor, urgencyFactor, total, duration, summary);
	}

	private String unavailableDetails(PartAvailabilityResponse availability) {
		if (availability == null || availability.lines() == null) {
			return "reponse de stock vide";
		}
		return availability.lines().stream().filter(line -> !line.available())
				.map(line -> "piece " + line.partId() + " (demande " + line.quantity() + ", stock "
						+ line.stock() + ")")
				.collect(Collectors.joining(", "));
	}

	private BigDecimal money(BigDecimal value) {
		return value == null ? BigDecimal.ZERO.setScale(2) : value.setScale(2, RoundingMode.HALF_UP);
	}

	private String currencyOf(GarageService service) {
		return service.getCurrency() == null || service.getCurrency().isBlank() ? "TND" : service.getCurrency();
	}

	private boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

	private record VehicleContext(String marque, String modele, Integer annee, Integer kilometrage, String carburant) {
	}

	private record Estimation(BigDecimal basePrice, BigDecimal ageFactor, BigDecimal mileageFactor,
			BigDecimal fuelFactor, BigDecimal urgencyFactor, BigDecimal total, int durationMinutes, String summary) {
	}

	public record PartLine(Long partId, Integer quantity) {
	}

	public record EstimateResponse(UUID repairRequestId, RepairRequestStatus status, UUID garageServiceId,
			String garageServiceName, BigDecimal basePrice, BigDecimal ageFactor, BigDecimal mileageFactor,
			BigDecimal fuelFactor, BigDecimal urgencyFactor, BigDecimal estimatedPrice, String currency,
			Integer estimatedDurationMinutes, String vehicleBrand, String vehicleModel, Integer vehicleYear,
			Integer mileageKm, String fuel, String explanation) {
	}

	public record QuoteResponse(UUID repairRequestId, RepairRequestStatus status, UUID garageId, String garageName,
			String garageStatus, BigDecimal laborPrice, BigDecimal partsTotal, BigDecimal totalPrice,
			String currency, Integer estimatedDurationMinutes, String vehicleBrand, String vehicleModel,
			Integer vehicleYear, List<PartAvailabilityResponse.Line> parts) {
	}

}
