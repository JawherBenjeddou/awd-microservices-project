package tn.esprit.autoworld.vehiclesales.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Maintenance report of a listed vehicle, built from the repair requests stored in MS3.
 *
 * critereRecherche: IMMATRICULATION when the vehicle has a plate, MARQUE_MODELE_ANNEE otherwise.
 * niveauFiabilite: EXCELLENT, BON, A_SURVEILLER, RISQUE, or INCONNU when MS3 has no record.
 */
public record HistoriqueEntretienResponse(Long annonceId, String vehicule, String critereRecherche,
		int nombreInterventions, int interventionsTerminees, int interventionsEnCours, int interventionsUrgentes,
		BigDecimal coutTotalEntretien, Instant derniereIntervention, Integer scoreFiabilite, String niveauFiabilite,
		String recommandation, List<Intervention> interventions) {

	public record Intervention(UUID id, Instant date, String description, String prestation, String statut,
			String urgence, BigDecimal prix, String devise) {
	}
}
