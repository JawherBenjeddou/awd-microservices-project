package com.autoworld.vehiclerental.messaging;

public record PaymentCompletedEvent(Long reservationId, Long paiementId) {
}
