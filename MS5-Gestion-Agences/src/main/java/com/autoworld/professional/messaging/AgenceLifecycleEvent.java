package com.autoworld.professional.messaging;

import java.time.Instant;

/** agency.created, agency.activated, agency.deactivated, agency.deleted */
public record AgenceLifecycleEvent(Long agenceId, String nom, String ville, Instant occurredAt) {
}
