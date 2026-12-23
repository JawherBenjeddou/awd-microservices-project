package com.autoworld.vehiclerental.client;

import org.springframework.stereotype.Component;

import com.autoworld.vehiclerental.exception.ServiceUnavailableException;

@Component
public class PaymentsClientFallback implements PaymentsClient {

	@Override
	public PaymentResponse initier(PaymentRequest request) {
		throw new ServiceUnavailableException("Le service MS6 est indisponible");
	}

	@Override
	public PaymentStatusResponse statut(Long paiementId) {
		throw new ServiceUnavailableException("Le service MS6 est indisponible");
	}

	@Override
	public PaymentRefundResponse rembourser(Long paiementId) {
		throw new ServiceUnavailableException("Le service MS6 est indisponible : remboursement impossible");
	}
}
