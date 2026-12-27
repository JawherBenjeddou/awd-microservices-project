package com.autoworld.vehiclerental.controller;

import java.time.LocalDate;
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

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.autoworld.vehiclerental.client.ProfessionalProfileResponse;
import com.autoworld.vehiclerental.dto.IndisponibiliteRequest;
import com.autoworld.vehiclerental.dto.IndisponibiliteResponse;
import com.autoworld.vehiclerental.dto.TarifRequest;
import com.autoworld.vehiclerental.dto.VehiculeRequest;
import com.autoworld.vehiclerental.dto.VehiculeResponse;
import com.autoworld.vehiclerental.entity.CategorieLocation;
import com.autoworld.vehiclerental.entity.Indisponibilite;
import com.autoworld.vehiclerental.entity.Tarif;
import com.autoworld.vehiclerental.mapper.LocationMapper;
import com.autoworld.vehiclerental.security.AgenceAccess;
import com.autoworld.vehiclerental.service.VehiculeLocationService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/rentals/vehicles")
@Tag(name = "Véhicules de location", description = "CRUD complet, recherche, indisponibilités et tarifs")
public class VehiculeLocationController {

	private final VehiculeLocationService service;
	private final LocationMapper mapper;
	private final AgenceAccess agenceAccess;

	public VehiculeLocationController(VehiculeLocationService service, LocationMapper mapper,
			AgenceAccess agenceAccess) {
		this.service = service;
		this.mapper = mapper;
		this.agenceAccess = agenceAccess;
	}

