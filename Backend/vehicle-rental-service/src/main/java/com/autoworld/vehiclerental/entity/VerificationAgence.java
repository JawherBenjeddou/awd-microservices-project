package com.autoworld.vehiclerental.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "verification_agences")
public class VerificationAgence {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, unique = true)
	private Long agenceId;

	@Column(nullable = false)
	private boolean verifiee;

	protected VerificationAgence() {
	}

	public VerificationAgence(Long agenceId, boolean verifiee) {
		this.agenceId = agenceId;
		this.verifiee = verifiee;
	}

	public Long getId() { return id; }
	public Long getAgenceId() { return agenceId; }
	public boolean isVerifiee() { return verifiee; }
	public void setVerifiee(boolean verifiee) { this.verifiee = verifiee; }
}
