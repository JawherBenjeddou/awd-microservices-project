package com.autoworld.profile.messaging;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.autoworld.profile.messaging.event.BusinessStatusChangedEvent;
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

    @Value("${autoworld.rabbit.business-exchange}")
    private String businessExchange;

    @Value("${autoworld.rabbit.business-status-key}")
    private String businessStatusKey;

    /** MS5 → MS3: a suspended garage must stop taking appointments. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onBusinessStatusChanged(BusinessStatusChangedEvent event) {
        try {
            rabbitTemplate.convertAndSend(businessExchange, businessStatusKey, event);
            log.info("BusinessStatusChanged published: {} {} → {}", event.businessType(), event.businessId(),
                    event.status());
        } catch (AmqpException ex) {
            log.error("RabbitMQ unavailable, BusinessStatusChanged not published for {}", event.businessId(), ex);
        }
    }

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
