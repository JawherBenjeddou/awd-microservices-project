package com.autoworld.repairmaintenance.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.transaction.annotation.Transactional;
import com.autoworld.repairmaintenance.domain.RepairRequestStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.autoworld.repairmaintenance.domain.AppointmentStatus;
import com.autoworld.repairmaintenance.domain.GarageService;
import com.autoworld.repairmaintenance.domain.MaintenanceAppointment;
import com.autoworld.repairmaintenance.domain.RepairRequest;
import com.autoworld.repairmaintenance.domain.VehicleInfo;
import com.autoworld.repairmaintenance.integration.interaction.GarageRatingDto;
import com.autoworld.repairmaintenance.integration.interaction.InteractionClient;
import com.autoworld.repairmaintenance.integration.profiles.BusinessProfileDto;
import com.autoworld.repairmaintenance.integration.profiles.ProfilesClient;
import com.autoworld.repairmaintenance.messaging.RepairEventsPublisher;
import com.autoworld.repairmaintenance.integration.VehicleSalesClient;
import com.autoworld.repairmaintenance.repository.GarageServiceRepository;
import com.autoworld.repairmaintenance.repository.MaintenanceAppointmentRepository;
import com.autoworld.repairmaintenance.repository.RepairRequestRepository;

/**
 * Atelier 4 - F4 : prise de rendez-vous avec un garage verifie (MS5) et de reputation
 * suffisante (MS6 avis). Le rappel asynchrone (A3) est planifie a la confirmation.
 */
@Service
public class AppointmentService {

	private static final Logger log = LoggerFactory.getLogger(AppointmentService.class);

	private static final BigDecimal MIN_ACCEPTABLE_RATING = new BigDecimal("3.5");

	private static final long MIN_REVIEWS_FOR_RATING = 3;

	private final MaintenanceAppointmentRepository appointmentRepository;

	private final GarageServiceRepository garageServiceRepository;

	private final RepairRequestRepository repairRequestRepository;

	private final ProfilesClient profilesClient;

	private final InteractionClient interactionClient;

	private final RepairEventsPublisher publisher;
    private final VehicleSalesClient sales;

	public AppointmentService(MaintenanceAppointmentRepository appointmentRepository,
			GarageServiceRepository garageServiceRepository, RepairRequestRepository repairRequestRepository,
			ProfilesClient profilesClient, InteractionClient interactionClient, RepairEventsPublisher publisher,
            VehicleSalesClient sales) {
        this.sales = sales;
		this.appointmentRepository = appointmentRepository;
		this.garageServiceRepository = garageServiceRepository;
		this.repairRequestRepository = repairRequestRepository;
		this.profilesClient = profilesClient;
		this.interactionClient = interactionClient;
		this.publisher = publisher;
	}

	public List<AppointmentResponse> list() {
		return appointmentRepository.findAll().stream()
                .filter(a -> CurrentUser.professional() || CurrentUser.id().equals(a.getCustomerId()))
				.sorted((a, b) -> b.getScheduledAt().compareTo(a.getScheduledAt()))
				.map(appointment -> AppointmentResponse.from(appointment, null, null))
				.toList();
	}

	public AppointmentResponse get(UUID id) {
		MaintenanceAppointment appointment = find(id);
        CurrentUser.check(appointment.getCustomerId());
        return AppointmentResponse.from(appointment, null, null);
	}

	private boolean overlaps(UUID garage, LocalDateTime start, int minutes) {
        return appointmentRepository.findByGarageIdAndStatusIn(garage, List.of(AppointmentStatus.CONFIRMED,
                AppointmentStatus.IN_PROGRESS, AppointmentStatus.REQUESTED)).stream()
                .anyMatch(a -> start.isBefore(a.getScheduledAt().plusMinutes(a.getDurationMinutes()))
                        && a.getScheduledAt().isBefore(start.plusMinutes(minutes)));
    }

