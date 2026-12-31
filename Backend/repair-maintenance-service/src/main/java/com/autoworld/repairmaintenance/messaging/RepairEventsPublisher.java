package com.autoworld.repairmaintenance.messaging;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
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
			// An already due reminder must not wait behind a later appointment in the TTL queue.
			if (ttl == 0) {
				rabbitTemplate.convertAndSend(RabbitConfig.DLX_EXCHANGE, RabbitConfig.REMINDER_ROUTING_KEY, event);
				return;
			}
			rabbitTemplate.convertAndSend(RabbitConfig.DELAY_EXCHANGE, RabbitConfig.REMINDER_ROUTING_KEY, event,
					message -> {
						message.getMessageProperties().setExpiration(Long.toString(ttl));

						return message;
					});
			log.info("Rappel planifie pour le rendez-vous {} dans {} s (delai {} min)", appointment.getId(),
					ttl / 1000, reminderLeadMinutes);
		} catch (AmqpException ex) {
			log.error("Planification du rappel impossible pour le rendez-vous {}: {}", appointment.getId(),
					ex.getMessage());
		}
	}


	public void publishReminder(MaintenanceAppointment appointment, UUID eventId, String actor) {
		AppointmentReminderEvent event = new AppointmentReminderEvent(eventId, appointment.getId(),
				appointment.getCustomerId(), appointment.getGarageId(), appointment.getScheduledAt(), Instant.now());
		send(RabbitConfig.REPAIR_EXCHANGE, RabbitConfig.APPOINTMENT_REMINDER_KEY, event, actor);
	}

	private void send(String exchange, String routingKey, Object payload) {
		var auth = SecurityContextHolder.getContext().getAuthentication();
        String actor = auth == null ? "system" : auth.getName();
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override public void afterCommit() { send(exchange, routingKey, payload, actor); }
                    });
        } else {
            send(exchange, routingKey, payload, actor);
        }
	}

	private void send(String exchange, String routingKey, Object payload, String actor) {
		try {
			rabbitTemplate.convertAndSend(exchange, routingKey, payload, message -> {
				if (actor != null) message.getMessageProperties().setHeader("actor", actor);
                return message;
			});
			log.info("Evenement publie: exchange={} routingKey={} payload={}", exchange, routingKey, payload);
		} catch (AmqpException ex) {
			log.error("Publication RabbitMQ impossible (exchange={}, routingKey={}): {}", exchange, routingKey,
					ex.getMessage());
		}
	}
}
