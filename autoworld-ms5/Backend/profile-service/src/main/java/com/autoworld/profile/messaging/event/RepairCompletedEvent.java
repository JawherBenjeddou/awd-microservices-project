package com.autoworld.profile.messaging.event;

import java.time.Instant;

/** Consumed from MS3 (routing key repair.completed): updates the vehicle mileage. */
public record RepairCompletedEvent(
        Long appointmentId,
        Long garageId,
        Long vehiculeId,
        Integer kilometrage,
        Instant occurredAt) {
}
