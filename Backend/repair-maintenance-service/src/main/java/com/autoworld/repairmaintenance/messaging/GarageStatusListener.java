package com.autoworld.repairmaintenance.messaging;

import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.autoworld.repairmaintenance.domain.AppointmentStatus;
import com.autoworld.repairmaintenance.domain.GarageService;
import com.autoworld.repairmaintenance.domain.MaintenanceAppointment;
import com.autoworld.repairmaintenance.domain.ProcessedEvent;
import com.autoworld.repairmaintenance.domain.RepairRequest;
import com.autoworld.repairmaintenance.domain.RepairRequestStatus;
import com.autoworld.repairmaintenance.messaging.events.GarageStatusChangedEvent;
import com.autoworld.repairmaintenance.repository.GarageServiceRepository;
import com.autoworld.repairmaintenance.repository.MaintenanceAppointmentRepository;
import com.autoworld.repairmaintenance.repository.ProcessedEventRepository;
import com.autoworld.repairmaintenance.repository.RepairRequestRepository;

/**
 * Atelier 4 - A1 : la suspension d'un garage dans MS5 declenche un traitement en cascade
 * dans MS3 (rejet des demandes ouvertes, annulation des rendez-vous, desactivation des
 * prestations). Traitement idempotent grace a la table processed_event.
 */
@Component
public class GarageStatusListener {

	private static final Logger log = LoggerFactory.getLogger(GarageStatusListener.class);

	private final RepairRequestRepository repairRequestRepository;

	private final GarageServiceRepository garageServiceRepository;

	private final MaintenanceAppointmentRepository appointmentRepository;

	private final ProcessedEventRepository processedEventRepository;

	private final RepairEventsPublisher publisher;

	public GarageStatusListener(RepairRequestRepository repairRequestRepository,
			GarageServiceRepository garageServiceRepository,
			MaintenanceAppointmentRepository appointmentRepository,
			ProcessedEventRepository processedEventRepository, RepairEventsPublisher publisher) {
		this.repairRequestRepository = repairRequestRepository;
		this.garageServiceRepository = garageServiceRepository;
		this.appointmentRepository = appointmentRepository;
		this.processedEventRepository = processedEventRepository;
		this.publisher = publisher;
	}

	@RabbitListener(queues = RabbitConfig.GARAGE_STATUS_QUEUE)
	@Transactional
	public void onBusinessStatusChanged(GarageStatusChangedEvent event) {
		if (event.eventId() == null || event.businessId() == null) {
			log.warn("Evenement BusinessStatusChanged incomplet ignore: {}", event);
			return;
		}
		if (processedEventRepository.existsById(event.eventId())) {
			log.info("Evenement {} deja traite (idempotence), ignore", event.eventId());
			return;
		}
		if (!"GARAGE".equalsIgnoreCase(event.businessType())) {
			log.info("Evenement {} ignore: type {} non gere par MS3", event.eventId(), event.businessType());
			processedEventRepository.save(new ProcessedEvent(event.eventId(), "BusinessStatusChanged:type"));
			return;
		}
		if ("SUSPENDED".equalsIgnoreCase(event.status())) {
			suspendGarage(event.businessId());
		} else if ("ACTIVE".equalsIgnoreCase(event.status())) {
			reactivateGarage(event.businessId());
		} else {
			log.info("Evenement {} ignore: statut {} inconnu", event.eventId(), event.status());
		}
		processedEventRepository.save(new ProcessedEvent(event.eventId(), "BusinessStatusChanged"));
	}

	private void suspendGarage(UUID garageId) {
		List<RepairRequest> openRequests = repairRequestRepository.findByGarageIdAndStatusIn(garageId,
				List.of(RepairRequestStatus.SUBMITTED, RepairRequestStatus.QUOTED));
		for (RepairRequest request : openRequests) {
			RepairRequestStatus previous = request.getStatus();
			request.setStatus(RepairRequestStatus.REJECTED);
			request.setGarageComment(appendComment(request.getGarageComment(),
					"Annulation automatique: garage suspendu (MS5)"));
			repairRequestRepository.save(request);
			publisher.publishStatusChanged(request, previous);
		}

		List<MaintenanceAppointment> appointments = appointmentRepository.findByGarageIdAndStatusIn(garageId,
				List.of(AppointmentStatus.REQUESTED, AppointmentStatus.CONFIRMED));
		for (MaintenanceAppointment appointment : appointments) {
			appointment.setStatus(AppointmentStatus.CANCELLED);
			appointmentRepository.save(appointment);
			publisher.publishAppointmentCancelled(appointment);
		}

		List<GarageService> services = garageServiceRepository.findByGarageId(garageId);
		for (GarageService service : services) {
			service.setActive(false);
			garageServiceRepository.save(service);
		}

		log.warn("Garage {} suspendu: {} demandes rejetees, {} rendez-vous annules, {} prestations desactivees",
				garageId, openRequests.size(), appointments.size(), services.size());
	}

	private void reactivateGarage(UUID garageId) {
		List<GarageService> services = garageServiceRepository.findByGarageId(garageId);
		for (GarageService service : services) {
			service.setActive(true);
			garageServiceRepository.save(service);
		}
		log.info("Garage {} reactive: {} prestations reactivent", garageId, services.size());
	}

	private String appendComment(String current, String addition) {
		String base = current == null || current.isBlank() ? "" : current + " | ";
		String value = base + addition;
		return value.length() > 480 ? value.substring(0, 480) : value;
	}

}