    public List<LocalDateTime> slots(UUID garage, UUID serviceId, LocalDate date) {
        GarageService service = garageServiceRepository.findById(serviceId)
                .filter(s -> garage.equals(s.getGarageId()) && s.isActive())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        int duration = service.getEstimatedDurationMinutes();
        return java.util.stream.IntStream.range(0, 18).mapToObj(n -> date.atTime(8, 0).plusMinutes(30L * n))
                .filter(time -> time.isAfter(LocalDateTime.now()) && !time.plusMinutes(duration).isAfter(date.atTime(17, 0)))
                .filter(time -> !overlaps(garage, time, duration)).toList();
    }

    @Transactional
    public AppointmentResponse create(AppointmentRequest request) {
		if (request.notes() != null && request.notes().length() > 500)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Motif trop long");
        if (request.garageId() == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "garageId est obligatoire");
		}
		if (request.scheduledAt() == null || !request.scheduledAt().isAfter(LocalDateTime.now())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"scheduledAt doit etre une date future");
		}
		if (request.garageServiceId() == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "garageServiceId est obligatoire");
		}

		GarageService service = garageServiceRepository.findById(request.garageServiceId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
						"Prestation inconnue: " + request.garageServiceId()));
		if (service.getGarageId() != null && !service.getGarageId().equals(request.garageId())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"La prestation appartient au garage " + service.getGarageId());
		}
		if (!service.isActive()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Prestation inactive: " + service.getName());
		}

		BusinessProfileDto garage = profilesClient.findBusinessProfile(request.garageId());
		if (garage == null) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Garage introuvable dans profiles-professionals-service: " + request.garageId());
		}
		if (!"GARAGE".equalsIgnoreCase(garage.type())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Le profil " + garage.name() + " n'est pas un garage (type " + garage.type() + ")");
		}
		if (!garage.verified() || !"ACTIVE".equalsIgnoreCase(garage.status())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Garage " + garage.name() + " non actif (statut " + garage.status() + ")");
		}

		GarageRatingDto rating = interactionClient.garageRating(request.garageId());
		boolean lowRating = rating != null && rating.count() >= MIN_REVIEWS_FOR_RATING
				&& rating.averageRating() != null
				&& rating.averageRating().compareTo(MIN_ACCEPTABLE_RATING) < 0;
		if (lowRating && !Boolean.TRUE.equals(request.confirmLowRating())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Reputation faible: " + rating.averageRating() + "/5 sur " + rating.count()
							+ " avis. Renvoyer avec confirmLowRating=true pour confirmer malgre tout.");
		}

		RepairRequest repairRequest = null;
		if (request.repairRequestId() != null) {
			repairRequest = repairRequestRepository.lockRequest(request.repairRequestId())
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
							"Demande de reparation introuvable: " + request.repairRequestId()));
			if (repairRequest.getGarageId() != null && !repairRequest.getGarageId().equals(request.garageId())) {
				throw new ResponseStatusException(HttpStatus.CONFLICT,
						"La demande de reparation appartient au garage " + repairRequest.getGarageId());
			}
		}

		// All replicas lock the same garage rows in a stable order before checking overlaps.
        garageServiceRepository.lockGarage(request.garageId());
        if (overlaps(request.garageId(), request.scheduledAt(), service.getEstimatedDurationMinutes())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Créneau déjà réservé");
        }
        if (repairRequest != null) {
            if (!CurrentUser.id().equals(repairRequest.getCustomerId()))
                throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            if (repairRequest.getStatus() != RepairRequestStatus.SUBMITTED &&
                    repairRequest.getStatus() != RepairRequestStatus.QUOTED)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Demande non disponible");
            if (repairRequest.getGarageService() != null && !service.getId().equals(repairRequest.getGarageService().getId()))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Prestation différente");
            if (appointmentRepository.existsByRepairRequestIdAndStatusNot(repairRequest.getId(), AppointmentStatus.CANCELLED))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Demande déjà planifiée");
        } else if (request.vehicleListingId() != null) {
            // Persist the request and the slot together so a conflict leaves no orphan request.
            var vehicle = sales.findById(request.vehicleListingId()).vehicule();
            repairRequest = new RepairRequest();
            repairRequest.setGarageId(request.garageId());
            repairRequest.setCustomerId(CurrentUser.id());
            repairRequest.setGarageService(service);
            repairRequest.setVehicleListingId(request.vehicleListingId());
            repairRequest.setProblemDescription(request.notes() == null || request.notes().isBlank()
                    ? service.getName() : request.notes());
            repairRequest.setVehicle(toVehicle(new VehicleRequest(vehicle.marque(), vehicle.modele(),
                    vehicle.annee(), vehicle.immatriculation(), vehicle.kilometrage()), null));
            repairRequestRepository.save(repairRequest);
        }
        MaintenanceAppointment appointment = new MaintenanceAppointment();
		appointment.setCustomerId(CurrentUser.id());
		appointment.setGarageId(request.garageId());
		appointment.setScheduledAt(request.scheduledAt());
		appointment.setDurationMinutes(
				service.getEstimatedDurationMinutes() == null ? 60 : service.getEstimatedDurationMinutes());
		appointment.setStatus(AppointmentStatus.CONFIRMED);
		appointment.setNotes(request.notes());
		appointment.setGarageService(service);
		appointment.setRepairRequest(repairRequest);
		appointment.setVehicle(toVehicle(request.vehicle(), repairRequest));
		MaintenanceAppointment saved = appointmentRepository.save(appointment);
		org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                    @Override public void afterCommit() { publisher.scheduleReminder(saved); }
                });

		log.info("F4 rendez-vous {} confirme pour le garage {} le {} (note {} / {} avis)", saved.getId(),
				request.garageId(), saved.getScheduledAt(), rating == null ? null : rating.averageRating(),
				rating == null ? null : rating.count());
		return AppointmentResponse.from(saved, garage, rating);
	}

	@Transactional
    public AppointmentResponse cancel(UUID id) {
        MaintenanceAppointment appointment = appointmentRepository.lockAppointment(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        CurrentUser.check(appointment.getCustomerId());
        if (appointment.getStatus() == AppointmentStatus.IN_PROGRESS)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Travaux en cours");
		if (appointment.getStatus() == AppointmentStatus.CANCELLED
				|| appointment.getStatus() == AppointmentStatus.COMPLETED
				|| appointment.getStatus() == AppointmentStatus.NO_SHOW) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					"Rendez-vous au statut " + appointment.getStatus() + ": annulation impossible");
		}
		appointment.setStatus(AppointmentStatus.CANCELLED);
        var request = appointment.getRepairRequest();
        if (request != null && request.getStatus() != RepairRequestStatus.REJECTED) {
            var previous = request.getStatus();
            request.setStatus(RepairRequestStatus.CANCELLED);
            publisher.publishStatusChanged(request, previous);
        }
		MaintenanceAppointment saved = appointmentRepository.save(appointment);
		publisher.publishAppointmentCancelled(saved);
		log.info("Rendez-vous {} annule", saved.getId());
		return AppointmentResponse.from(saved, null, null);
	}

	@Transactional
    public AppointmentResponse advance(UUID id, AppointmentStatus next, String work, Integer mileage) {
        MaintenanceAppointment appointment = appointmentRepository.lockAppointment(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        boolean start = next == AppointmentStatus.IN_PROGRESS && appointment.getStatus() == AppointmentStatus.CONFIRMED;
        boolean finish = next == AppointmentStatus.COMPLETED && appointment.getStatus() == AppointmentStatus.IN_PROGRESS;
        if (!start && !finish) throw new ResponseStatusException(HttpStatus.CONFLICT, "Transition impossible");
        RepairRequest repair = appointment.getRepairRequest();
        if (repair == null || (start && repair.getStatus() != RepairRequestStatus.ACCEPTED)
                || (finish && repair.getStatus() != RepairRequestStatus.IN_PROGRESS))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Vérifiez le devis et la demande associée");
        if (finish) {
            if (work == null || work.isBlank() || work.length() > 500 || mileage == null || mileage < 0)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Travaux et kilométrage requis");
            repair.setGarageComment(work);
            if (repair.getVehicle() != null) repair.getVehicle().setMileageKm(mileage);
            appointment.setNotes(work);
            if (appointment.getVehicle() != null) appointment.getVehicle().setMileageKm(mileage);
        }
        var previous = repair.getStatus();
        repair.setStatus(start ? RepairRequestStatus.IN_PROGRESS : RepairRequestStatus.COMPLETED);
        appointment.setStatus(next);
        publisher.publishStatusChanged(repair, previous);
        return AppointmentResponse.from(appointment, null, null);
    }

    private MaintenanceAppointment find(UUID id) {
		return appointmentRepository.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
				"Rendez-vous introuvable: " + id));
	}

	private VehicleInfo toVehicle(VehicleRequest request, RepairRequest repairRequest) {
		VehicleInfo vehicle = new VehicleInfo();
		if (request != null) {
			vehicle.setVehicleBrand(request.vehicleBrand());
			vehicle.setVehicleModel(request.vehicleModel());
			vehicle.setVehicleYear(request.vehicleYear());
			vehicle.setLicensePlate(request.licensePlate());
			vehicle.setMileageKm(request.mileageKm());
			return vehicle;
		}
		if (repairRequest != null && repairRequest.getVehicle() != null) {
			VehicleInfo source = repairRequest.getVehicle();
			vehicle.setVehicleBrand(source.getVehicleBrand());
			vehicle.setVehicleModel(source.getVehicleModel());
			vehicle.setVehicleYear(source.getVehicleYear());
			vehicle.setLicensePlate(source.getLicensePlate());
			vehicle.setMileageKm(source.getMileageKm());
		}
		return vehicle;
	}

	public record VehicleRequest(String vehicleBrand, String vehicleModel, Integer vehicleYear, String licensePlate,
			Integer mileageKm) {
	}

	public record AppointmentRequest(UUID customerId, UUID garageId, UUID garageServiceId, UUID repairRequestId,
			LocalDateTime scheduledAt, String notes, Boolean confirmLowRating, VehicleRequest vehicle, Long vehicleListingId) {
	}

	public record AppointmentResponse(UUID id, UUID customerId, UUID garageId, String garageName,
			String garageStatus, BigDecimal garageAverageRating, Long garageReviewCount, UUID garageServiceId,
			String garageServiceName, UUID repairRequestId, LocalDateTime scheduledAt, Integer durationMinutes,
			AppointmentStatus status, String notes, String vehicleBrand, String vehicleModel, Integer vehicleYear,
			String licensePlate, Integer mileageKm, Instant createdAt, Instant updatedAt) {

		static AppointmentResponse from(MaintenanceAppointment entity, BusinessProfileDto garage,
				GarageRatingDto rating) {
			VehicleInfo vehicle = entity.getVehicle();
			return new AppointmentResponse(entity.getId(), entity.getCustomerId(), entity.getGarageId(),
					garage == null ? null : garage.name(), garage == null ? null : garage.status(),
					rating == null ? null : rating.averageRating(), rating == null ? null : rating.count(),
					entity.getGarageService() == null ? null : entity.getGarageService().getId(),
					entity.getGarageService() == null ? null : entity.getGarageService().getName(),
					entity.getRepairRequest() == null ? null : entity.getRepairRequest().getId(),
					entity.getScheduledAt(), entity.getDurationMinutes(), entity.getStatus(), entity.getNotes(),
					vehicle == null ? null : vehicle.getVehicleBrand(),
					vehicle == null ? null : vehicle.getVehicleModel(),
					vehicle == null ? null : vehicle.getVehicleYear(),
					vehicle == null ? null : vehicle.getLicensePlate(),
					vehicle == null ? null : vehicle.getMileageKm(), entity.getCreatedAt(), entity.getUpdatedAt());
		}
	}

}
