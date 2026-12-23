package com.autoworld.professional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import com.autoworld.professional.client.VehiculeLocationDto;
import com.autoworld.professional.entity.Agence;
import com.autoworld.professional.entity.StatutVerification;
import com.autoworld.professional.exception.ConflictException;
import com.autoworld.professional.messaging.AgenceDomainEvent;
import com.autoworld.professional.messaging.ProfessionalVerifiedEvent;
import com.autoworld.professional.repository.AgenceRepository;
import com.autoworld.professional.repository.IncidentDommageRepository;
import com.autoworld.professional.service.AgenceService;
import com.autoworld.professional.service.FlotteService;

class AgenceServiceTest {

	private AgenceRepository repository;
	private FlotteService flotte;
	private ApplicationEventPublisher events;
	private AgenceService service;
	private Agence agence;

	@BeforeEach
	void setUp() {
		repository = mock(AgenceRepository.class);
		flotte = mock(FlotteService.class);
		events = mock(ApplicationEventPublisher.class);
		service = new AgenceService(repository, mock(IncidentDommageRepository.class), flotte, events,
				"professional.verified");
		agence = new Agence();
		agence.setId(1L);
		when(repository.findById(1L)).thenReturn(Optional.of(agence));
		when(repository.save(agence)).thenReturn(agence);
	}

	@Test
	void agenceValideSeulementSiVerifieeEtActive() {
		assertFalse(service.estValide(1L));
		agence.setStatut(StatutVerification.VERIFIEE);
		assertTrue(service.estValide(1L));
		agence.setActive(false);
		assertFalse(service.estValide(1L));
	}

	@Test
	void agenceInconnueEstInvalide() {
		assertFalse(service.estValide(99L));
	}

	@Test
	void verificationPublieLeContratAttenduParMs2() {
		service.changerVerification(1L, StatutVerification.VERIFIEE);

		ArgumentCaptor<AgenceDomainEvent> captor = ArgumentCaptor.forClass(AgenceDomainEvent.class);
		verify(events).publishEvent(captor.capture());
		org.junit.jupiter.api.Assertions.assertEquals("professional.verified", captor.getValue().routingKey());
		org.junit.jupiter.api.Assertions.assertEquals(new ProfessionalVerifiedEvent(1L, true),
				captor.getValue().payload());
	}

	@Test
	void suppressionRefuseeSiMs2ADesVehiculesActifs() {
		when(flotte.flotte(1L, true))
				.thenReturn(List.of(new VehiculeLocationDto(5L, 1L, "Kia", "Rio", "Tunis", true)));

		assertThrows(ConflictException.class, () -> service.supprimer(1L));
		verify(repository, never()).delete(any(Agence.class));
	}
}
