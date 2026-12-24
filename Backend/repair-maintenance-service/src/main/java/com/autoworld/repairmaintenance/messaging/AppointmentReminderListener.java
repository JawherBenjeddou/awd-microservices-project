package com.autoworld.repairmaintenance.messaging;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import com.autoworld.repairmaintenance.domain.AppointmentStatus;
import com.autoworld.repairmaintenance.domain.MaintenanceAppointment;
import com.autoworld.repairmaintenance.messaging.events.AppointmentReminderEvent;
import com.autoworld.repairmaintenance.repository.MaintenanceAppointmentRepository;
import com.rabbitmq.client.LongString;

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
	public void onReminder(AppointmentReminderEvent event,
			@Header(name = RepairEventsPublisher.AUTH_HEADER, required = false) Object authorization) {
		// Un JWT depasse 255 caracteres : RabbitMQ le stocke en LongString, a convertir via getBytes().
		String bearer = bearerFrom(authorization);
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
		if (bearer != null) {
			// Jeton propage dans l'en-tete AMQP au moment de la planification (tracabilite de l'appelant).
			log.info("Rappel {} : jeton utilisateur propage (sub={})", appointment.getId(),
					tokenSubject(bearer));
		}
		if (appointment.getStatus() != AppointmentStatus.CONFIRMED) {
			log.info("Rappel annule: rendez-vous {} au statut {}", appointment.getId(), appointment.getStatus());
			return;
		}
		log.warn("RAPPEL: rendez-vous {} prevu le {} pour le client {} chez le garage {}", appointment.getId(),
				appointment.getScheduledAt(), appointment.getCustomerId(), appointment.getGarageId());
		publisher.publishReminder(appointment, event.eventId(), bearer);
	}

	/** Claim sub du JWT (lecture informative, sans revalidation : le jeton a pu expirer pendant le delai). */
	private String bearerFrom(Object authorization) {
		if (authorization == null) {
			return null;
		}
		if (authorization instanceof org.springframework.amqp.core.Message amqpMessage) {
			return bearerFrom(amqpMessage.getMessageProperties().getHeader(RepairEventsPublisher.AUTH_HEADER));
		}
		if (authorization instanceof LongString longString) {
			return new String(longString.getBytes(), StandardCharsets.UTF_8);
		}
		if (authorization instanceof byte[] bytes) {
			return new String(bytes, StandardCharsets.UTF_8);
		}
		return authorization.toString();
	}

	private String tokenSubject(String authorization) {
		try {
			String[] parts = authorization.replaceFirst("^Bearer\\s+", "").split("\\.");
			String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
			Matcher matcher = Pattern.compile("\"sub\"\\s*:\\s*\"([^\"]+)\"").matcher(payload);
			return matcher.find() ? matcher.group(1) : null;
		} catch (RuntimeException ex) {
			return null;
		}
	}

}
