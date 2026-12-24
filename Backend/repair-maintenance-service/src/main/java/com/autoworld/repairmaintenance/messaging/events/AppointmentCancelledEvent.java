package com.autoworld.repairmaintenance.messaging.events;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

/** Evenement A3 : annulation d'un rendez-vous, vers MS6 pour annuler la notification. */
public record AppointmentCancelledEvent(UUID eventId, UUID appointmentId, UUID customerId, UUID garageId,
		LocalDateTime scheduledAt, Instant occurredAt) {
}
