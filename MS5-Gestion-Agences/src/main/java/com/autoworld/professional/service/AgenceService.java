package com.autoworld.professional.service;

import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.autoworld.professional.dto.AgenceRequest;
import com.autoworld.professional.entity.Agence;
import com.autoworld.professional.entity.IncidentDommage;
import com.autoworld.professional.entity.StatutVerification;
import com.autoworld.professional.exception.ConflictException;
import com.autoworld.professional.exception.ResourceNotFoundException;
import com.autoworld.professional.messaging.AgenceDomainEvent;
import com.autoworld.professional.messaging.AgenceLifecycleEvent;
import com.autoworld.professional.messaging.ProfessionalVerifiedEvent;
import com.autoworld.professional.repository.AgenceRepository;
import com.autoworld.professional.repository.IncidentDommageRepository;

@Service
@Transactional
public class AgenceService {

	private static final Logger LOGGER = LoggerFactory.getLogger(AgenceService.class);

	private final AgenceRepository agenceRepository;
	private final IncidentDommageRepository incidentRepository;
	private final FlotteService flotteService;
	private final ApplicationEventPublisher events;
	private final String verifiedRoutingKey;

	public AgenceService(AgenceRepository agenceRepository, IncidentDommageRepository incidentRepository,
			FlotteService flotteService, ApplicationEventPublisher events,
			@Value("${autoworld.messaging.routing.professional-verified}") String verifiedRoutingKey) {
		this.agenceRepository = agenceRepository;
		this.incidentRepository = incidentRepository;
		this.flotteService = flotteService;
		this.events = events;
		this.verifiedRoutingKey = verifiedRoutingKey;
	}

	public Agence creer(AgenceRequest request) {
		if (agenceRepository.existsByEmailIgnoreCase(request.email())) {
			throw new ConflictException("Une agence utilise deja l'email " + request.email());
		}
		Agence agence = new Agence();
		appliquer(agence, request);
		Agence creee = agenceRepository.save(agence);
		publierCycle("agency.created", creee);
		return creee;
	}

	@Transactional(readOnly = true)
	public List<Agence> lister() {
		return agenceRepository.findAll();
	}

	@Transactional(readOnly = true)
	public Agence obtenir(Long id) {
		return trouver(id);
	}

	/** Contrat MS2 : agence inconnue = false (et non 404, sinon MS2 declenche son fallback). */
	@Transactional(readOnly = true)
	public boolean estValide(Long id) {
		boolean valide = agenceRepository.findById(id).map(Agence::estValide).orElse(false);
		LOGGER.info("[SYNC] Verification de l'agence {} demandee : {}", id, valide);
		return valide;
	}

	public Agence modifier(Long id, AgenceRequest request) {
		Agence agence = trouver(id);
		if (agenceRepository.existsByEmailIgnoreCaseAndIdNot(request.email(), id)) {
			throw new ConflictException("Une agence utilise deja l'email " + request.email());
		}
		appliquer(agence, request);
		return agenceRepository.save(agence);
	}

	public Agence changerVerification(Long id, StatutVerification statut) {
		Agence agence = trouver(id);
		agence.setStatut(statut);
		if (statut == StatutVerification.VERIFIEE) {
			// Nouvelle verification : les anciens incidents sont clos
			incidentRepository.findByAgenceIdAndTraiteFalse(id).forEach(IncidentDommage::marquerTraite);
		}
		Agence enregistree = agenceRepository.save(agence);
		publierVerification(id, enregistree.estValide());
		return enregistree;
	}

	public Agence changerActivation(Long id, boolean active) {
		Agence agence = trouver(id);
		agence.setActive(active);
		Agence enregistree = agenceRepository.save(agence);
		publierCycle(active ? "agency.activated" : "agency.deactivated", enregistree);
		publierVerification(id, enregistree.estValide());
		return enregistree;
	}

	/** Suppression refusee tant que MS2 possede des vehicules actifs pour l'agence. */
	public void supprimer(Long id) {
		Agence agence = trouver(id);
		int actifs = flotteService.flotte(id, true).size();
		if (actifs > 0) {
			throw new ConflictException("Suppression refusee : " + actifs + " vehicule(s) actif(s) dans MS2");
		}
		incidentRepository.deleteAll(incidentRepository.findByAgenceId(id));
		agenceRepository.delete(agence);
		publierCycle("agency.deleted", agence);
		publierVerification(id, false);
	}

	private Agence trouver(Long id) {
		return agenceRepository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Agence " + id + " introuvable"));
	}

	private void appliquer(Agence agence, AgenceRequest request) {
		agence.setNom(request.nom());
		agence.setVille(request.ville());
		agence.setAdresse(request.adresse());
		agence.setTelephone(request.telephone());
		agence.setEmail(request.email());
	}

	private void publierVerification(Long agenceId, boolean valide) {
		events.publishEvent(new AgenceDomainEvent(verifiedRoutingKey,
				new ProfessionalVerifiedEvent(agenceId, valide)));
	}

	private void publierCycle(String routingKey, Agence agence) {
		events.publishEvent(new AgenceDomainEvent(routingKey,
				new AgenceLifecycleEvent(agence.getId(), agence.getNom(), agence.getVille(), Instant.now())));
	}
}
