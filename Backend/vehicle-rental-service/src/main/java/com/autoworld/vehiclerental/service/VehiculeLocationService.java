package com.autoworld.vehiclerental.service;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.autoworld.vehiclerental.client.ProfessionalProfileResponse;
import com.autoworld.vehiclerental.client.ProfilesClient;
import com.autoworld.vehiclerental.entity.CategorieLocation;
import com.autoworld.vehiclerental.entity.Indisponibilite;
import com.autoworld.vehiclerental.entity.Tarif;
import com.autoworld.vehiclerental.entity.VehiculeLocation;
import com.autoworld.vehiclerental.exception.ConflictException;
import com.autoworld.vehiclerental.exception.ForbiddenOperationException;
import com.autoworld.vehiclerental.exception.ResourceNotFoundException;
import com.autoworld.vehiclerental.exception.ServiceUnavailableException;
import com.autoworld.vehiclerental.repository.IndisponibiliteRepository;
import com.autoworld.vehiclerental.repository.ReservationRepository;
import com.autoworld.vehiclerental.repository.VehiculeLocationRepository;

@Service
public class VehiculeLocationService {

	private final VehiculeLocationRepository vehiculeRepository;
	private final ProfilesClient profilesClient;
	private final VerificationAgenceService verificationAgenceService;
	private final IndisponibiliteRepository indisponibiliteRepository;
	private final ReservationRepository reservationRepository;

	public VehiculeLocationService(VehiculeLocationRepository vehiculeRepository, ProfilesClient profilesClient,
			VerificationAgenceService verificationAgenceService,
			IndisponibiliteRepository indisponibiliteRepository, ReservationRepository reservationRepository) {
		this.vehiculeRepository = vehiculeRepository;
		this.profilesClient = profilesClient;
		this.verificationAgenceService = verificationAgenceService;
		this.indisponibiliteRepository = indisponibiliteRepository;
		this.reservationRepository = reservationRepository;
	}

	@Transactional
	public VehiculeLocation publier(VehiculeLocation vehicule) {
		if (!Boolean.TRUE.equals(profilesClient.estVerifiee(vehicule.getAgenceId()))) {
			throw new ForbiddenOperationException("L'agence " + vehicule.getAgenceId() + " n'est pas vérifiée");
		}
		vehicule.setActif(true);
		VehiculeLocation publie = vehiculeRepository.save(vehicule);
		verificationAgenceService.actualiserSiConnue(vehicule.getAgenceId(), true);
		return publie;
	}

	@Transactional(readOnly = true)
	public List<VehiculeLocation> listerTous(Boolean actifOnly) {
		if (actifOnly == null) {
			return vehiculeRepository.findAll();
		}
		return vehiculeRepository.findByActif(actifOnly);
	}

	@Transactional(readOnly = true)
	public List<VehiculeLocation> rechercher(String ville, LocalDate debut, LocalDate fin, CategorieLocation categorie) {
		if (debut == null || fin == null || !fin.isAfter(debut)) {
			throw new IllegalArgumentException("La date de fin doit être postérieure à la date de début");
		}
		if (debut.isBefore(LocalDate.now())) {
			throw new IllegalArgumentException("La date de début ne peut pas être dans le passé");
		}
		var suspendues = verificationAgenceService.agencesSuspendues();
		List<VehiculeLocation> candidats = categorie == null
				? vehiculeRepository.findByActifTrueAndVilleIgnoreCase(ville)
				: vehiculeRepository.findByActifTrueAndVilleIgnoreCaseAndCategorie(ville, categorie);
		return candidats.stream()
				.filter(v -> v.getTarif() != null && !suspendues.contains(v.getAgenceId()) && v.estDisponible(debut, fin))
				.toList();
	}

	@Transactional
	public Tarif definirTarif(Long vehiculeId, Tarif tarif) {
		VehiculeLocation vehicule = trouver(vehiculeId);
		Tarif actuel = vehicule.getTarif();
		if (actuel == null) {
			vehicule.setTarif(tarif);
		}
		else {
			// Un tarif par vehicule (contrainte unique) : le tarif existant est modifie, pas remplace
			actuel.setPrixJour(tarif.getPrixJour());
			actuel.setPrixSemaine(tarif.getPrixSemaine());
			actuel.setCaution(tarif.getCaution());
			actuel.setKmInclusParJour(tarif.getKmInclusParJour());
		}
		vehiculeRepository.save(vehicule);
		return vehicule.getTarif();
	}

