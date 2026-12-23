package com.autoworld.professional.messaging;

/** Contrat exact consomme par MS2 (routing key professional.verified). */
public record ProfessionalVerifiedEvent(Long agenceId, boolean verified) {
}
