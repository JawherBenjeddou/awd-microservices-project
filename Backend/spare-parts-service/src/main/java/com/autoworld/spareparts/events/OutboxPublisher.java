package com.autoworld.spareparts.events;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "autoworld.messaging.enabled", havingValue = "true")
public class OutboxPublisher {
    private final OutboxRepository outbox;
    private final RabbitTemplate rabbit;
    private final String userId;
    private final String appId;

    /** Le broker refuse un user-id différent du compte connecté : c'est celui de la configuration. */
    public OutboxPublisher(OutboxRepository outbox, RabbitTemplate rabbit,
            @Value("${spring.rabbitmq.username}") String userId,
            @Value("${spring.application.name}") String appId) {
        this.outbox = outbox;
        this.rabbit = rabbit;
        this.userId = userId;
        this.appId = appId;
    }

    @Scheduled(fixedDelayString = "${autoworld.messaging.poll-ms:2000}")
    @Transactional
    public void publish() throws Exception {
        for (var event : outbox.pending(PageRequest.of(0, 1))) {
            var properties = new MessageProperties();
            properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            properties.setMessageId(event.eventId());
            properties.setUserId(userId);
            properties.setAppId(appId);
            var correlation = new CorrelationData(event.eventId());
            rabbit.send(PartsEvents.EXCHANGE, event.routingKey(),
                    new Message(event.payload().getBytes(StandardCharsets.UTF_8), properties), correlation);
            var confirmation = correlation.getFuture().get(5, TimeUnit.SECONDS);
            if (!confirmation.isAck() || correlation.getReturned() != null) {
                throw new IllegalStateException("Publication non routée ou non confirmée.");
            }
            event.published();
        }
    }
}
