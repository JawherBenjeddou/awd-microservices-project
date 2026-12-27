package com.autoworld.vehiclerental.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.autoworld.vehiclerental.entity.Reservation;
import com.autoworld.vehiclerental.entity.StatutReservation;
import com.autoworld.vehiclerental.exception.ServiceUnavailableException;
import com.autoworld.vehiclerental.repository.ReservationRepository;

@Component
@ConditionalOnProperty(name = "autoworld.payments.retry-enabled", havingValue = "true", matchIfMissing = true)
public class PaymentRetryScheduler {

	private static final Logger LOGGER = LoggerFactory.getLogger(PaymentRetryScheduler.class);
	private final ReservationRepository reservationRepository;
	private final PaymentInitiationService paymentInitiationService;

	public PaymentRetryScheduler(ReservationRepository reservationRepository,
			PaymentInitiationService paymentInitiationService) {
		this.reservationRepository = reservationRepository;
		this.paymentInitiationService = paymentInitiationService;
	}

	@Scheduled(fixedDelayString = "${autoworld.payments.retry-delay-ms:60000}")
	public void retryPendingPayments() {
		for (Reservation reservation : reservationRepository.findByPaiementIdIsNullAndStatut(
				StatutReservation.EN_ATTENTE_PAIEMENT)) {
			try {
				paymentInitiationService.initier(reservation);
			}
			catch (ServiceUnavailableException exception) {
				LOGGER.warn("Nouvelle tentative de paiement différée pour la réservation {}: {}",
						reservation.getId(), exception.getMessage());
			}
		}
	}
}
