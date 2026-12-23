package com.autoworld.professional.messaging;

import java.time.Instant;

/** Meme structure que l'evenement publie par MS2 (routing key damage.reported). */
public record DamageReportedEvent(Long reservationId, Long vehiculeId, Long agenceId, String clientId,
		String dommages, String photosUrl, Instant occurredAt) {
}
