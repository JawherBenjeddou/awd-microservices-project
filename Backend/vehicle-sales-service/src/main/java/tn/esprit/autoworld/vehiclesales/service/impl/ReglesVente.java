package tn.esprit.autoworld.vehiclesales.service.impl;

import java.math.BigDecimal;
import java.util.Set;

import tn.esprit.autoworld.vehiclesales.entity.AnnonceVente;
import tn.esprit.autoworld.vehiclesales.entity.StatutAnnonce;
import tn.esprit.autoworld.vehiclesales.exception.RegleMetierException;

/** Rules shared by the features that involve a buyer. */
final class ReglesVente {

	/** A buyer may contact the seller or book an inspection while the car is not sold. */
	private static final Set<StatutAnnonce> VISIBLES = Set.of(StatutAnnonce.PUBLIEE, StatutAnnonce.RESERVEE);

	private ReglesVente() {
	}

	static void verifierVisible(AnnonceVente annonce) {
		if (!VISIBLES.contains(annonce.getStatut())) {
			throw new RegleMetierException("L'annonce " + annonce.getId() + " n'est pas disponible (statut "
					+ annonce.getStatut() + ")");
		}
	}

	static void verifierAcheteur(AnnonceVente annonce, Long acheteurId) {
		if (annonce.getVendeurId().equals(acheteurId)) {
			throw new RegleMetierException("Le vendeur ne peut pas etre acheteur de sa propre annonce");
		}
	}

	/** 47000.00 -> "47000", 47000.50 -> "47000.5". */
	static String montant(BigDecimal montant) {
		return montant == null ? "?" : montant.stripTrailingZeros().toPlainString();
	}
}
