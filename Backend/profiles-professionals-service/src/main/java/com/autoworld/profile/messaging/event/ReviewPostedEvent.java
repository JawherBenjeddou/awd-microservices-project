package com.autoworld.profile.messaging.event;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Consumed from MS6 (routing key review.posted): updates the pro average rating.
 * The pro is named by its MS5 id (profilProId) or by its public id (garageId, used by MS3 / MS6).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ReviewPostedEvent(
        String reviewId,
        Long profilProId,
        UUID garageId,
        Integer note,
        Instant occurredAt) {
}
