package com.autoworld.repairmaintenance.messaging.events;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Evenement A1 publie par MS5 sur autoworld.profiles (routing key business.status.changed). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GarageStatusChangedEvent(UUID eventId, UUID businessId, String businessType, String status,
		Instant occurredAt) {
}
