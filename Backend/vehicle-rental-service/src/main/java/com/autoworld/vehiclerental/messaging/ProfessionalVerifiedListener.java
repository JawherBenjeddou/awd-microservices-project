package com.autoworld.vehiclerental.messaging;

import java.io.IOException;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.autoworld.vehiclerental.service.VerificationAgenceService;

import tools.jackson.databind.ObjectMapper;

@Component
@ConditionalOnProperty(name = "autoworld.messaging.enabled", havingValue = "true", matchIfMissing = true)
public class ProfessionalVerifiedListener {

	private final ObjectMapper objectMapper;
	private final VerificationAgenceService verificationAgenceService;

	public ProfessionalVerifiedListener(ObjectMapper objectMapper,
			VerificationAgenceService verificationAgenceService) {
		this.objectMapper = objectMapper;
		this.verificationAgenceService = verificationAgenceService;
	}

	@RabbitListener(queues = "${" + MessagingConstants.VERIFIED_QUEUE_PROPERTY + "}")
	public void onMessage(Message message) throws IOException {
		ProfessionalVerifiedEvent event = objectMapper.readValue(message.getBody(), ProfessionalVerifiedEvent.class);
		verificationAgenceService.actualiserSiConnue(event.agenceId(), event.verified());
	}
}
