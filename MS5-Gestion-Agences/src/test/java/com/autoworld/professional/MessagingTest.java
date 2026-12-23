package com.autoworld.professional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.ApplicationEventPublisher;

import com.autoworld.professional.entity.Agence;
import com.autoworld.professional.entity.IncidentDommage;
import com.autoworld.professional.entity.StatutVerification;
import com.autoworld.professional.messaging.AgenceDomainEvent;
import com.autoworld.professional.messaging.AgenceEventPublisher;
import com.autoworld.professional.messaging.DamageReportedEvent;
import com.autoworld.professional.messaging.DamageReportedListener;
import com.autoworld.professional.messaging.ProfessionalVerifiedEvent;
import com.autoworld.professional.repository.AgenceRepository;
import com.autoworld.professional.repository.IncidentDommageRepository;
import com.autoworld.professional.service.IncidentService;

import tools.jackson.databind.json.JsonMapper;

class MessagingTest {

	private final DamageReportedEvent dommage = new DamageReportedEvent(10L, 5L, 1L, "client", "rayure", null,
			Instant.now());

	@Test
	void publisherEnvoieSurExchange() {
		RabbitTemplate template = mock(RabbitTemplate.class);
		Object payload = new ProfessionalVerifiedEvent(1L, true);

		new AgenceEventPublisher(template, "autoworld.events")
				.publier(new AgenceDomainEvent("professional.verified", payload));

		verify(template).convertAndSend("autoworld.events", "professional.verified", payload);
	}

	@Test
	void seuilAtteintSuspendLAgenceEtPrevientMs2() {
		AgenceRepository agences = mock(AgenceRepository.class);
		IncidentDommageRepository incidents = mock(IncidentDommageRepository.class);
		ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
		Agence agence = new Agence();
		agence.setId(1L);
		agence.setStatut(StatutVerification.VERIFIEE);
		when(agences.findById(1L)).thenReturn(Optional.of(agence));
		when(incidents.countByAgenceIdAndTraiteFalse(1L)).thenReturn(3L);

		new IncidentService(agences, incidents, events, 3, "professional.verified").enregistrer(dommage);

		assertEquals(StatutVerification.SUSPENDUE, agence.getStatut());
		verify(events).publishEvent(
				new AgenceDomainEvent("professional.verified", new ProfessionalVerifiedEvent(1L, false)));
	}

	@Test
	void messageRecuDeuxFoisNEstEnregistreQuUneFois() {
		IncidentDommageRepository incidents = mock(IncidentDommageRepository.class);
		when(incidents.existsByReservationId(10L)).thenReturn(true);

		new IncidentService(mock(AgenceRepository.class), incidents, mock(ApplicationEventPublisher.class), 3,
				"professional.verified").enregistrer(dommage);

		verify(incidents, never()).save(any(IncidentDommage.class));
	}

	@Test
	void listenerRejetteUnJsonInvalide() {
		DamageReportedListener listener = new DamageReportedListener(JsonMapper.builder().build(),
				mock(IncidentService.class));
		Message message = new Message("pas du json".getBytes(StandardCharsets.UTF_8), new MessageProperties());

		assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.onMessage(message));
	}

	@Test
	void listenerTransmetUnMessageDeMs2() {
		IncidentService service = mock(IncidentService.class);
		String json = "{\"reservationId\":10,\"vehiculeId\":5,\"agenceId\":1,\"clientId\":\"client\","
				+ "\"dommages\":\"rayure\",\"photosUrl\":null,\"occurredAt\":\"2026-12-11T10:00:00Z\"}";

		new DamageReportedListener(JsonMapper.builder().build(), service)
				.onMessage(new Message(json.getBytes(StandardCharsets.UTF_8), new MessageProperties()));

		verify(service).enregistrer(new DamageReportedEvent(10L, 5L, 1L, "client", "rayure", null,
				Instant.parse("2026-12-11T10:00:00Z")));
	}
}
