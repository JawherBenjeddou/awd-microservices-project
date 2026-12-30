package com.autoworld.repairmaintenance.messaging.events;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

/** Evenement A3 : rappel de rendez-vous, transporte en message differe (TTL puis DLX). */
public record AppointmentReminderEvent(UUID eventId, UUID appointmentId, UUID customerId, UUID garageId,
		LocalDateTime scheduledAt, Instant occurredAt) {
}