	@Transactional(readOnly = true)
	public VehiculeLocation obtenir(Long id) {
		return trouver(id);
	}

	@Transactional
	public VehiculeLocation modifier(Long id, VehiculeLocation changements) {
		VehiculeLocation vehicule = trouver(id);
		vehicule.setMarque(changements.getMarque());
		vehicule.setModele(changements.getModele());
		vehicule.setAnnee(changements.getAnnee());
		vehicule.setCategorie(changements.getCategorie());
		vehicule.setNbPlaces(changements.getNbPlaces());
		vehicule.setVille(changements.getVille());
		return vehiculeRepository.save(vehicule);
	}

	@Transactional
	public void desactiver(Long id) {
		VehiculeLocation vehicule = trouver(id);
		vehicule.setActif(false);
		vehiculeRepository.save(vehicule);
	}

	@Transactional
	public VehiculeLocation reactiver(Long id) {
		VehiculeLocation vehicule = trouver(id);
		if (verificationAgenceService.estSuspendue(vehicule.getAgenceId())) {
			throw new ConflictException("L'agence est suspendue : le véhicule ne peut pas être remis en location");
		}
		vehicule.setActif(true);
		return vehiculeRepository.save(vehicule);
	}

	@Transactional
	public void supprimerDefinitivement(Long id) {
		VehiculeLocation vehicule = trouver(id);
		// La suppression emporterait l'historique, les contrats et des reservations payees non remboursees
		if (reservationRepository.existsByVehiculeId(id)) {
			throw new ConflictException("Ce véhicule a des réservations : désactivez-le au lieu de le supprimer");
		}
		vehiculeRepository.delete(vehicule);
	}

	@Transactional
	public Indisponibilite ajouterIndisponibilite(Long vehiculeId, LocalDate debut, LocalDate fin, String motif) {
		if (debut == null || fin == null || !fin.isAfter(debut)) {
			throw new IllegalArgumentException("La date de fin doit être postérieure à la date de début");
		}
		VehiculeLocation vehicule = trouver(vehiculeId);
		if (indisponibiliteRepository.existsChevauchement(vehiculeId, debut, fin)) {
			throw new ConflictException("Une indisponibilité chevauche déjà cette période");
		}
		Indisponibilite indisp = new Indisponibilite();
		indisp.setDebut(debut);
		indisp.setFin(fin);
		indisp.setMotif(motif);
		indisp.setVehicule(vehicule);
		return indisponibiliteRepository.save(indisp);
	}

	@Transactional(readOnly = true)
	public List<Indisponibilite> listerIndisponibilites(Long vehiculeId) {
		trouver(vehiculeId); // vérifie existence
		return indisponibiliteRepository.findByVehiculeId(vehiculeId);
	}

	@Transactional
	public void supprimerIndisponibilite(Long vehiculeId, Long indispId) {
		trouver(vehiculeId);
		Indisponibilite indisp = indisponibiliteRepository.findById(indispId)
				.orElseThrow(() -> new ResourceNotFoundException("Indisponibilité " + indispId + " introuvable"));
		if (!indisp.getVehicule().getId().equals(vehiculeId)) {
			throw new ConflictException("Cette indisponibilité n'appartient pas au véhicule " + vehiculeId);
		}
		indisponibiliteRepository.delete(indisp);
	}

	/**
	 * Appel synchrone MS2 -> MS5 : recupere l'agence reelle du vehicule (son agenceId) via Eureka.
	 * Volontairement sans transaction : aucune connexion BD n'est retenue pendant l'appel distant.
	 */
	public ProfessionalProfileResponse obtenirAgence(Long vehiculeId) {
		Long agenceId = trouver(vehiculeId).getAgenceId();
		ProfessionalProfileResponse profil = profilesClient.profil(agenceId);
		if (profil == null) {
			throw new ServiceUnavailableException("MS5 a renvoyé une réponse vide pour l'agence " + agenceId);
		}
		return profil;
	}

	private VehiculeLocation trouver(Long id) {
		return vehiculeRepository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Véhicule " + id + " introuvable"));
	}
}
