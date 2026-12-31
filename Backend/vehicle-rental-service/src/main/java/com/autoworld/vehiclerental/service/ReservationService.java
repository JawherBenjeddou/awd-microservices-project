package com.autoworld.vehiclerental.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.autoworld.vehiclerental.entity.ContratLocation;
import com.autoworld.vehiclerental.entity.EtatDesLieux;
import com.autoworld.vehiclerental.entity.Reservation;
import com.autoworld.vehiclerental.entity.StatutReservation;
import com.autoworld.vehiclerental.entity.TypeEtat;
import com.autoworld.vehiclerental.entity.VehiculeLocation;
import com.autoworld.vehiclerental.exception.ConflictException;
import com.autoworld.vehiclerental.exception.ResourceNotFoundException;
import com.autoworld.vehiclerental.exception.ServiceUnavailableException;
import com.autoworld.vehiclerental.messaging.DamageReportedEvent;
import com.autoworld.vehiclerental.messaging.DamageReportedPublisher;
import com.autoworld.vehiclerental.repository.ReservationRepository;
import com.autoworld.vehiclerental.repository.VehiculeLocationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class ReservationService {

	private static final Logger LOGGER = LoggerFactory.getLogger(ReservationService.class);
	private static final String CONDITIONS_CONTRAT = "Le locataire restitue le véhicule dans l'état constaté au départ.";
	private final ReservationRepository reservationRepository;
	private final VehiculeLocationRepository vehiculeRepository;
	private final PaymentInitiationService paymentInitiationService;
	private final DamageReportedPublisher damageReportedPublisher;
	private final VerificationAgenceService verificationAgenceService;

	public ReservationService(ReservationRepository reservationRepository,
			VehiculeLocationRepository vehiculeRepository, PaymentInitiationService paymentInitiationService,
			DamageReportedPublisher damageReportedPublisher, VerificationAgenceService verificationAgenceService) {
		this.reservationRepository = reservationRepository;
		this.vehiculeRepository = vehiculeRepository;
		this.paymentInitiationService = paymentInitiationService;
		this.damageReportedPublisher = damageReportedPublisher;
		this.verificationAgenceService = verificationAgenceService;
	}

	@Transactional
	public Reservation reserver(Long vehiculeId, String clientId, java.time.LocalDate debut, java.time.LocalDate fin) {
		if (debut == null || fin == null || !fin.isAfter(debut)) {
			throw new IllegalArgumentException("La date de fin doit être postérieure à la date de début");
		}
		if (debut.isBefore(LocalDate.now())) {
			throw new IllegalArgumentException("La date de début ne peut pas être dans le passé");
		}
		VehiculeLocation vehicule = vehiculeRepository.verrouillerPourReservation(vehiculeId)
				.orElseThrow(() -> new ResourceNotFoundException("Véhicule " + vehiculeId + " introuvable"));
		if (verificationAgenceService.estSuspendue(vehicule.getAgenceId())) {
			throw new ConflictException("L'agence de ce véhicule est suspendue");
		}
		if (!vehicule.estDisponible(debut, fin)) {
			throw new ConflictException("Le véhicule n'est pas disponible pour ces dates");
		}
		if (vehicule.getTarif() == null) {
			throw new ConflictException("Aucun tarif n'est défini pour ce véhicule");
		}
		int nbJours = Math.toIntExact(ChronoUnit.DAYS.between(debut, fin));
		Reservation reservation = new Reservation();
		reservation.setVehicule(vehicule);
		reservation.setClientId(clientId);
		reservation.setDateDebut(debut);
		reservation.setDateFin(fin);
		reservation.setMontantTotal(vehicule.getTarif().calculer(nbJours));
		reservation.setStatut(StatutReservation.EN_ATTENTE_PAIEMENT);
		Reservation creee = reservationRepository.save(reservation);
		try {
			paymentInitiationService.initier(creee);
		}
		catch (ServiceUnavailableException exception) {
			LOGGER.warn("Paiement non initié pour la réservation {} ; nouvelle tentative planifiée: {}",
					creee.getId(), exception.getMessage());
		}
		return creee;
	}

	@Transactional
	public Reservation decider(Long id, DecisionReservation decision) {
		Reservation reservation = trouver(id);
		if (decision == DecisionReservation.REFUSER) {
			appliquerTransition(reservation::annuler);
			// Reservation deja payee : MS6 rembourse, sinon le refus echoue (503) et rien ne change
			paymentInitiationService.rembourser(reservation);
		}
		else {
			if (!reservation.isPaiementComplete()) {
				throw new ConflictException("La réservation ne peut être acceptée avant la confirmation du paiement");
			}
			if (reservation.getStatut() == StatutReservation.CONFIRMEE) {
				return reservation;
			}
			appliquerTransition(reservation::confirmer);
		}
		return reservation;
	}

	@Transactional
	public Reservation confirmerPaiement(Long id, Long paiementId) {
		Reservation reservation = trouver(id);
		if (reservation.getStatut() == StatutReservation.CONFIRMEE
				&& reservation.isPaiementComplete()
				&& java.util.Objects.equals(reservation.getPaiementId(), paiementId)) {
			return reservation;
		}
		if (paiementId == null || !java.util.Objects.equals(reservation.getPaiementId(), paiementId)) {
			throw new ConflictException("L'identifiant de paiement ne correspond pas à la réservation");
		}
		if (reservation.getStatut() != StatutReservation.EN_ATTENTE_PAIEMENT) {
			throw new ConflictException("Le paiement ne peut confirmer cette réservation");
		}
		reservation.setPaiementComplete(true);
		reservation.confirmer();
		return reservation;
	}

	@Transactional
	public EtatDesLieux checkin(Long id, int kilometrage, int niveauCarburant, String dommages, String photosUrl) {
		Reservation reservation = trouver(id);
		if (reservation.getStatut() != StatutReservation.CONFIRMEE) {
			throw new ConflictException("Seule une réservation confirmée peut être enregistrée au départ");
		}
		if (aEtat(reservation, TypeEtat.DEPART)) {
			throw new ConflictException("Un état des lieux de départ existe déjà");
		}
		if (LocalDate.now().isBefore(reservation.getDateDebut())) {
			throw new ConflictException("Le véhicule ne peut pas être remis avant le " + reservation.getDateDebut());
		}
		appliquerTransition(() -> reservation.setStatut(StatutReservation.EN_COURS));
		EtatDesLieux etat = new EtatDesLieux(TypeEtat.DEPART, kilometrage, niveauCarburant, dommages, photosUrl);
		reservation.ajouterEtatDesLieux(etat);
		if (reservation.getContrat() == null) {
			reservation.setContrat(new ContratLocation("LOC-" + UUID.randomUUID(),
					LocalDateTime.now(), CONDITIONS_CONTRAT));
		}
		reservation.getContrat().signer();
		return etat;
	}

	@Transactional
	public EtatDesLieux checkout(Long id, int kilometrage, int niveauCarburant, String dommages, String photosUrl) {
		Reservation reservation = trouver(id);
		if (reservation.getStatut() != StatutReservation.EN_COURS) {
			throw new ConflictException("Seule une réservation en cours peut être enregistrée au retour");
		}
		if (aEtat(reservation, TypeEtat.RETOUR)) {
			throw new ConflictException("Un état des lieux de retour existe déjà");
		}
		int kilometrageDepart = reservation.getEtatsDesLieux().stream()
				.filter(etat -> etat.getType() == TypeEtat.DEPART).mapToInt(EtatDesLieux::getKilometrage)
				.max().orElse(0);
		if (kilometrage < kilometrageDepart) {
			throw new IllegalArgumentException("Le kilométrage de retour (" + kilometrage
					+ ") est inférieur à celui du départ (" + kilometrageDepart + ")");
		}
		appliquerTransition(reservation::cloturer);
		EtatDesLieux etat = new EtatDesLieux(TypeEtat.RETOUR, kilometrage, niveauCarburant, dommages, photosUrl);
		reservation.ajouterEtatDesLieux(etat);
		if (etat.aDesDommages()) {
			damageReportedPublisher.publier(new DamageReportedEvent(reservation.getId(),
					reservation.getVehicule().getId(), reservation.getVehicule().getAgenceId(),
					reservation.getClientId(), etat.getDommages(), etat.getPhotosUrl(),
					java.time.Instant.now()));
		}
		return etat;
	}

	@Transactional(readOnly = true)
	public java.util.List<Reservation> historique(String clientId) {
		return reservationRepository.findByClientIdOrderByDateDebutDesc(clientId);
	}

	@Transactional(readOnly = true)
	public java.util.List<Reservation> listerToutes(String clientId) {
		if (clientId != null && !clientId.isBlank()) {
			return reservationRepository.findByClientIdOrderByDateDebutDesc(clientId);
		}
		return reservationRepository.findAll();
	}

	@Transactional
	public Reservation annuler(Long id) {
		Reservation reservation = trouver(id);
		appliquerTransition(reservation::annuler);
		// Reservation deja payee : MS6 rembourse, sinon l'annulation echoue (503) et rien ne change
		paymentInitiationService.rembourser(reservation);
		return reservationRepository.save(reservation);
	}

	@Transactional(readOnly = true)
	public Reservation obtenir(Long id) {
		return trouver(id);
	}

	/** Reservations des vehicules d'une agence, eventuellement pour un seul client. */
	@Transactional(readOnly = true)
	public java.util.List<Reservation> listerPourAgence(Long agenceId, String clientId) {
		return reservationRepository.findByVehiculeAgenceIdOrderByDateDebutDesc(agenceId).stream()
				.filter(r -> clientId == null || clientId.isBlank() || clientId.equals(r.getClientId()))
				.toList();
	}

	/** Agence (profil professionnel de MS5) du vehicule reserve. */
	@Transactional(readOnly = true)
	public Long agenceDe(Long reservationId) {
		return trouver(reservationId).getVehicule().getAgenceId();
	}

	private Reservation trouver(Long id) {
		return reservationRepository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Réservation " + id + " introuvable"));
	}

	private boolean aEtat(Reservation reservation, TypeEtat type) {
		return reservation.getEtatsDesLieux().stream().anyMatch(etat -> etat.getType() == type);
	}

	private void appliquerTransition(Runnable transition) {
		try {
			transition.run();
		}
		catch (IllegalStateException exception) {
			throw new ConflictException(exception.getMessage());
		}
	}
}
