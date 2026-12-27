package com.autoworld.vehiclerental.messaging;

import org.springframework.amqp.core.Binding;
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
@ConditionalOnProperty(name = "autoworld.messaging.enabled", havingValue = "true", matchIfMissing = true)
public class RabbitListenersConfiguration {

	@Bean
	MessageConverter rabbitMessageConverter() {
		return new JacksonJsonMessageConverter();
	}

	@Bean
	Declarables rentalEventBindings(
			@Value("${" + MessagingConstants.EXCHANGE_PROPERTY + "}") String exchangeName,
			@Value("${" + MessagingConstants.PAYMENT_QUEUE_PROPERTY + "}") String paymentQueueName,
			@Value("${" + MessagingConstants.VERIFIED_QUEUE_PROPERTY + "}") String verifiedQueueName,
			@Value("${" + MessagingConstants.PAYMENT_ROUTING_PROPERTY + "}") String paymentRoutingKey,
			@Value("${" + MessagingConstants.VERIFIED_ROUTING_PROPERTY + "}") String verifiedRoutingKey) {
		TopicExchange exchange = new TopicExchange(exchangeName);
		Queue paymentQueue = QueueBuilder.durable(paymentQueueName).build();
		Queue verifiedQueue = QueueBuilder.durable(verifiedQueueName).build();
		Binding paymentBinding = BindingBuilder.bind(paymentQueue).to(exchange).with(paymentRoutingKey);
		Binding verifiedBinding = BindingBuilder.bind(verifiedQueue).to(exchange).with(verifiedRoutingKey);
		return new Declarables(exchange, paymentQueue, verifiedQueue, paymentBinding, verifiedBinding);
	}
}
