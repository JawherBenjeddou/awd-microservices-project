package com.autoworld.vehiclerental.messaging;

import java.time.Instant;

public record DamageReportedEvent(Long reservationId, Long vehiculeId, Long agenceId, String clientId,
		String dommages, String photosUrl, Instant occurredAt) {
}
