package com.autoworld.professional.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "agences")
public class Agence {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private String nom;

	@Column(nullable = false)
	private String ville;

	private String adresse;

	private String telephone;

	@Column(nullable = false, unique = true)
	private String email;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private StatutVerification statut = StatutVerification.EN_ATTENTE;

	@Column(nullable = false)
	private boolean active = true;

	@Column(nullable = false, updatable = false)
	private Instant dateCreation = Instant.now();

	/** Contrat MS2 : une agence est valide si elle est VERIFIEE et active. */
	public boolean estValide() {
		return active && statut == StatutVerification.VERIFIEE;
	}

	public Long getId() { return id; }
	public String getNom() { return nom; }
	public String getVille() { return ville; }
	public String getAdresse() { return adresse; }
	public String getTelephone() { return telephone; }
	public String getEmail() { return email; }
	public StatutVerification getStatut() { return statut; }
	public boolean isActive() { return active; }
	public Instant getDateCreation() { return dateCreation; }

	public void setId(Long id) { this.id = id; }
	public void setNom(String nom) { this.nom = nom; }
	public void setVille(String ville) { this.ville = ville; }
	public void setAdresse(String adresse) { this.adresse = adresse; }
	public void setTelephone(String telephone) { this.telephone = telephone; }
	public void setEmail(String email) { this.email = email; }
	public void setStatut(StatutVerification statut) { this.statut = statut; }
	public void setActive(boolean active) { this.active = active; }
}
