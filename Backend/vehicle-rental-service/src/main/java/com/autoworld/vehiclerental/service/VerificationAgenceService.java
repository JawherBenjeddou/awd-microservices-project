package com.autoworld.vehiclerental.service;

import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.autoworld.vehiclerental.entity.Reservation;
import com.autoworld.vehiclerental.entity.StatutReservation;
import com.autoworld.vehiclerental.entity.VerificationAgence;
import com.autoworld.vehiclerental.repository.ReservationRepository;
import com.autoworld.vehiclerental.repository.VehiculeLocationRepository;
import com.autoworld.vehiclerental.repository.VerificationAgenceRepository;

@Service
public class VerificationAgenceService {

	private static final Logger LOGGER = LoggerFactory.getLogger(VerificationAgenceService.class);
	private final VehiculeLocationRepository vehiculeRepository;
	private final VerificationAgenceRepository verificationRepository;
	private final ReservationRepository reservationRepository;

	public VerificationAgenceService(VehiculeLocationRepository vehiculeRepository,
			VerificationAgenceRepository verificationRepository, ReservationRepository reservationRepository) {
		this.vehiculeRepository = vehiculeRepository;
		this.verificationRepository = verificationRepository;
		this.reservationRepository = reservationRepository;
	}

	/**
	 * Decision de MS5 (evenement professional.verified). Une agence suspendue disparait de la recherche
	 * et n'accepte plus de reservation ; ses reservations non payees sont annulees. Les reservations deja
	 * payees sont conservees : le client peut changer de vehicule ou annuler avec remboursement.
	 */
	@Transactional
	public void actualiserSiConnue(Long agenceId, boolean verifiee) {
		if (!vehiculeRepository.existsByAgenceId(agenceId)) {
			return;
		}
		VerificationAgence verification = verificationRepository.findByAgenceId(agenceId)
				.orElseGet(() -> new VerificationAgence(agenceId, verifiee));
		verification.setVerifiee(verifiee);
		verificationRepository.save(verification);
		if (!verifiee) {
			var enAttente = reservationRepository.findByVehiculeAgenceIdAndStatut(agenceId,
					StatutReservation.EN_ATTENTE_PAIEMENT);
			enAttente.forEach(Reservation::annuler);
			LOGGER.info("Agence {} suspendue par MS5 : {} réservation(s) non payée(s) annulée(s)",
					agenceId, enAttente.size());
		}
	}

	/** Vrai si MS5 a signale que l'agence n'est plus verifiee (statut inconnu : non suspendue). */
	@Transactional(readOnly = true)
	public boolean estSuspendue(Long agenceId) {
		return verificationRepository.findByAgenceId(agenceId).map(v -> !v.isVerifiee()).orElse(false);
	}

	@Transactional(readOnly = true)
	public Set<Long> agencesSuspendues() {
		return verificationRepository.findByVerifieeFalse().stream()
				.map(VerificationAgence::getAgenceId).collect(Collectors.toSet());
	}
}