	/** Un professionnel ne modifie que les vehicules de son agence (un administrateur : tous). */
	private void verifierAgenceDe(Long vehiculeId) {
		agenceAccess.verifier(service.obtenir(vehiculeId).getAgenceId());
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Publier un véhicule (CRUD Create)")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "Véhicule publié"),
			@ApiResponse(responseCode = "400", description = "Requête invalide", content = @Content),
			@ApiResponse(responseCode = "403", description = "Agence non vérifiée", content = @Content),
			@ApiResponse(responseCode = "503", description = "Service de vérification indisponible", content = @Content)
	})
	public VehiculeResponse publier(@Valid @RequestBody VehiculeRequest request) {
		agenceAccess.verifier(request.agenceId());
		return mapper.versReponse(service.publier(mapper.versEntite(request)));
	}

	@GetMapping
	@Operation(summary = "Lister tous les véhicules (CRUD Read All)")
	@ApiResponse(responseCode = "200", description = "Liste de tous les véhicules")
	public List<VehiculeResponse> listerTous(@RequestParam(required = false) Boolean actif) {
		return service.listerTous(actif).stream().map(mapper::versReponse).toList();
	}

	@GetMapping("/search")
	@Operation(summary = "Rechercher des véhicules disponibles par critères")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Véhicules disponibles"),
			@ApiResponse(responseCode = "400", description = "Dates ou paramètres invalides", content = @Content)
	})
	public List<VehiculeResponse> rechercher(@RequestParam String ville,
			@RequestParam LocalDate dateDebut, @RequestParam LocalDate dateFin,
			@RequestParam(required = false) CategorieLocation categorie) {
		return service.rechercher(ville, dateDebut, dateFin, categorie).stream()
				.map(mapper::versReponse).toList();
	}

	@PutMapping("/{id}/pricing")
	@Operation(summary = "Définir le tarif et la caution")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Tarif enregistré"),
			@ApiResponse(responseCode = "400", description = "Tarif invalide", content = @Content),
			@ApiResponse(responseCode = "404", description = "Véhicule introuvable", content = @Content)
	})
	public VehiculeResponse tarif(@PathVariable Long id, @Valid @RequestBody TarifRequest request) {
		verifierAgenceDe(id);
		Tarif tarif = new Tarif(request.prixJour(), request.prixSemaine(), request.caution(),
				request.kmInclusParJour());
		service.definirTarif(id, tarif);
		return mapper.versReponse(service.obtenir(id));
	}

	@GetMapping("/{id}")
	@Operation(summary = "Obtenir un véhicule par ID (CRUD Read One)")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Véhicule trouvé"),
			@ApiResponse(responseCode = "404", description = "Véhicule introuvable", content = @Content)
	})
	public VehiculeResponse obtenir(@PathVariable Long id) {
		return mapper.versReponse(service.obtenir(id));
	}

	@GetMapping("/{id}/agency")
	@Operation(summary = "Obtenir l'agence propriétaire du véhicule (appel synchrone MS2 → MS5)",
			description = "Lit l'agenceId du véhicule en base puis appelle MS5 (GET /api/pros/{id}) via Eureka. "
					+ "Timeouts Feign : connexion 1 s, lecture 2 s.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Agence renvoyée par MS5 (id, nom, ville, verified)"),
			@ApiResponse(responseCode = "404", description = "Véhicule introuvable, ou agence introuvable dans MS5", content = @Content),
			@ApiResponse(responseCode = "503", description = "MS5 indisponible, timeout ou circuit ouvert", content = @Content)
	})
	public ProfessionalProfileResponse agence(@PathVariable Long id) {
		return service.obtenirAgence(id);
	}

	@PutMapping("/{id}")
	@Operation(summary = "Modifier un véhicule (CRUD Update)")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Véhicule modifié"),
			@ApiResponse(responseCode = "400", description = "Requête invalide", content = @Content),
			@ApiResponse(responseCode = "404", description = "Véhicule introuvable", content = @Content)
	})
	public VehiculeResponse modifier(@PathVariable Long id, @Valid @RequestBody VehiculeRequest request) {
		verifierAgenceDe(id);
		return mapper.versReponse(service.modifier(id, mapper.versEntite(request)));
	}

	@PutMapping("/{id}/activate")
	@Operation(summary = "Réactiver un véhicule désactivé")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Véhicule réactivé"),
			@ApiResponse(responseCode = "404", description = "Véhicule introuvable", content = @Content)
	})
	public VehiculeResponse reactiver(@PathVariable Long id) {
		verifierAgenceDe(id);
		return mapper.versReponse(service.reactiver(id));
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Désactiver un véhicule (CRUD Soft Delete)")
	@ApiResponses({
			@ApiResponse(responseCode = "204", description = "Véhicule désactivé"),
			@ApiResponse(responseCode = "404", description = "Véhicule introuvable", content = @Content)
	})
	public void desactiver(@PathVariable Long id) {
		verifierAgenceDe(id);
		service.desactiver(id);
	}

	@DeleteMapping("/{id}/permanent")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Supprimer définitivement un véhicule de la base (CRUD Hard Delete)")
	@ApiResponses({
			@ApiResponse(responseCode = "204", description = "Véhicule supprimé"),
			@ApiResponse(responseCode = "404", description = "Véhicule introuvable", content = @Content)
	})
	public void supprimerDefinitivement(@PathVariable Long id) {
		verifierAgenceDe(id);
		service.supprimerDefinitivement(id);
	}

	@PostMapping("/{id}/unavailabilities")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Déclarer une période d'indisponibilité (maintenance, panne...)")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "Indisponibilité enregistrée"),
			@ApiResponse(responseCode = "400", description = "Dates invalides", content = @Content),
			@ApiResponse(responseCode = "404", description = "Véhicule introuvable", content = @Content),
			@ApiResponse(responseCode = "409", description = "Chevauchement avec une autre indisponibilité", content = @Content)
	})
	public IndisponibiliteResponse ajouterIndisponibilite(@PathVariable Long id,
			@Valid @RequestBody IndisponibiliteRequest request) {
		verifierAgenceDe(id);
		Indisponibilite indisp = service.ajouterIndisponibilite(id, request.debut(), request.fin(), request.motif());
		return mapper.versReponse(indisp, id);
	}

	@GetMapping("/{id}/unavailabilities")
	@Operation(summary = "Lister les indisponibilités d'un véhicule")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Liste des indisponibilités"),
			@ApiResponse(responseCode = "404", description = "Véhicule introuvable", content = @Content)
	})
	public List<IndisponibiliteResponse> listerIndisponibilites(@PathVariable Long id) {
		return service.listerIndisponibilites(id).stream()
				.map(i -> mapper.versReponse(i, id)).toList();
	}

	@DeleteMapping("/{id}/unavailabilities/{unavailabilityId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Supprimer une période d'indisponibilité")
	@ApiResponses({
			@ApiResponse(responseCode = "204", description = "Indisponibilité supprimée"),
			@ApiResponse(responseCode = "404", description = "Véhicule ou indisponibilité introuvable", content = @Content),
			@ApiResponse(responseCode = "409", description = "Incohérence véhicule", content = @Content)
	})
	public void supprimerIndisponibilite(@PathVariable Long id, @PathVariable Long unavailabilityId) {
		verifierAgenceDe(id);
		service.supprimerIndisponibilite(id, unavailabilityId);
	}
}
