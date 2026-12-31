package com.autoworld.vehiclerental.service;

import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.autoworld.vehiclerental.client.PaymentStatusResponse;
import com.autoworld.vehiclerental.client.ProfessionalProfileResponse;
import com.autoworld.vehiclerental.client.ProfilesClient;
import com.autoworld.vehiclerental.dto.DossierLocationResponse;
import com.autoworld.vehiclerental.dto.ProchaineEtape;
import com.autoworld.vehiclerental.entity.Reservation;
import com.autoworld.vehiclerental.entity.StatutReservation;
import com.autoworld.vehiclerental.entity.VehiculeLocation;
import com.autoworld.vehiclerental.exception.ConflictException;
import com.autoworld.vehiclerental.exception.ResourceNotFoundException;
import com.autoworld.vehiclerental.exception.ServiceUnavailableException;
import com.autoworld.vehiclerental.mapper.LocationMapper;
import com.autoworld.vehiclerental.repository.ReservationRepository;
import com.autoworld.vehiclerental.repository.VehiculeLocationRepository;

/**
 * Les deux fonctions synchrones de MS2 qui appellent deux microservices avec OpenFeign :
 * MS5 (agence) et MS6 (paiement).
 */
@Service
public class DossierLocationService {

	private static final Logger LOGGER = LoggerFactory.getLogger(DossierLocationService.class);

	private final ReservationRepository reservationRepository;
	private final VehiculeLocationRepository vehiculeRepository;
	private final ProfilesClient profilesClient;
	private final PaymentInitiationService paymentInitiationService;
	private final LocationMapper mapper;

	public DossierLocationService(ReservationRepository reservationRepository,
			VehiculeLocationRepository vehiculeRepository, ProfilesClient profilesClient,
			PaymentInitiationService paymentInitiationService, LocationMapper mapper) {
		this.reservationRepository = reservationRepository;
		this.vehiculeRepository = vehiculeRepository;
		this.profilesClient = profilesClient;
		this.paymentInitiationService = paymentInitiationService;
		this.mapper = mapper;
	}

	/**
	 * Dossier d'une location : MS2 + agence (MS5) + paiement (MS6), avec la prochaine etape du client.
	 * Sans transaction : aucune connexion BD n'est retenue pendant les appels distants.
	 */
	public DossierLocationResponse consulter(Long reservationId) {
		Reservation reservation = trouver(reservationId);
		VehiculeLocation vehicule = vehiculeRepository.findById(reservation.getVehicule().getId())
				.orElseThrow(() -> new ResourceNotFoundException("Véhicule introuvable"));
		List<String> avertissements = new ArrayList<>();

		ProfessionalProfileResponse agence = appeler(() -> profilesClient.profil(vehicule.getAgenceId()),
				"Agence non disponible (MS5)", avertissements);
		PaymentStatusResponse paiement = null;
		if (reservation.getPaiementId() != null) {
			paiement = appeler(() -> paymentInitiationService.consulterStatut(reservation.getPaiementId()),
					"Paiement non disponible (MS6)", avertissements);
		}
		else if (reservation.getStatut() == StatutReservation.EN_ATTENTE_PAIEMENT) {
			avertissements.add("Paiement en préparation : MS6 n'a pas encore répondu");
		}
		return new DossierLocationResponse(mapper.versReponse(reservation), mapper.versReponse(vehicule),
				agence, paiement, prochaineEtape(reservation, agence, paiement), avertissements);
	}

