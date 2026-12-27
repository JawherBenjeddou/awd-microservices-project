package com.autoworld.vehiclerental.mapper;

import java.util.List;

import org.springframework.stereotype.Component;

import com.autoworld.vehiclerental.dto.ContratResponse;
import com.autoworld.vehiclerental.dto.EtatDesLieuxResponse;
import com.autoworld.vehiclerental.dto.ReservationResponse;
import com.autoworld.vehiclerental.dto.TarifResponse;
import com.autoworld.vehiclerental.dto.VehiculeRequest;
import com.autoworld.vehiclerental.dto.VehiculeResponse;
import com.autoworld.vehiclerental.dto.IndisponibiliteResponse;
import com.autoworld.vehiclerental.entity.ContratLocation;
import com.autoworld.vehiclerental.entity.EtatDesLieux;
import com.autoworld.vehiclerental.entity.Indisponibilite;
import com.autoworld.vehiclerental.entity.Reservation;
import com.autoworld.vehiclerental.entity.Tarif;
import com.autoworld.vehiclerental.entity.VehiculeLocation;

@Component
public class LocationMapper {

	public VehiculeLocation versEntite(VehiculeRequest request) {
		VehiculeLocation vehicule = new VehiculeLocation();
		vehicule.setAgenceId(request.agenceId());
		vehicule.setMarque(request.marque());
		vehicule.setModele(request.modele());
		vehicule.setAnnee(request.annee());
		vehicule.setCategorie(request.categorie());
		vehicule.setNbPlaces(request.nbPlaces());
		vehicule.setVille(request.ville());
		return vehicule;
	}

	public VehiculeResponse versReponse(VehiculeLocation vehicule) {
		Tarif tarif = vehicule.getTarif();
		TarifResponse tarifResponse = tarif == null ? null : new TarifResponse(tarif.getPrixJour(),
				tarif.getPrixSemaine(), tarif.getCaution(), tarif.getKmInclusParJour());
		return new VehiculeResponse(vehicule.getId(), vehicule.getAgenceId(), vehicule.getMarque(),
				vehicule.getModele(), vehicule.getAnnee(), vehicule.getCategorie(), vehicule.getNbPlaces(),
				vehicule.getVille(), vehicule.isActif(), tarifResponse);
	}

	public ReservationResponse versReponse(Reservation reservation) {
		ContratResponse contratResponse = versReponse(reservation.getContrat());
		List<EtatDesLieuxResponse> etats = reservation.getEtatsDesLieux().stream()
				.map(etat -> versReponse(etat, reservation.getId()))
				.toList();
		return new ReservationResponse(reservation.getId(), reservation.getVehicule().getId(),
				reservation.getClientId(), reservation.getDateDebut(), reservation.getDateFin(),
				reservation.getMontantTotal(), reservation.getPaiementId(), reservation.getStatut(),
				contratResponse, etats);
	}

	public ContratResponse versReponse(ContratLocation contrat) {
		if (contrat == null) {
			return null;
		}
		return new ContratResponse(contrat.getNumero(), contrat.getDateSignature(),
				contrat.getConditions(), contrat.isSigne());
	}

	public EtatDesLieuxResponse versReponse(EtatDesLieux etat, Long reservationId) {
		return new EtatDesLieuxResponse(etat.getId(), reservationId, etat.getType(), etat.getKilometrage(),
				etat.getNiveauCarburant(), etat.getDommages(), etat.getPhotosUrl());
	}

	public IndisponibiliteResponse versReponse(Indisponibilite indisp, Long vehiculeId) {
		return new IndisponibiliteResponse(indisp.getId(), vehiculeId, indisp.getDebut(),
				indisp.getFin(), indisp.getMotif());
	}
}
