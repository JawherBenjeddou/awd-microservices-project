package com.autoworld.spareparts.events;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Column;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "parts_event_outbox")
public class OutboxEvent {
    @Id
    private String eventId;
    @Column(nullable = false)
    private String routingKey;
    @Column(nullable = false, length = 4000)
    private String payload;
    @Column(nullable = false)
    private Instant createdAt;
    private Instant publishedAt;

    protected OutboxEvent() {}

    public OutboxEvent(String eventId, String routingKey, String payload) {
        this.eventId = eventId;
        this.routingKey = routingKey;
        this.payload = payload;
        this.createdAt = Instant.now();
    }

    public String eventId() { return eventId; }
    public String routingKey() { return routingKey; }
    public String payload() { return payload; }
    public void published() { publishedAt = Instant.now(); }
}
