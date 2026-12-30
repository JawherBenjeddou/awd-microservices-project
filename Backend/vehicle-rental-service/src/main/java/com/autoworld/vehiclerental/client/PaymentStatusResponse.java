package com.autoworld.vehiclerental.client;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Reponse de MS6 : GET /api/payments/{id} (PENDING, COMPLETED, REFUNDED, CANCELLED). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PaymentStatusResponse(Long paiementId, String statut, BigDecimal total, BigDecimal caution,
		String cautionStatut, String reference) {
}
