package com.autoworld.professional.messaging;

/** Evenement interne : publie sur RabbitMQ apres validation de la transaction. */
public record AgenceDomainEvent(String routingKey, Object payload) {
}
