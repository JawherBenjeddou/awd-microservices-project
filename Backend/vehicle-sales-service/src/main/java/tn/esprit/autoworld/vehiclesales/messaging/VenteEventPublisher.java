package tn.esprit.autoworld.vehiclesales.messaging;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tn.esprit.autoworld.vehiclesales.messaging.event.VenteEvent;

/**
 * Publishes the sale events to RabbitMQ.
 *
 * The services only raise a Spring event; this listener sends it once the database transaction
 * has committed. An event is therefore never published for a change that was rolled back. If
 * RabbitMQ is down the change stays saved and the failure is logged: the HTTP request does not
 * fail because a notification could not be sent.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class VenteEventPublisher {

	private final RabbitTemplate rabbitTemplate;

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
	public void publier(VenteEvent evenement) {
		try {
			rabbitTemplate.convertAndSend(RabbitMQConfig.EXCHANGE_VENTE, evenement.routingKey(), evenement);
			log.info("[RabbitMQ] Evenement publie sur {} avec la cle {} : {}", RabbitMQConfig.EXCHANGE_VENTE,
					evenement.routingKey(), evenement);
		}
		catch (AmqpException ex) {
			log.error("[RabbitMQ] Publication impossible de l'evenement {} ({}) : {}", evenement.routingKey(),
					evenement.evenementId(), ex.getMessage());
		}
	}
}
