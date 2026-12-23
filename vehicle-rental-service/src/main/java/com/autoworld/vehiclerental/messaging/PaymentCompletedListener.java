package com.autoworld.vehiclerental.messaging;

import java.io.IOException;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.autoworld.vehiclerental.service.ReservationService;

import tools.jackson.databind.ObjectMapper;

@Component
@ConditionalOnProperty(name = "autoworld.messaging.enabled", havingValue = "true", matchIfMissing = true)
public class PaymentCompletedListener {

	private final ObjectMapper objectMapper;
	private final ReservationService reservationService;

	public PaymentCompletedListener(ObjectMapper objectMapper, ReservationService reservationService) {
		this.objectMapper = objectMapper;
		this.reservationService = reservationService;
	}

	@RabbitListener(queues = "${" + MessagingConstants.PAYMENT_QUEUE_PROPERTY + "}")
	public void onMessage(Message message) throws IOException {
		PaymentCompletedEvent event = objectMapper.readValue(message.getBody(), PaymentCompletedEvent.class);
		reservationService.confirmerPaiement(event.reservationId(), event.paiementId());
	}
}
