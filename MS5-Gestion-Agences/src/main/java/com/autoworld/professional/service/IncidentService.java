package com.autoworld.professional.service;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.autoworld.professional.entity.Agence;
import com.autoworld.professional.entity.IncidentDommage;
import com.autoworld.professional.entity.StatutVerification;
import com.autoworld.professional.messaging.AgenceDomainEvent;
import com.autoworld.professional.messaging.DamageReportedEvent;
import com.autoworld.professional.messaging.ProfessionalVerifiedEvent;
import com.autoworld.professional.repository.AgenceRepository;
import com.autoworld.professional.repository.IncidentDommageRepository;

@Service
public class IncidentService {

	private static final Logger LOGGER = LoggerFactory.getLogger(IncidentService.class);

	private final AgenceRepository agenceRepository;
	private final IncidentDommageRepository incidentRepository;
	private final ApplicationEventPublisher events;
	private final int seuil;
	private final String verifiedRoutingKey;

	public IncidentService(AgenceRepository agenceRepository, IncidentDommageRepository incidentRepository,
			ApplicationEventPublisher events,
			@Value("${autoworld.agency.incident-threshold}") int seuil,
			@Value("${autoworld.messaging.routing.professional-verified}") String verifiedRoutingKey) {
		this.agenceRepository = agenceRepository;
		this.incidentRepository = incidentRepository;
		this.events = events;
		this.seuil = seuil;
		this.verifiedRoutingKey = verifiedRoutingKey;
	}

	/** Enregistre le dommage (une seule fois par reservation) et suspend l'agence au-dela du seuil. */
	@Transactional
	public void enregistrer(DamageReportedEvent event) {
		if (incidentRepository.existsByReservationId(event.reservationId())) {
			LOGGER.info("Incident deja enregistre pour la reservation {} : message ignore", event.reservationId());
			return;
		}
		Agence agence = agenceRepository.findById(event.agenceId()).orElse(null);
		if (agence == null) {
			LOGGER.warn("Dommage recu pour une agence inconnue de MS5 : {}", event.agenceId());
			return;
		}
		incidentRepository.save(new IncidentDommage(event.reservationId(), agence.getId(), event.vehiculeId(),
				event.dommages(), event.occurredAt()));
		long ouverts = incidentRepository.countByAgenceIdAndTraiteFalse(agence.getId());
		LOGGER.info("Agence {} : {} incident(s) ouvert(s), seuil {}", agence.getId(), ouverts, seuil);

		if (ouverts >= seuil && agence.getStatut() == StatutVerification.VERIFIEE) {
			agence.setStatut(StatutVerification.SUSPENDUE);
			agenceRepository.save(agence);
			events.publishEvent(new AgenceDomainEvent(verifiedRoutingKey,
					new ProfessionalVerifiedEvent(agence.getId(), false)));
			LOGGER.warn("Agence {} SUSPENDUE apres {} dommages", agence.getId(), ouverts);
		}
	}

	@Transactional(readOnly = true)
	public List<IncidentDommage> lister(Long agenceId) {
		return incidentRepository.findByAgenceId(agenceId);
	}
}
