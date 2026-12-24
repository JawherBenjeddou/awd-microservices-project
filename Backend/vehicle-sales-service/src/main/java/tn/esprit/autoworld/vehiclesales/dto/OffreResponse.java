package tn.esprit.autoworld.vehiclesales.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import tn.esprit.autoworld.vehiclesales.entity.OffreAchat;
import tn.esprit.autoworld.vehiclesales.entity.StatutOffre;

public record OffreResponse(Long id, Long annonceId, Long acheteurId, BigDecimal montant, String message,
		StatutOffre statut, LocalDateTime dateOffre) {

	public static OffreResponse from(OffreAchat offre) {
		return new OffreResponse(offre.getId(), offre.getAnnonce().getId(), offre.getAcheteurId(), offre.getMontant(),
				offre.getMessage(), offre.getStatut(), offre.getDateOffre());
	}
}
