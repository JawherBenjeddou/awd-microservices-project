package com.autoworld.vehiclerental.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.annotation.RabbitListener;

import com.autoworld.vehiclerental.service.VerificationAgenceService;

/** Message reel de MS5 : son en-tete __TypeId__ nomme une classe Java que MS2 ne connait pas. */
class ProfessionalVerifiedListenerTests {

	@Test
	void readsTheMessageOfMs5DespiteItsJavaTypeHeader() {
		VerificationAgenceService service = mock(VerificationAgenceService.class);
		Method ecouteur = Arrays.stream(ProfessionalVerifiedListener.class.getDeclaredMethods())
				.filter(methode -> methode.isAnnotationPresent(RabbitListener.class)).findFirst().orElseThrow();
		MessageProperties properties = new MessageProperties();
		properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
		properties.setHeader("__TypeId__", "com.autoworld.profile.messaging.event.ProfessionalVerifiedEvent");
		// Spring AMQP transmet ainsi le type du parametre de l'ecouteur au convertisseur
		properties.setInferredArgumentType(ecouteur.getGenericParameterTypes()[0]);
		String json = "{\"proId\":3,\"keycloakId\":\"kc\",\"type\":\"AGENCE_LOCATION\","
				+ "\"raisonSociale\":\"AutoLoc Tunis\",\"statut\":\"SUSPENDU\",\"verified\":false,"
				+ "\"occurredAt\":\"2026-12-30T20:54:06Z\"}";

		Object event = new RabbitListenersConfiguration().rabbitMessageConverter()
				.fromMessage(new Message(json.getBytes(StandardCharsets.UTF_8), properties));

		assertEquals(new ProfessionalVerifiedEvent(3L, false), event);
		new ProfessionalVerifiedListener(service).onMessage((ProfessionalVerifiedEvent) event);
		verify(service).actualiserSiConnue(3L, false);
	}
}
