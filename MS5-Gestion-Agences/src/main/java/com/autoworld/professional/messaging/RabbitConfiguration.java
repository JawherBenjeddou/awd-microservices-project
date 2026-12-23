package com.autoworld.professional.messaging;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfiguration {

	@Bean
	MessageConverter rabbitMessageConverter() {
		return new JacksonJsonMessageConverter();
	}

	@Bean
	@ConditionalOnProperty(name = "autoworld.messaging.enabled", havingValue = "true", matchIfMissing = true)
	Declarables agencyDeclarables(
			@Value("${autoworld.messaging.exchange}") String exchangeName,
			@Value("${autoworld.messaging.queues.damage-reported}") String damageQueueName,
			@Value("${autoworld.messaging.routing.damage-reported}") String damageRoutingKey) {
		TopicExchange exchange = new TopicExchange(exchangeName);
		TopicExchange deadLetterExchange = new TopicExchange(exchangeName + ".dlx");

		// Queue consommee par MS5 + sa file des messages en erreur
		Queue damageQueue = QueueBuilder.durable(damageQueueName)
				.deadLetterExchange(deadLetterExchange.getName())
				.deadLetterRoutingKey(damageRoutingKey)
				.build();
		Queue deadLetterQueue = QueueBuilder.durable(damageQueueName + ".dlq").build();

		// Queue sans consommateur : permet de voir les evenements agency.* dans l'interface RabbitMQ
		Queue auditQueue = QueueBuilder.durable("agency.events.audit").ttl(3_600_000).build();

		return new Declarables(exchange, deadLetterExchange, damageQueue, deadLetterQueue, auditQueue,
				BindingBuilder.bind(damageQueue).to(exchange).with(damageRoutingKey),
				BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange).with(damageRoutingKey),
				BindingBuilder.bind(auditQueue).to(exchange).with("agency.*"));
	}
}
