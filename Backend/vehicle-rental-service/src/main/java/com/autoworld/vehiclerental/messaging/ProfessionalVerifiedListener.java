package com.autoworld.vehiclerental.messaging;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.autoworld.vehiclerental.service.VerificationAgenceService;

@Component
@ConditionalOnProperty(name = "autoworld.messaging.enabled", havingValue = "true", matchIfMissing = true)
public class ProfessionalVerifiedListener {

	private final VerificationAgenceService verificationAgenceService;

	public ProfessionalVerifiedListener(VerificationAgenceService verificationAgenceService) {
		this.verificationAgenceService = verificationAgenceService;
	}

	/**
	 * Le parametre est l'evenement de MS2, pas un Message brut : MS5 joint a son message le nom de sa
	 * propre classe Java (en-tete __TypeId__), et le convertisseur la refuserait. Le type du parametre
	 * est prioritaire sur cet en-tete.
	 */
	@RabbitListener(queues = "${" + MessagingConstants.VERIFIED_QUEUE_PROPERTY + "}")
	public void onMessage(ProfessionalVerifiedEvent event) {
		verificationAgenceService.actualiserSiConnue(event.agenceId(), event.verified());
	}
}