	/**
	 * Remplace le vehicule d'une location qui n'a pas commence, aux memes dates :
	 * MS5 verifie l'agence du nouveau vehicule, MS6 cloture l'ancien paiement (rembourse s'il etait
	 * regle) puis ouvre le nouveau. Si MS6 refuse la cloture, tout est annule (503).
	 */
	@Transactional
	public Reservation changerVehicule(Long reservationId, Long nouveauVehiculeId) {
		Reservation reservation = trouver(reservationId);
		if (reservation.getStatut() != StatutReservation.EN_ATTENTE_PAIEMENT
				&& reservation.getStatut() != StatutReservation.CONFIRMEE) {
			throw new ConflictException("Le véhicule ne peut plus être changé pour cette réservation");
		}
		if (reservation.getVehicule().getId().equals(nouveauVehiculeId)) {
			throw new ConflictException("La réservation porte déjà sur ce véhicule");
		}
		VehiculeLocation nouveau = vehiculeRepository.verrouillerPourReservation(nouveauVehiculeId)
				.orElseThrow(() -> new ResourceNotFoundException("Véhicule " + nouveauVehiculeId + " introuvable"));
		if (nouveau.getTarif() == null) {
			throw new ConflictException("Aucun tarif n'est défini pour ce véhicule");
		}
		if (!nouveau.estDisponible(reservation.getDateDebut(), reservation.getDateFin())) {
			throw new ConflictException("Le nouveau véhicule n'est pas disponible pour ces dates");
		}
		// MS5 : l'agence du nouveau vehicule doit etre une agence de location verifiee
		if (!Boolean.TRUE.equals(profilesClient.estVerifiee(nouveau.getAgenceId()))) {
			throw new ConflictException("L'agence du nouveau véhicule n'est pas vérifiée");
		}
		// MS6 : l'ancien paiement est rembourse ou annule avant d'ouvrir le nouveau
		paymentInitiationService.cloturer(reservation);

		int nbJours = Math.toIntExact(ChronoUnit.DAYS.between(reservation.getDateDebut(), reservation.getDateFin()));
		reservation.changerVehicule(nouveau, nouveau.getTarif().calculer(nbJours));
		reservationRepository.save(reservation);
		try {
			paymentInitiationService.initier(reservation);
		}
		catch (ServiceUnavailableException exception) {
			// Sans identifiant de paiement, PaymentRetryScheduler relance MS6
			LOGGER.warn("Nouveau paiement non initié pour la réservation {} ; nouvelle tentative planifiée: {}",
					reservationId, exception.getMessage());
		}
		return reservation;
	}

	private static ProchaineEtape prochaineEtape(Reservation reservation, ProfessionalProfileResponse agence,
			PaymentStatusResponse paiement) {
		boolean agenceSuspendue = agence != null && Boolean.FALSE.equals(agence.verified());
		return switch (reservation.getStatut()) {
			case EN_ATTENTE_PAIEMENT -> {
				if (paiement != null && "COMPLETED".equals(paiement.statut())) {
					yield ProchaineEtape.ATTENDRE_CONFIRMATION;
				}
				if (agenceSuspendue) {
					yield ProchaineEtape.CHANGER_DE_VEHICULE;
				}
				yield reservation.getPaiementId() == null ? ProchaineEtape.ATTENDRE_CONFIRMATION
						: ProchaineEtape.PAYER;
			}
			case CONFIRMEE -> agenceSuspendue ? ProchaineEtape.CHANGER_DE_VEHICULE
					: ProchaineEtape.RETIRER_LE_VEHICULE;
			case EN_COURS -> ProchaineEtape.RENDRE_LE_VEHICULE;
			case TERMINEE, ANNULEE -> ProchaineEtape.AUCUNE;
		};
	}

	/** Un service distant en panne ne bloque pas le dossier : le champ reste vide, avec un avertissement. */
	private static <T> T appeler(Supplier<T> appel, String avertissement, List<String> avertissements) {
		T reponse = null;
		try {
			reponse = appel.get();
		}
		catch (ServiceUnavailableException | ResourceNotFoundException exception) {
			LOGGER.warn("{}: {}", avertissement, exception.getMessage());
		}
		if (reponse == null) {
			avertissements.add(avertissement);
		}
		return reponse;
	}

	private Reservation trouver(Long id) {
		return reservationRepository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Réservation " + id + " introuvable"));
	}
}
