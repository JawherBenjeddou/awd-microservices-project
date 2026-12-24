package com.autoworld.repairmaintenance.messaging;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import com.autoworld.repairmaintenance.domain.MaintenanceAppointment;
import com.autoworld.repairmaintenance.domain.RepairRequest;
import com.autoworld.repairmaintenance.domain.RepairRequestStatus;
import com.autoworld.repairmaintenance.messaging.events.AppointmentCancelledEvent;
import com.autoworld.repairmaintenance.messaging.events.AppointmentReminderEvent;
import com.autoworld.repairmaintenance.messaging.events.RepairStatusChangedEvent;

/**
 * Atelier 4 - publication des evenements metier MS3 (A2, A3).
 * Une indisponibilite RabbitMQ ne doit pas faire echouer la requete HTTP :
 * l'echec est journalise, le traitement metier reste valide.
 */
@Component
public class RepairEventsPublisher {

	private static final Logger log = LoggerFactory.getLogger(RepairEventsPublisher.class);

	public static final String AUTH_HEADER = "Authorization";

	private final RabbitTemplate rabbitTemplate;

	private final long reminderLeadMinutes;

	public RepairEventsPublisher(RabbitTemplate rabbitTemplate,
			@Value("${ms3.reminder.lead-minutes:1440}") long reminderLeadMinutes) {
		this.rabbitTemplate = rabbitTemplate;
		this.reminderLeadMinutes = reminderLeadMinutes;
	}

	public void publishStatusChanged(RepairRequest request, RepairRequestStatus previousStatus) {
		if (previousStatus == request.getStatus()) {
			return;
		}
		RepairStatusChangedEvent event = new RepairStatusChangedEvent(UUID.randomUUID(), request.getId(),
				request.getCustomerId(), request.getGarageId(),
				previousStatus == null ? null : previousStatus.name(), request.getStatus().name(),
				request.getQuotedPrice(), request.getCurrency(), Instant.now());
		send(RabbitConfig.REPAIR_EXCHANGE, RabbitConfig.STATUS_CHANGED_KEY, event);
	}

	public void publishAppointmentCancelled(MaintenanceAppointment appointment) {
		AppointmentCancelledEvent event = new AppointmentCancelledEvent(UUID.randomUUID(), appointment.getId(),
				appointment.getCustomerId(), appointment.getGarageId(), appointment.getScheduledAt(), Instant.now());
		send(RabbitConfig.REPAIR_EXCHANGE, RabbitConfig.APPOINTMENT_CANCELLED_KEY, event);
	}

	/** Planifie le rappel via une file TTL : le message migre vers la file de rappels a echeance. */
	public void scheduleReminder(MaintenanceAppointment appointment) {
		Instant scheduled = appointment.getScheduledAt().atZone(ZoneId.systemDefault()).toInstant();
		long delayMs = Duration.between(Instant.now(), scheduled).toMillis()
				- Duration.ofMinutes(reminderLeadMinutes).toMillis();
		delayMs = Math.max(delayMs, 0);
		AppointmentReminderEvent event = new AppointmentReminderEvent(UUID.randomUUID(), appointment.getId(),
				appointment.getCustomerId(), appointment.getGarageId(), appointment.getScheduledAt(), Instant.now());
		long ttl = delayMs;
		try {
			rabbitTemplate.convertAndSend(RabbitConfig.DELAY_EXCHANGE, RabbitConfig.REMINDER_ROUTING_KEY, event,
					message -> {
						message.getMessageProperties().setExpiration(Long.toString(ttl));
						addBearerToken(message);
						return message;
					});
			log.info("Rappel planifie pour le rendez-vous {} dans {} s (delai {} min)", appointment.getId(),
					ttl / 1000, reminderLeadMinutes);
		} catch (AmqpException ex) {
			log.error("Planification du rappel impossible pour le rendez-vous {}: {}", appointment.getId(),
					ex.getMessage());
		}
	}

	/** Le rappel est un traitement differe sans SecurityContext : on reutilise le jeton recu dans l'en-tete AMQP. */
	public void publishReminder(MaintenanceAppointment appointment, UUID eventId, String authorization) {
		AppointmentReminderEvent event = new AppointmentReminderEvent(eventId, appointment.getId(),
				appointment.getCustomerId(), appointment.getGarageId(), appointment.getScheduledAt(), Instant.now());
		send(RabbitConfig.REPAIR_EXCHANGE, RabbitConfig.APPOINTMENT_REMINDER_KEY, event, authorization);
	}

	private void send(String exchange, String routingKey, Object payload) {
		send(exchange, routingKey, payload, null);
	}

	private void send(String exchange, String routingKey, Object payload, String authorization) {
		try {
			rabbitTemplate.convertAndSend(exchange, routingKey, payload, message -> {
				if (authorization != null) {
					message.getMessageProperties().setHeader(AUTH_HEADER, authorization);
				} else {
					addBearerToken(message);
				}
				return message;
			});
			log.info("Evenement publie: exchange={} routingKey={} payload={}", exchange, routingKey, payload);
		} catch (AmqpException ex) {
			log.error("Publication RabbitMQ impossible (exchange={}, routingKey={}): {}", exchange, routingKey,
					ex.getMessage());
		}
	}

	/** Atelier 5 : propage le jeton Bearer de l'utilisateur courant dans les en-tetes AMQP. */
	private void addBearerToken(Message message) {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth instanceof JwtAuthenticationToken jwtAuth) {
			message.getMessageProperties().setHeader(AUTH_HEADER,
					"Bearer " + jwtAuth.getToken().getTokenValue());
		}
	}

}
