package tn.esprit.autoworld.vehiclesales.service;

import java.util.List;

import tn.esprit.autoworld.vehiclesales.dto.AcceptationOffreResponse;
import tn.esprit.autoworld.vehiclesales.dto.OffreRequest;
import tn.esprit.autoworld.vehiclesales.dto.OffreResponse;

public interface OffreAchatService {

	/** Async feature 1: saves the offer and publishes "vente.offre.creee". */
	OffreResponse faireOffre(Long annonceId, OffreRequest request);

	List<OffreResponse> offres(Long annonceId);

	/**
	 * Sync feature 4 (MS3 + MS6) and async feature 2: reserves the listing for this offer, refuses
	 * the others and publishes "vente.offre.acceptee".
	 */
	AcceptationOffreResponse accepter(Long annonceId, Long offreId);

	OffreResponse refuser(Long annonceId, Long offreId);
}
