package com.autoworld.repairmaintenance.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Atelier 4 - idempotence des consommateurs : un evenement deja traite n'est pas rejoue. */
@Entity
@Table(name = "processed_event")
public class ProcessedEvent {

	@Id
	@Column(name = "event_id", nullable = false)
	private UUID eventId;

	@Column(nullable = false, length = 60)
	private String type;

	@Column(name = "processed_at", nullable = false)
	private Instant processedAt;

	protected ProcessedEvent() {
	}

	public ProcessedEvent(UUID eventId, String type) {
		this.eventId = eventId;
		this.type = type;
		this.processedAt = Instant.now();
	}

	public UUID getEventId() {
		return eventId;
	}

	public String getType() {
		return type;
	}

	public Instant getProcessedAt() {
		return processedAt;
	}

}
