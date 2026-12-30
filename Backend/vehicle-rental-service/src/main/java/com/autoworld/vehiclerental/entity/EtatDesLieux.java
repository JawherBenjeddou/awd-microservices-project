package com.autoworld.vehiclerental.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "etats_des_lieux")
public class EtatDesLieux {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private TypeEtat type;

	@Column(nullable = false)
	private int kilometrage;

	@Column(nullable = false)
	private int niveauCarburant;

	private String dommages;
	private String photosUrl;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private Reservation reservation;

	protected EtatDesLieux() {
	}

	public EtatDesLieux(TypeEtat type, int kilometrage, int niveauCarburant, String dommages, String photosUrl) {
		this.type = type;
		this.kilometrage = kilometrage;
		this.niveauCarburant = niveauCarburant;
		this.dommages = dommages;
		this.photosUrl = photosUrl;
	}

	public Long getId() { return id; }
	public TypeEtat getType() { return type; }
	public int getKilometrage() { return kilometrage; }
	public int getNiveauCarburant() { return niveauCarburant; }
	public String getDommages() { return dommages; }
	public String getPhotosUrl() { return photosUrl; }
	public Reservation getReservation() { return reservation; }
	public void setReservation(Reservation reservation) { this.reservation = reservation; }

	public boolean aDesDommages() {
		return dommages != null && !dommages.isBlank();
	}
}
