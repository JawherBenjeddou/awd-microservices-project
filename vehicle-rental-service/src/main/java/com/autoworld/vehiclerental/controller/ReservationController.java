package com.autoworld.vehiclerental.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.autoworld.vehiclerental.dto.DecisionRequest;
import com.autoworld.vehiclerental.dto.EtatDesLieuxRequest;
import com.autoworld.vehiclerental.dto.EtatDesLieuxResponse;
import com.autoworld.vehiclerental.dto.ReservationRequest;
import com.autoworld.vehiclerental.dto.ReservationResponse;
import com.autoworld.vehiclerental.entity.EtatDesLieux;
import com.autoworld.vehiclerental.entity.Reservation;
import com.autoworld.vehiclerental.mapper.LocationMapper;
import com.autoworld.vehiclerental.service.ReservationService;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.DeleteMapping;

@RestController
@RequestMapping("/api/bookings")
@Tag(name = "Réservations", description = "CRUD réservations, décision et états des lieux")
public class ReservationController {

	private final ReservationService service;
	private final LocationMapper mapper;

	public ReservationController(ReservationService service, LocationMapper mapper) {
		this.service = service;
		this.mapper = mapper;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Réserver un véhicule (CRUD Create)")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "Réservation créée en attente de paiement"),
			@ApiResponse(responseCode = "400", description = "Requête ou dates invalides", content = @Content),
			@ApiResponse(responseCode = "404", description = "Véhicule introuvable", content = @Content),
			@ApiResponse(responseCode = "409", description = "Véhicule indisponible ou sans tarif", content = @Content)
	})
	public ReservationResponse reserver(@Valid @RequestBody ReservationRequest request) {
		Reservation reservation = service.reserver(request.vehiculeId(), request.clientId(),
				request.dateDebut(), request.dateFin());
		return mapper.versReponse(reservation);
	}

	@GetMapping
	@Operation(summary = "Lister toutes les réservations (CRUD Read All)")
	@ApiResponse(responseCode = "200", description = "Liste des réservations")
	public List<ReservationResponse> listerToutes(@RequestParam(required = false) String clientId) {
		return service.listerToutes(clientId).stream().map(mapper::versReponse).toList();
	}

	@PutMapping("/{id}/decision")
	@Operation(summary = "Accepter ou refuser une réservation")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Décision appliquée"),
			@ApiResponse(responseCode = "404", description = "Réservation introuvable", content = @Content),
			@ApiResponse(responseCode = "409", description = "Paiement incomplet ou transition interdite", content = @Content)
	})
	public ReservationResponse decider(@PathVariable Long id, @Valid @RequestBody DecisionRequest request) {
		return mapper.versReponse(service.decider(id, request.decision()));
	}

	@PostMapping("/{id}/checkin")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Enregistrer l'état des lieux de départ")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "Départ enregistré et contrat signé"),
			@ApiResponse(responseCode = "400", description = "État des lieux invalide", content = @Content),
			@ApiResponse(responseCode = "404", description = "Réservation introuvable", content = @Content),
			@ApiResponse(responseCode = "409", description = "Réservation non confirmée ou départ déjà enregistré", content = @Content)
	})
	public EtatDesLieuxResponse checkin(@PathVariable Long id, @Valid @RequestBody EtatDesLieuxRequest request) {
		EtatDesLieux etat = service.checkin(id, request.kilometrage(), request.niveauCarburant(),
				request.dommages(), request.photosUrl());
		return mapper.versReponse(etat, id);
	}

	@PostMapping("/{id}/checkout")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Enregistrer l'état des lieux de retour")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "Retour enregistré"),
			@ApiResponse(responseCode = "400", description = "État des lieux invalide", content = @Content),
			@ApiResponse(responseCode = "404", description = "Réservation introuvable", content = @Content),
			@ApiResponse(responseCode = "409", description = "Réservation non en cours ou retour déjà enregistré", content = @Content)
	})
	public EtatDesLieuxResponse checkout(@PathVariable Long id, @Valid @RequestBody EtatDesLieuxRequest request) {
		EtatDesLieux etat = service.checkout(id, request.kilometrage(), request.niveauCarburant(),
				request.dommages(), request.photosUrl());
		return mapper.versReponse(etat, id);
	}

	@GetMapping("/history")
	@Operation(summary = "Consulter l'historique des locations d'un client")
	@ApiResponse(responseCode = "200", description = "Historique des réservations")
	public List<ReservationResponse> historique(@RequestParam String clientId) {
		return service.historique(clientId).stream().map(mapper::versReponse).toList();
	}

	@GetMapping("/{id}")
	@Operation(summary = "Obtenir une réservation par ID (CRUD Read One)")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Réservation trouvée"),
			@ApiResponse(responseCode = "404", description = "Réservation introuvable", content = @Content)
	})
	public ReservationResponse obtenir(@PathVariable Long id) {
		return mapper.versReponse(service.obtenir(id));
	}

	@DeleteMapping("/{id}")
	@Operation(summary = "Annuler une réservation (CRUD Delete/Cancel)")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Réservation annulée"),
			@ApiResponse(responseCode = "404", description = "Réservation introuvable", content = @Content),
			@ApiResponse(responseCode = "409", description = "Transition interdite pour ce statut", content = @Content)
	})
	public ReservationResponse annuler(@PathVariable Long id) {
		return mapper.versReponse(service.annuler(id));
	}
}
