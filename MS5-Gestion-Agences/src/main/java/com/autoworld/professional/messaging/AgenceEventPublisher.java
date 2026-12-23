package com.autoworld.professional.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@ConditionalOnProperty(name = "autoworld.messaging.enabled", havingValue = "true", matchIfMissing = true)
public class AgenceEventPublisher {

	private static final Logger LOGGER = LoggerFactory.getLogger(AgenceEventPublisher.class);

	private final RabbitTemplate rabbitTemplate;
	private final String exchange;

	public AgenceEventPublisher(RabbitTemplate rabbitTemplate,
			@Value("${autoworld.messaging.exchange}") String exchange) {
		this.rabbitTemplate = rabbitTemplate;
		this.exchange = exchange;
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
	public void publier(AgenceDomainEvent event) {
		try {
			rabbitTemplate.convertAndSend(exchange, event.routingKey(), event.payload());
			LOGGER.info("[ASYNC] Evenement publie : {} -> {}", event.routingKey(), event.payload());
		}
		catch (AmqpException exception) {
			LOGGER.error("[ASYNC] Publication impossible de {} ({}). Donnee enregistree, evenement perdu.",
					event.routingKey(), event.payload(), exception);
		}
	}
}
