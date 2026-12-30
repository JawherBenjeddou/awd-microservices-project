package com.autoworld.spareparts.events;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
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

    public OutboxPublisher(OutboxRepository outbox, RabbitTemplate rabbit) {
        this.outbox = outbox;
        this.rabbit = rabbit;
    }

    @Scheduled(fixedDelayString = "${autoworld.messaging.poll-ms:2000}")
    @Transactional
    public void publish() throws Exception {
        for (var event : outbox.pending(PageRequest.of(0, 1))) {
            var properties = new MessageProperties();
            properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            properties.setMessageId(event.eventId());
            properties.setUserId("ms4-parts");
            properties.setAppId("parts-service");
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
