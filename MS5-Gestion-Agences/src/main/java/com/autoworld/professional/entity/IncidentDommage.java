package com.autoworld.professional.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Dommage signale par MS2 (evenement damage.reported). */
@Entity
@Table(name = "incidents_dommage")
public class IncidentDommage {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, unique = true)
	private Long reservationId;

	@Column(nullable = false)
	private Long agenceId;

	private Long vehiculeId;

	@Column(length = 2000)
	private String dommages;

	private Instant occurredAt;

	@Column(nullable = false)
	private boolean traite = false;

	protected IncidentDommage() {
	}

	public IncidentDommage(Long reservationId, Long agenceId, Long vehiculeId, String dommages, Instant occurredAt) {
		this.reservationId = reservationId;
		this.agenceId = agenceId;
		this.vehiculeId = vehiculeId;
		this.dommages = dommages;
		this.occurredAt = occurredAt;
	}

	public void marquerTraite() {
		this.traite = true;
	}

	public Long getId() { return id; }
	public Long getReservationId() { return reservationId; }
	public Long getAgenceId() { return agenceId; }
	public Long getVehiculeId() { return vehiculeId; }
	public String getDommages() { return dommages; }
	public Instant getOccurredAt() { return occurredAt; }
	public boolean isTraite() { return traite; }
}
