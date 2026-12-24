package com.autoworld.repairmaintenance.messaging.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Evenement A2 : transition de statut d'une demande de reparation, vers MS6 notifications. */
public record RepairStatusChangedEvent(UUID eventId, UUID repairRequestId, UUID customerId, UUID garageId,
		String previousStatus, String newStatus, BigDecimal quotedPrice, String currency, Instant occurredAt) {
}
