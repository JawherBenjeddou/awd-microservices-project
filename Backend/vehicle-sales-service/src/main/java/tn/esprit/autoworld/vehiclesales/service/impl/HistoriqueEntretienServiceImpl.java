package tn.esprit.autoworld.vehiclesales.service.impl;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import lombok.RequiredArgsConstructor;
import tn.esprit.autoworld.vehiclesales.client.AppelDistant;
import tn.esprit.autoworld.vehiclesales.client.ReparationClient;
import tn.esprit.autoworld.vehiclesales.client.dto.DemandeReparationDto;
import tn.esprit.autoworld.vehiclesales.client.dto.VehiculeReparationDto;
import tn.esprit.autoworld.vehiclesales.dto.HistoriqueEntretienResponse;
import tn.esprit.autoworld.vehiclesales.dto.HistoriqueEntretienResponse.Intervention;
import tn.esprit.autoworld.vehiclesales.entity.AnnonceVente;
import tn.esprit.autoworld.vehiclesales.entity.Vehicule;
import tn.esprit.autoworld.vehiclesales.service.AnnonceVenteService;
import tn.esprit.autoworld.vehiclesales.service.HistoriqueEntretienService;

/**
 * Sync feature 1 (one other microservice: MS3).
 *
 * A buyer wants to know how the car was looked after. MS1 asks MS3 for the repair requests,
 * keeps those of this vehicle, and turns them into a reliability score:
 * <ul>
 * <li>start at 100;</li>
 * <li>-20 per repair still open (the problem is not fixed yet);</li>
 * <li>-15 per HIGH urgency repair, -5 per MEDIUM one;</li>
 * <li>refused or cancelled requests, and pre-purchase inspections, are listed but not scored;</li>
 * <li>never below 0.</li>
 * </ul>
 * 80+ EXCELLENT, 60+ BON, 40+ A_SURVEILLER, below RISQUE. No record at all gives INCONNU and the
 * advice to book an inspection before buying (sync feature 3).
 */
@Service
@RequiredArgsConstructor
public class HistoriqueEntretienServiceImpl implements HistoriqueEntretienService {

	private final AnnonceVenteService annonceService;

	private final ReparationClient reparationClient;

	@Override
	public HistoriqueEntretienResponse historique(Long annonceId) {
		AnnonceVente annonce = annonceService.findById(annonceId);
		Vehicule vehicule = annonce.getVehicule();
		List<DemandeReparationDto> interventions = interventionsDuVehicule(annonce);

		List<DemandeReparationDto> retenues = interventions.stream().filter(DemandeReparationDto::estReparation).toList();
		int terminees = (int) retenues.stream().filter(DemandeReparationDto::estTerminee).count();
		int enCours = (int) retenues.stream().filter(DemandeReparationDto::estOuverte).count();
		int urgentes = (int) retenues.stream().filter(d -> "HIGH".equals(d.urgency())).count();
		int moyennes = (int) retenues.stream().filter(d -> "MEDIUM".equals(d.urgency())).count();

		BigDecimal coutTotal = retenues.stream()
				.filter(DemandeReparationDto::estTerminee)
				.map(DemandeReparationDto::quotedPrice)
				.filter(Objects::nonNull)
				.reduce(BigDecimal.ZERO, BigDecimal::add);

		Instant derniere = retenues.stream()
				.map(DemandeReparationDto::createdAt)
				.filter(Objects::nonNull)
				.max(Comparator.naturalOrder())
				.orElse(null);

		Integer score = null;
		String niveau = "INCONNU";
		if (!retenues.isEmpty()) {
			score = Math.max(0, 100 - 20 * enCours - 15 * urgentes - 5 * moyennes);
			niveau = niveau(score);
		}

		List<Intervention> lignes = interventions.stream()
				.sorted(Comparator.comparing(DemandeReparationDto::createdAt,
						Comparator.nullsLast(Comparator.reverseOrder())))
				.map(d -> new Intervention(d.id(), d.createdAt(), d.problemDescription(), d.garageServiceName(),
						d.status(), d.urgency(), d.quotedPrice(), d.currency()))
				.toList();

		return new HistoriqueEntretienResponse(annonce.getId(),
				vehicule.getMarque() + " " + vehicule.getModele() + " " + vehicule.getAnnee(),
				StringUtils.hasText(vehicule.getImmatriculation()) ? "IMMATRICULATION" : "MARQUE_MODELE_ANNEE",
				retenues.size(), terminees, enCours, urgentes, coutTotal, derniere, score, niveau,
				recommandation(niveau, enCours), lignes);
	}

	@Override
	public List<DemandeReparationDto> interventionsDuVehicule(AnnonceVente annonce) {
		Vehicule vehicule = annonce.getVehicule();
		List<DemandeReparationDto> toutes = AppelDistant.executer(AppelDistant.MS3, reparationClient::listerDemandes);
		return toutes.stream().filter(demande -> concerne(demande.vehicle(), vehicule)).toList();
	}

	/** Same plate if the listing has one, otherwise same brand, model and year. */
	private boolean concerne(VehiculeReparationDto vehiculeReparation, Vehicule vehicule) {
		if (vehiculeReparation == null) {
			return false;
		}
		if (StringUtils.hasText(vehicule.getImmatriculation())) {
			return normaliser(vehicule.getImmatriculation()).equals(normaliser(vehiculeReparation.licensePlate()));
		}
		return vehicule.getMarque().equalsIgnoreCase(trim(vehiculeReparation.vehicleBrand()))
				&& vehicule.getModele().equalsIgnoreCase(trim(vehiculeReparation.vehicleModel()))
				&& Objects.equals(vehicule.getAnnee(), vehiculeReparation.vehicleYear());
	}

	/** "123 tu 4567" and "123TU4567" are the same plate. */
	private static String normaliser(String immatriculation) {
		return immatriculation == null ? "" : immatriculation.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
	}

	private static String trim(String value) {
		return value == null ? "" : value.trim();
	}

	private static String niveau(int score) {
		if (score >= 80) {
			return "EXCELLENT";
		}
		if (score >= 60) {
			return "BON";
		}
		if (score >= 40) {
			return "A_SURVEILLER";
		}
		return "RISQUE";
	}

	private static String recommandation(String niveau, int enCours) {
		if (enCours > 0) {
			return "Une reparation est encore ouverte : attendez la fin des travaux avant de conclure la vente.";
		}
		return switch (niveau) {
			case "EXCELLENT" -> "Vehicule bien entretenu, historique rassurant.";
			case "BON" -> "Entretien correct : verifiez les factures des dernieres interventions.";
			case "A_SURVEILLER" -> "Plusieurs interventions importantes : une inspection avant achat est conseillee.";
			case "RISQUE" -> "Historique charge : une inspection avant achat est fortement recommandee.";
			default -> "Aucun passage en garage enregistre dans le reseau AutoWorld : demandez une inspection avant achat.";
		};
	}
}
