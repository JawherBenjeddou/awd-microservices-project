package com.autoworld.professional.dto;

import com.autoworld.professional.entity.Agence;
import com.autoworld.professional.entity.StatutVerification;

/** Contient les champs lus par MS2 (id, nom, ville, verified) plus le detail de l'agence. */
public record AgenceResponse(Long id, String nom, String ville, Boolean verified, String adresse,
		String telephone, String email, StatutVerification statut, boolean active) {

	public static AgenceResponse depuis(Agence agence) {
		return new AgenceResponse(agence.getId(), agence.getNom(), agence.getVille(), agence.estValide(),
				agence.getAdresse(), agence.getTelephone(), agence.getEmail(), agence.getStatut(),
				agence.isActive());
	}
}
