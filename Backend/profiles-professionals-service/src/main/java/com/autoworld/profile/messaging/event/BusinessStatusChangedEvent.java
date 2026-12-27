package com.autoworld.profile.messaging.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Published by MS5 on "autoworld.profiles" (routing key business.status.changed) when the admin
 * changes the status of a pro. MS3 consumes it: a SUSPENDED garage gets its open requests rejected,
 * its appointments cancelled and its services deactivated; ACTIVE reactivates the services.
 * eventId is unique per event (the consumer ignores a message delivered twice).
 */
public record BusinessStatusChangedEvent(
        UUID eventId,
        UUID businessId,
        String businessType,
        String status,
        Instant occurredAt) {
}
