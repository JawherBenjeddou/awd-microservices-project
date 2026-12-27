package com.autoworld.vehiclerental.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "contrats_location")
public class ContratLocation {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, unique = true)
	private String numero;

	@Column(nullable = false)
	private LocalDateTime dateSignature;

	@Column(nullable = false, length = 4000)
	private String conditions;

	@Column(nullable = false)
	private boolean signe;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	private Reservation reservation;

	protected ContratLocation() {
	}

	public ContratLocation(String numero, LocalDateTime dateSignature, String conditions) {
		this.numero = numero;
		this.dateSignature = dateSignature;
		this.conditions = conditions;
	}

	public Long getId() { return id; }
	public String getNumero() { return numero; }
	public LocalDateTime getDateSignature() { return dateSignature; }
	public String getConditions() { return conditions; }
	public boolean isSigne() { return signe; }
	public Reservation getReservation() { return reservation; }
	public void setReservation(Reservation reservation) { this.reservation = reservation; }

	public void signer() {
		signe = true;
	}
}
