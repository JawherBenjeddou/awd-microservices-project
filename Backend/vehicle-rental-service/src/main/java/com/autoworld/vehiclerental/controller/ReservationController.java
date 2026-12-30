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

import com.autoworld.vehiclerental.dto.ChangementVehiculeRequest;
import com.autoworld.vehiclerental.dto.DecisionRequest;
import com.autoworld.vehiclerental.dto.DossierLocationResponse;
import com.autoworld.vehiclerental.dto.EtatDesLieuxRequest;
import com.autoworld.vehiclerental.dto.EtatDesLieuxResponse;
import com.autoworld.vehiclerental.dto.ReservationRequest;
import com.autoworld.vehiclerental.dto.ReservationResponse;
import com.autoworld.vehiclerental.entity.EtatDesLieux;
import com.autoworld.vehiclerental.entity.Reservation;
import com.autoworld.vehiclerental.exception.ForbiddenOperationException;
import com.autoworld.vehiclerental.mapper.LocationMapper;
import com.autoworld.vehiclerental.security.AgenceAccess;
import com.autoworld.vehiclerental.security.CurrentUser;
import com.autoworld.vehiclerental.service.DossierLocationService;
import com.autoworld.vehiclerental.service.ReservationService;
import com.autoworld.vehiclerental.service.VehiculeLocationService;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.DeleteMapping;

@RestController
@RequestMapping("/api/bookings")
@Tag(name = "Réservations", description = "CRUD réservations, décision et états des lieux")
public class ReservationController {

	private final ReservationService service;
	private final LocationMapper mapper;
	private final AgenceAccess agenceAccess;
	private final DossierLocationService dossierService;
	private final VehiculeLocationService vehiculeService;

	public ReservationController(ReservationService service, LocationMapper mapper, AgenceAccess agenceAccess,
			DossierLocationService dossierService, VehiculeLocationService vehiculeService) {
		this.service = service;
		this.mapper = mapper;
		this.agenceAccess = agenceAccess;
		this.dossierService = dossierService;
		this.vehiculeService = vehiculeService;
	}

	/** Lire ou annuler une reservation : son client, l'agence du vehicule ou un administrateur. */
	private void verifierAcces(Reservation reservation) {
		if (!CurrentUser.authenticated() || CurrentUser.admin()
				|| CurrentUser.clientId().equals(reservation.getClientId())) {
			return;
		}
		if (!CurrentUser.gestionnaire()) {
			throw new ForbiddenOperationException("Cette réservation appartient à un autre client");
		}
		agenceAccess.verifier(service.agenceDe(reservation.getId()));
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
		String clientId = CurrentUser.authenticated() ? CurrentUser.clientId() : request.clientId();
		if (clientId == null || clientId.isBlank()) {
			throw new IllegalArgumentException("clientId: ne doit pas être vide");
		}
		Reservation reservation = service.reserver(request.vehiculeId(), clientId,
				request.dateDebut(), request.dateFin());
		return mapper.versReponse(reservation);
	}

	@GetMapping
	@Operation(summary = "Lister toutes les réservations (CRUD Read All)")
	@ApiResponse(responseCode = "200", description = "Liste des réservations")
	public List<ReservationResponse> listerToutes(@RequestParam(required = false) String clientId) {
		// Client : ses reservations. Agence : celles de son parc. Administrateur (ou sans securite) : toutes.
		List<Reservation> reservations;
		if (CurrentUser.authenticated() && !CurrentUser.gestionnaire()) {
			reservations = service.listerToutes(CurrentUser.clientId());
		}
		else {
			Long agence = agenceAccess.agenceDuCompte();
			reservations = agence == null ? service.listerToutes(clientId)
					: service.listerPourAgence(agence, clientId);
		}
		return reservations.stream().map(mapper::versReponse).toList();
	}

