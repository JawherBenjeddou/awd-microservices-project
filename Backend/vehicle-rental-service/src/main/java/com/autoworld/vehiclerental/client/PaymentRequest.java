package com.autoworld.vehiclerental.client;

import java.math.BigDecimal;

public record PaymentRequest(Long reservationId, String clientId, BigDecimal montantLocation,
		BigDecimal caution, String description) {
}
