package com.autoworld.vehiclerental.entity;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "tarifs_location")
public class Tarif {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal prixJour;

	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal prixSemaine;

	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal caution;

	@Column(nullable = false)
	private int kmInclusParJour;

	@OneToOne
	private VehiculeLocation vehicule;

	protected Tarif() {
	}

	public Tarif(BigDecimal prixJour, BigDecimal prixSemaine, BigDecimal caution, int kmInclusParJour) {
		this.prixJour = prixJour;
		this.prixSemaine = prixSemaine;
		this.caution = caution;
		this.kmInclusParJour = kmInclusParJour;
	}

	public Long getId() { return id; }
	public BigDecimal getPrixJour() { return prixJour; }
	public void setPrixJour(BigDecimal prixJour) { this.prixJour = prixJour; }
	public BigDecimal getPrixSemaine() { return prixSemaine; }
	public void setPrixSemaine(BigDecimal prixSemaine) { this.prixSemaine = prixSemaine; }
	public BigDecimal getCaution() { return caution; }
	public void setCaution(BigDecimal caution) { this.caution = caution; }
	public int getKmInclusParJour() { return kmInclusParJour; }
	public void setKmInclusParJour(int kmInclusParJour) { this.kmInclusParJour = kmInclusParJour; }
	public VehiculeLocation getVehicule() { return vehicule; }
	public void setVehicule(VehiculeLocation vehicule) { this.vehicule = vehicule; }

	public BigDecimal calculer(int nbJours) {
		int semaines = nbJours / 7;
		int joursRestants = nbJours % 7;
		return prixSemaine.multiply(BigDecimal.valueOf(semaines))
				.add(prixJour.multiply(BigDecimal.valueOf(joursRestants)));
	}
}
