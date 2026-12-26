package com.autoworld.profile.messaging.event;

import java.time.Instant;

/**
 * Published by MS5 → MS1, MS2 when the admin decides on a pro (routing key professional.verified).
 * verified = true only when statut = VERIFIE; consumers may also react to SUSPENDU / REJETE.
 */
public record ProfessionalVerifiedEvent(
        Long proId,
        String keycloakId,
        String type,
        String raisonSociale,
        String statut,
        boolean verified,
        Instant occurredAt) {
}