	@PutMapping("/{id}/decision")
	@Operation(summary = "Accepter ou refuser une réservation")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Décision appliquée"),
			@ApiResponse(responseCode = "404", description = "Réservation introuvable", content = @Content),
			@ApiResponse(responseCode = "409", description = "Paiement incomplet ou transition interdite", content = @Content)
	})
	public ReservationResponse decider(@PathVariable Long id, @Valid @RequestBody DecisionRequest request) {
		agenceAccess.verifier(service.agenceDe(id));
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
		agenceAccess.verifier(service.agenceDe(id));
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
		agenceAccess.verifier(service.agenceDe(id));
		EtatDesLieux etat = service.checkout(id, request.kilometrage(), request.niveauCarburant(),
				request.dommages(), request.photosUrl());
		return mapper.versReponse(etat, id);
	}

	@GetMapping("/history")
	@Operation(summary = "Consulter l'historique des locations d'un client")
	@ApiResponse(responseCode = "200", description = "Historique des réservations")
	public List<ReservationResponse> historique(@RequestParam(required = false) String clientId) {
		// Historique du compte connecte ; seul un administrateur (ou un appel sans securite) choisit le client
		String client = CurrentUser.authenticated() && !CurrentUser.admin() ? CurrentUser.clientId() : clientId;
		if (client == null || client.isBlank()) {
			client = CurrentUser.clientId();
		}
		if (client == null) {
			throw new IllegalArgumentException("clientId: obligatoire");
		}
		return service.historique(client).stream().map(mapper::versReponse).toList();
	}

	@GetMapping("/{id}")
	@Operation(summary = "Obtenir une réservation par ID (CRUD Read One)")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Réservation trouvée"),
			@ApiResponse(responseCode = "404", description = "Réservation introuvable", content = @Content)
	})
	public ReservationResponse obtenir(@PathVariable Long id) {
		Reservation reservation = service.obtenir(id);
		verifierAcces(reservation);
		return mapper.versReponse(reservation);
	}

	@GetMapping("/{id}/details")
	@Operation(summary = "Dossier complet : réservation, agence (MS5) et paiement (MS6)",
			description = "Deux appels OpenFeign. Un service arrêté laisse son champ vide, avec un avertissement.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Dossier, avec la prochaine étape du client"),
			@ApiResponse(responseCode = "403", description = "Réservation d'un autre client", content = @Content),
			@ApiResponse(responseCode = "404", description = "Réservation introuvable", content = @Content)
	})
	public DossierLocationResponse dossier(@PathVariable Long id) {
		verifierAcces(service.obtenir(id));
		return dossierService.consulter(id);
	}

	@PutMapping("/{id}/vehicle")
	@Operation(summary = "Changer de véhicule avant le départ (MS5 vérifie l'agence, MS6 refait le paiement)",
			description = "Mêmes dates. L'ancien paiement est remboursé ou annulé, le nouveau montant est à payer.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Véhicule changé, réservation en attente de paiement"),
			@ApiResponse(responseCode = "404", description = "Réservation ou véhicule introuvable", content = @Content),
			@ApiResponse(responseCode = "409", description = "Location commencée, véhicule indisponible ou agence non vérifiée", content = @Content),
			@ApiResponse(responseCode = "503", description = "MS5 ou MS6 indisponible : rien n'est modifié", content = @Content)
	})
	public ReservationResponse changerVehicule(@PathVariable Long id,
			@Valid @RequestBody ChangementVehiculeRequest request) {
		Reservation reservation = service.obtenir(id);
		verifierAcces(reservation);
		// Une agence ne propose que son propre parc ; le client choisit parmi toutes les agences verifiees
		if (CurrentUser.gestionnaire() && !CurrentUser.admin()
				&& !CurrentUser.clientId().equals(reservation.getClientId())) {
			agenceAccess.verifier(vehiculeService.obtenir(request.vehiculeId()).getAgenceId());
		}
		return mapper.versReponse(dossierService.changerVehicule(id, request.vehiculeId()));
	}

	@DeleteMapping("/{id}")
	@Operation(summary = "Annuler une réservation (CRUD Delete/Cancel)")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Réservation annulée"),
			@ApiResponse(responseCode = "404", description = "Réservation introuvable", content = @Content),
			@ApiResponse(responseCode = "409", description = "Transition interdite pour ce statut", content = @Content)
	})
	public ReservationResponse annuler(@PathVariable Long id) {
		verifierAcces(service.obtenir(id));
		return mapper.versReponse(service.annuler(id));
	}
}
