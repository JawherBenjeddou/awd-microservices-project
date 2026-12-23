package com.autoworld.professional.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.autoworld.professional.service.IncidentService;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
@ConditionalOnProperty(name = "autoworld.messaging.enabled", havingValue = "true", matchIfMissing = true)
public class DamageReportedListener {

	private static final Logger LOGGER = LoggerFactory.getLogger(DamageReportedListener.class);

	private final ObjectMapper objectMapper;
	private final IncidentService incidentService;

	public DamageReportedListener(ObjectMapper objectMapper, IncidentService incidentService) {
		this.objectMapper = objectMapper;
		this.incidentService = incidentService;
	}

	@RabbitListener(queues = "${autoworld.messaging.queues.damage-reported}")
	public void onMessage(Message message) {
		DamageReportedEvent event;
		try {
			event = objectMapper.readValue(message.getBody(), DamageReportedEvent.class);
		}
		catch (JacksonException exception) {
			LOGGER.error("[ASYNC] Message damage.reported illisible, envoye vers la DLQ", exception);
			throw new AmqpRejectAndDontRequeueException("JSON invalide", exception);
		}
		if (event.agenceId() == null || event.reservationId() == null) {
			LOGGER.error("[ASYNC] damage.reported incomplet, envoye vers la DLQ : {}", event);
			throw new AmqpRejectAndDontRequeueException("agenceId et reservationId sont obligatoires");
		}
		LOGGER.info("[ASYNC] damage.reported recu de MS2 : {}", event);
		incidentService.enregistrer(event);
	}
}
