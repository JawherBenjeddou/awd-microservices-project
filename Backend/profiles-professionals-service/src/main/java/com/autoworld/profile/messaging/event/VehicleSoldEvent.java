package com.autoworld.profile.messaging.event;

import java.time.Instant;

/** Consumed from MS1 (routing key vehicle.sold). sellerId / buyerId are Keycloak ids. */
public record VehicleSoldEvent(
        Long listingId,
        String sellerId,
        String buyerId,
        String vin,
        String immatriculation,
        Instant occurredAt) {
}
