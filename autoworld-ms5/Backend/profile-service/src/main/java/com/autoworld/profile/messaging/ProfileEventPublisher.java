package com.autoworld.profile.messaging;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.autoworld.profile.messaging.event.ProfessionalVerifiedEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Sends MS5 events to RabbitMQ only AFTER the database transaction commits,
 * so MS1/MS2 never receive an event for a decision that was rolled back.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProfileEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    @Value("${autoworld.rabbit.exchange}")
    private String exchange;

    @Value("${autoworld.rabbit.professional-verified-key}")
    private String professionalVerifiedKey;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onProfessionalVerified(ProfessionalVerifiedEvent event) {
        try {
            rabbitTemplate.convertAndSend(exchange, professionalVerifiedKey, event);
            log.info("ProfessionalVerified published: pro={} statut={}", event.proId(), event.statut());
        } catch (AmqpException ex) {
            // The admin decision is saved; the event can be re-sent later (outbox pattern = V2)
            log.error("RabbitMQ unavailable, ProfessionalVerified not published for pro {}", event.proId(), ex);
        }
    }
}
