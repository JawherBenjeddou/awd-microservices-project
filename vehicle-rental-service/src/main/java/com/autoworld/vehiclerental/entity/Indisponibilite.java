package com.autoworld.vehiclerental.entity;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "indisponibilites")
public class Indisponibilite {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private LocalDate debut;

	@Column(nullable = false)
	private LocalDate fin;

	private String motif;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private VehiculeLocation vehicule;

	public Indisponibilite() {
	}

	public Indisponibilite(LocalDate debut, LocalDate fin, String motif, VehiculeLocation vehicule) {
		this.debut = debut;
		this.fin = fin;
		this.motif = motif;
		this.vehicule = vehicule;
	}

	public Long getId() { return id; }
	public LocalDate getDebut() { return debut; }
	public void setDebut(LocalDate debut) { this.debut = debut; }
	public LocalDate getFin() { return fin; }
	public void setFin(LocalDate fin) { this.fin = fin; }
	public String getMotif() { return motif; }
	public void setMotif(String motif) { this.motif = motif; }
	public VehiculeLocation getVehicule() { return vehicule; }
	public void setVehicule(VehiculeLocation vehicule) { this.vehicule = vehicule; }
}
