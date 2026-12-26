package com.autoworld.profile.messaging.event;

import java.time.Instant;

/** Consumed from MS6 (routing key review.posted): updates the pro average rating. */
public record ReviewPostedEvent(
        Long reviewId,
        Long profilProId,
        Integer note,
        Instant occurredAt) {
}
