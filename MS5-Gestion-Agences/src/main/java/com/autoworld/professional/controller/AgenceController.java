package com.autoworld.professional.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.autoworld.professional.client.VehiculeLocationDto;
import com.autoworld.professional.dto.AgenceRequest;
import com.autoworld.professional.dto.AgenceResponse;
import com.autoworld.professional.dto.VerificationRequest;
import com.autoworld.professional.entity.IncidentDommage;
import com.autoworld.professional.service.AgenceService;
import com.autoworld.professional.service.FlotteService;
import com.autoworld.professional.service.IncidentService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/pros")
@Tag(name = "Agences", description = "MS5 - Gestion des agences")
public class AgenceController {

	private final AgenceService agenceService;
	private final FlotteService flotteService;
	private final IncidentService incidentService;

	public AgenceController(AgenceService agenceService, FlotteService flotteService,
			IncidentService incidentService) {
		this.agenceService = agenceService;
		this.flotteService = flotteService;
		this.incidentService = incidentService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Creer une agence (statut EN_ATTENTE)")
	public AgenceResponse creer(@Valid @RequestBody AgenceRequest request) {
		return AgenceResponse.depuis(agenceService.creer(request));
	}

	@GetMapping
	@Operation(summary = "Lister les agences")
	public List<AgenceResponse> lister() {
		return agenceService.lister().stream().map(AgenceResponse::depuis).toList();
	}

	@GetMapping("/{id}")
	@Operation(summary = "Consulter une agence")
	public AgenceResponse obtenir(@PathVariable Long id) {
		return AgenceResponse.depuis(agenceService.obtenir(id));
	}

	@GetMapping("/{id}/verified")
	@Operation(summary = "Appele par MS2 : l'agence est-elle verifiee et active ?")
	public Boolean verifiee(@PathVariable Long id) {
		return agenceService.estValide(id);
	}

	@PutMapping("/{id}")
	@Operation(summary = "Modifier une agence")
	public AgenceResponse modifier(@PathVariable Long id, @Valid @RequestBody AgenceRequest request) {
		return AgenceResponse.depuis(agenceService.modifier(id, request));
	}

	@PutMapping("/{id}/verification")
	@Operation(summary = "Changer le statut de verification (publie professional.verified)")
	public AgenceResponse verification(@PathVariable Long id, @Valid @RequestBody VerificationRequest request) {
		return AgenceResponse.depuis(agenceService.changerVerification(id, request.statut()));
	}

	@PutMapping("/{id}/activate")
	@Operation(summary = "Activer une agence")
	public AgenceResponse activer(@PathVariable Long id) {
		return AgenceResponse.depuis(agenceService.changerActivation(id, true));
	}

	@PutMapping("/{id}/deactivate")
	@Operation(summary = "Desactiver une agence")
	public AgenceResponse desactiver(@PathVariable Long id) {
		return AgenceResponse.depuis(agenceService.changerActivation(id, false));
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Supprimer une agence (verifie d'abord la flotte dans MS2)")
	public void supprimer(@PathVariable Long id) {
		agenceService.supprimer(id);
	}

	@GetMapping("/{id}/vehicles")
	@Operation(summary = "Flotte de l'agence (appel synchrone vers MS2)")
	public List<VehiculeLocationDto> flotte(@PathVariable Long id,
			@RequestParam(required = false) Boolean actif) {
		agenceService.obtenir(id);
		return flotteService.flotte(id, actif);
	}

	@GetMapping("/{id}/incidents")
	@Operation(summary = "Dommages recus de MS2 par RabbitMQ")
	public List<IncidentDommage> incidents(@PathVariable Long id) {
		agenceService.obtenir(id);
		return incidentService.lister(id);
	}
}
