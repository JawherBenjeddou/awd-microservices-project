package com.autoworld.repairmaintenance.messaging;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.autoworld.repairmaintenance.domain.AppointmentStatus;
import com.autoworld.repairmaintenance.domain.MaintenanceAppointment;
import com.autoworld.repairmaintenance.messaging.events.AppointmentReminderEvent;
import com.autoworld.repairmaintenance.repository.MaintenanceAppointmentRepository;

/**
 * Atelier 4 - A3 : consomme le rappel differe (TTL + DLX) et reverifie l'etat courant
 * du rendez-vous avant de notifier, ce qui rend l'annulation sure meme si le message est deja parti.
 */
@Component
public class AppointmentReminderListener {

	private static final Logger log = LoggerFactory.getLogger(AppointmentReminderListener.class);

	private final MaintenanceAppointmentRepository appointmentRepository;

	private final RepairEventsPublisher publisher;

	public AppointmentReminderListener(MaintenanceAppointmentRepository appointmentRepository,
			RepairEventsPublisher publisher) {
		this.appointmentRepository = appointmentRepository;
		this.publisher = publisher;
	}

	@RabbitListener(queues = RabbitConfig.REMINDER_QUEUE)
	public void onReminder(AppointmentReminderEvent event) {
        if (event == null || event.appointmentId() == null) {
			log.warn("Rappel ignore: evenement obsolete sans appointmentId");
			return;
		}
		Optional<MaintenanceAppointment> found = appointmentRepository.findById(event.appointmentId());
		if (found.isEmpty()) {
			log.warn("Rappel ignore: rendez-vous {} introuvable", event.appointmentId());
			return;
		}
		MaintenanceAppointment appointment = found.get();
		if (appointment.getStatus() != AppointmentStatus.CONFIRMED) {
			log.info("Rappel annule: rendez-vous {} au statut {}", appointment.getId(), appointment.getStatus());
			return;
		}
		log.warn("RAPPEL: rendez-vous {} prevu le {} pour le client {} chez le garage {}", appointment.getId(),
				appointment.getScheduledAt(), appointment.getCustomerId(), appointment.getGarageId());
		publisher.publishReminder(appointment, event.eventId(), String.valueOf(appointment.getCustomerId()));
    }
}
