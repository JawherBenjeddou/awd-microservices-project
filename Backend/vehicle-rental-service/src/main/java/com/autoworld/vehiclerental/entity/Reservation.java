package com.autoworld.vehiclerental.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "reservations_location")
public class Reservation {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private String clientId;

	@Column(nullable = false)
	private LocalDate dateDebut;

	@Column(nullable = false)
	private LocalDate dateFin;

	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal montantTotal;

	private Long paiementId;

	@Column(nullable = false)
	private boolean paiementComplete;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private StatutReservation statut = StatutReservation.EN_ATTENTE_PAIEMENT;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private VehiculeLocation vehicule;

	@OneToOne(mappedBy = "reservation", cascade = CascadeType.ALL, orphanRemoval = true)
	private ContratLocation contrat;

	@OneToMany(mappedBy = "reservation", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<EtatDesLieux> etatsDesLieux = new ArrayList<>();

	public Reservation() {
	}

	public Long getId() { return id; }
	public String getClientId() { return clientId; }
	public void setClientId(String clientId) { this.clientId = clientId; }
	public LocalDate getDateDebut() { return dateDebut; }
	public void setDateDebut(LocalDate dateDebut) { this.dateDebut = dateDebut; }
	public LocalDate getDateFin() { return dateFin; }
	public void setDateFin(LocalDate dateFin) { this.dateFin = dateFin; }
	public BigDecimal getMontantTotal() { return montantTotal; }
	public void setMontantTotal(BigDecimal montantTotal) { this.montantTotal = montantTotal; }
	public Long getPaiementId() { return paiementId; }
	public void setPaiementId(Long paiementId) { this.paiementId = paiementId; }
	public boolean isPaiementComplete() { return paiementComplete; }
	public void setPaiementComplete(boolean paiementComplete) { this.paiementComplete = paiementComplete; }
	public StatutReservation getStatut() { return statut; }
	public void setStatut(StatutReservation statut) { this.statut = statut; }
	public VehiculeLocation getVehicule() { return vehicule; }
	public void setVehicule(VehiculeLocation vehicule) { this.vehicule = vehicule; }
	public ContratLocation getContrat() { return contrat; }

	public void setContrat(ContratLocation contrat) {
		this.contrat = contrat;
		if (contrat != null) {
			contrat.setReservation(this);
		}
	}

	public List<EtatDesLieux> getEtatsDesLieux() { return etatsDesLieux; }

	public void ajouterEtatDesLieux(EtatDesLieux etat) {
		etat.setReservation(this);
		etatsDesLieux.add(etat);
	}

	public void confirmer() {
		exigerStatut(StatutReservation.EN_ATTENTE_PAIEMENT);
		statut = StatutReservation.CONFIRMEE;
	}

	/** Autre vehicule aux memes dates : le nouveau montant est a payer, la reservation redevient en attente. */
	public void changerVehicule(VehiculeLocation nouveau, BigDecimal nouveauMontant) {
		vehicule = nouveau;
		montantTotal = nouveauMontant;
		paiementId = null;
		paiementComplete = false;
		statut = StatutReservation.EN_ATTENTE_PAIEMENT;
	}

	public void annuler() {
		if (statut != StatutReservation.EN_ATTENTE_PAIEMENT && statut != StatutReservation.CONFIRMEE) {
			throw new IllegalStateException("Seule une réservation en attente ou confirmée peut être annulée");
		}
		statut = StatutReservation.ANNULEE;
	}

	public void cloturer() {
		exigerStatut(StatutReservation.EN_COURS);
		statut = StatutReservation.TERMINEE;
	}

	private void exigerStatut(StatutReservation attendu) {
		if (statut != attendu) {
			throw new IllegalStateException("Transition de statut interdite depuis " + statut);
		}
	}
}
