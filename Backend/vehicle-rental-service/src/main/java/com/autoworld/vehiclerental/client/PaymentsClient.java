package com.autoworld.vehiclerental.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "${autoworld.services.payments.name:interaction-service}",
		url = "${autoworld.services.payments.url:}", fallback = PaymentsClientFallback.class)
public interface PaymentsClient {

	@PostMapping("/api/payments")
	PaymentResponse initier(@RequestBody PaymentRequest request);

	/** Statut d'un paiement (detail enrichi d'une reservation). */
	@GetMapping("/api/payments/{id}")
	PaymentStatusResponse statut(@PathVariable("id") Long paiementId);

	/** Remboursement d'un paiement (annulation d'une reservation deja payee). */
	@PostMapping("/api/payments/{id}/refund")
	PaymentRefundResponse rembourser(@PathVariable("id") Long paiementId);
}
