package tn.esprit.autoworld.vehiclesales.service;

import java.util.List;

import tn.esprit.autoworld.vehiclesales.client.dto.DemandeReparationDto;
import tn.esprit.autoworld.vehiclesales.dto.HistoriqueEntretienResponse;
import tn.esprit.autoworld.vehiclesales.entity.AnnonceVente;

public interface HistoriqueEntretienService {

	/** Maintenance report and reliability score of the vehicle of a listing (calls MS3). */
	HistoriqueEntretienResponse historique(Long annonceId);

	/** The MS3 repair requests that concern the vehicle of this listing. */
	List<DemandeReparationDto> interventionsDuVehicule(AnnonceVente annonce);
}
