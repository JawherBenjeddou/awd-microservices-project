package com.autoworld.vehiclerental.service;

import org.springframework.stereotype.Service;

import com.autoworld.vehiclerental.client.PaymentRefundResponse;
import com.autoworld.vehiclerental.client.PaymentRequest;
import com.autoworld.vehiclerental.client.PaymentResponse;
import com.autoworld.vehiclerental.client.PaymentStatusResponse;
import com.autoworld.vehiclerental.client.PaymentsClient;
import com.autoworld.vehiclerental.entity.Reservation;
import com.autoworld.vehiclerental.exception.ServiceUnavailableException;
import com.autoworld.vehiclerental.repository.ReservationRepository;

@Service
public class PaymentInitiationService {

	private final PaymentsClient paymentsClient;
	private final ReservationRepository reservationRepository;

	public PaymentInitiationService(PaymentsClient paymentsClient,
			ReservationRepository reservationRepository) {
		this.paymentsClient = paymentsClient;
		this.reservationRepository = reservationRepository;
	}

	public void initier(Reservation reservation) {
		if (reservation.getId() == null) {
			throw new IllegalStateException("La réservation doit être persistée avant le paiement");
		}
		PaymentRequest request = new PaymentRequest(reservation.getId(), reservation.getClientId(),
				reservation.getMontantTotal(), reservation.getVehicule().getTarif().getCaution(),
				"Location véhicule " + reservation.getVehicule().getId());
		PaymentResponse response = paymentsClient.initier(request);
		if (response == null || response.paiementId() == null) {
			throw new ServiceUnavailableException("MS6 n'a pas retourné d'identifiant de paiement");
		}
		reservation.setPaiementId(response.paiementId());
		reservationRepository.save(reservation);
	}

	/**
	 * Rembourse le paiement (MS6) si la reservation a ete payee. Sans paiement complet : aucun appel.
	 * Leve ServiceUnavailableException si MS6 est injoignable ou ne confirme pas.
	 */
	public void rembourser(Reservation reservation) {
		if (!reservation.isPaiementComplete() || reservation.getPaiementId() == null) {
			return;
		}
		PaymentRefundResponse response = paymentsClient.rembourser(reservation.getPaiementId());
		if (response == null) {
			throw new ServiceUnavailableException("MS6 n'a pas confirmé le remboursement");
		}
	}

	/**
	 * Cloture le paiement ouvert dans MS6, regle ou non : MS6 le rembourse s'il est paye, l'annule sinon.
	 * Leve ServiceUnavailableException si MS6 est injoignable ou ne confirme pas.
	 */
	public void cloturer(Reservation reservation) {
		if (reservation.getPaiementId() == null) {
			return;
		}
		if (paymentsClient.rembourser(reservation.getPaiementId()) == null) {
			throw new ServiceUnavailableException("MS6 n'a pas confirmé la clôture du paiement");
		}
	}

	/** Statut d'un paiement aupres de MS6 (ServiceUnavailableException si indisponible). */
	public PaymentStatusResponse consulterStatut(Long paiementId) {
		return paymentsClient.statut(paiementId);
	}
}
