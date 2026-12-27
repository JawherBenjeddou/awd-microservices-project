package com.autoworld.vehiclerental.entity;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "vehicules_location")
public class VehiculeLocation {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private Long agenceId;

	@Column(nullable = false)
	private String marque;

	@Column(nullable = false)
	private String modele;

	@Column(nullable = false)
	private int annee;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private CategorieLocation categorie;

	@Column(nullable = false)
	private int nbPlaces;

	@Column(nullable = false)
	private String ville;

	@Column(nullable = false)
	private boolean actif = true;

	@OneToOne(mappedBy = "vehicule", cascade = CascadeType.ALL, orphanRemoval = true)
	private Tarif tarif;

	@OneToMany(mappedBy = "vehicule", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<Indisponibilite> indisponibilites = new ArrayList<>();

	@OneToMany(mappedBy = "vehicule", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<Reservation> reservations = new ArrayList<>();

	public VehiculeLocation() {
	}

	public Long getId() { return id; }
	public Long getAgenceId() { return agenceId; }
	public void setAgenceId(Long agenceId) { this.agenceId = agenceId; }
	public String getMarque() { return marque; }
	public void setMarque(String marque) { this.marque = marque; }
	public String getModele() { return modele; }
	public void setModele(String modele) { this.modele = modele; }
	public int getAnnee() { return annee; }
	public void setAnnee(int annee) { this.annee = annee; }
	public CategorieLocation getCategorie() { return categorie; }
	public void setCategorie(CategorieLocation categorie) { this.categorie = categorie; }
	public int getNbPlaces() { return nbPlaces; }
	public void setNbPlaces(int nbPlaces) { this.nbPlaces = nbPlaces; }
	public String getVille() { return ville; }
	public void setVille(String ville) { this.ville = ville; }
	public boolean isActif() { return actif; }
	public void setActif(boolean actif) { this.actif = actif; }
	public Tarif getTarif() { return tarif; }

	public void setTarif(Tarif tarif) {
		this.tarif = tarif;
		if (tarif != null) {
			tarif.setVehicule(this);
		}
	}

	public List<Indisponibilite> getIndisponibilites() { return indisponibilites; }
	public List<Reservation> getReservations() { return reservations; }

	public boolean estDisponible(LocalDate debut, LocalDate fin) {
		if (!actif) {
			return false;
		}
		boolean indisponible = indisponibilites.stream()
				.anyMatch(i -> i.getDebut().isBefore(fin) && i.getFin().isAfter(debut));
		boolean reserve = reservations.stream()
				.filter(r -> r.getStatut() == StatutReservation.EN_ATTENTE_PAIEMENT
						|| r.getStatut() == StatutReservation.CONFIRMEE
						|| r.getStatut() == StatutReservation.EN_COURS)
				.anyMatch(r -> r.getDateDebut().isBefore(fin) && r.getDateFin().isAfter(debut));
		return !indisponible && !reserve;
	}
}
