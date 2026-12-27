package com.autoworld.vehiclerental.messaging;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "autoworld.messaging.enabled", havingValue = "true", matchIfMissing = true)
public class RabbitDamageReportedPublisher implements DamageReportedPublisher {

	private final RabbitTemplate rabbitTemplate;
	private final String exchange;
	private final String routingKey;

	public RabbitDamageReportedPublisher(RabbitTemplate rabbitTemplate,
			@Value("${" + MessagingConstants.EXCHANGE_PROPERTY + "}") String exchange,
			@Value("${" + MessagingConstants.DAMAGE_ROUTING_PROPERTY + "}") String routingKey) {
		this.rabbitTemplate = rabbitTemplate;
		this.exchange = exchange;
		this.routingKey = routingKey;
	}

	@Override
	public void publier(DamageReportedEvent event) {
		rabbitTemplate.convertAndSend(exchange, routingKey, event);
	}
}
