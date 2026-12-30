package com.autoworld.spareparts.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "autoworld.messaging.enabled", havingValue = "true")
public class RabbitEvents {
    public static final String PAYMENT_QUEUE = "ms4.payment-completed";
    public static final String REMOVED_QUEUE = "ms4.listing-removed";

    @Bean
    Declarables eventTopology() {
        var exchange = new DirectExchange(PartsEvents.EXCHANGE, true, false);
        var dead = new DirectExchange("autoworld.events.dead", true, false);
        var payment = QueueBuilder.durable(PAYMENT_QUEUE).deadLetterExchange(dead.getName()).build();
        var removed = QueueBuilder.durable(REMOVED_QUEUE).deadLetterExchange(dead.getName()).build();
        var paymentDead = QueueBuilder.durable(PAYMENT_QUEUE + ".dead").build();
        var removedDead = QueueBuilder.durable(REMOVED_QUEUE + ".dead").build();
        return new Declarables(exchange, dead, payment, removed, paymentDead, removedDead,
                BindingBuilder.bind(payment).to(exchange).with(PartsEvents.PAYMENT),
                BindingBuilder.bind(removed).to(exchange).with(PartsEvents.REMOVED),
                BindingBuilder.bind(paymentDead).to(dead).with(PartsEvents.PAYMENT),
                BindingBuilder.bind(removedDead).to(dead).with(PartsEvents.REMOVED));
    }

    @RabbitListener(queues = PAYMENT_QUEUE)
    public void payment(org.springframework.amqp.core.Message message) throws Exception {
        byte[] payload = verified(message, "ms6-payments", PartsEvents.PAYMENT);
        events.paymentCompleted(json.readValue(payload, PartsEvents.PaymentCompleted.class));
    }

    @RabbitListener(queues = REMOVED_QUEUE)
    public void removed(org.springframework.amqp.core.Message message) throws Exception {
        byte[] payload = verified(message, "ms6-moderation", PartsEvents.REMOVED);
        events.listingRemoved(json.readValue(payload, PartsEvents.ListingRemoved.class));
    }

    private static byte[] verified(org.springframework.amqp.core.Message message, String identity, String routingKey) {
        var properties = message.getMessageProperties();
        Object actor = properties.getHeaders().get("x-actor-sub");
        if (!identity.equals(properties.getReceivedUserId()) || !routingKey.equals(properties.getReceivedRoutingKey())
                || !(actor instanceof String sub) || !sub.matches("[a-zA-Z0-9_-]{1,80}")) {
            throw new org.springframework.amqp.AmqpRejectAndDontRequeueException("Identité AMQP ou contexte invalide.");
        }
        return message.getBody();
    }

    private final PartsEvents events;
    private final ObjectMapper json;

    public RabbitEvents(PartsEvents events, ObjectMapper json) {
        this.events = events;
        this.json = json;
    }
}
