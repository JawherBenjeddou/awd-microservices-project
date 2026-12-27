package com.autoworld.vehiclerental.config;

import java.math.BigDecimal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.autoworld.vehiclerental.entity.CategorieLocation;
import com.autoworld.vehiclerental.entity.Tarif;
import com.autoworld.vehiclerental.entity.VehiculeLocation;
import com.autoworld.vehiclerental.entity.VerificationAgence;
import com.autoworld.vehiclerental.repository.VehiculeLocationRepository;
import com.autoworld.vehiclerental.repository.VerificationAgenceRepository;

/**
 * Parc de demonstration (autoworld.demo-data=true, active par le Config Server) : sur une base vide,
 * l'agence "AutoLoc Tunis" de MS5 (profil professionnel 3, AGENCE_LOCATION, verifiee) recoit cinq
 * vehicules avec leur tarif. Rien n'est ajoute des qu'un vehicule existe.
 */
@Component
@ConditionalOnProperty(name = "autoworld.demo-data", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

	private static final Logger LOGGER = LoggerFactory.getLogger(DemoDataSeeder.class);
	/** Identifiant du profil professionnel "AutoLoc Tunis" seme par MS5. */
	private static final Long AGENCE_DEMO = 3L;

	private final VehiculeLocationRepository vehicules;
	private final VerificationAgenceRepository verifications;

	public DemoDataSeeder(VehiculeLocationRepository vehicules, VerificationAgenceRepository verifications) {
		this.vehicules = vehicules;
		this.verifications = verifications;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		if (vehicules.count() > 0) {
			return;
		}
		ajouter("Renault", "Clio 5", 2023, CategorieLocation.CITADINE, 5, "Tunis", 90, 560, 500, 250);
		ajouter("Kia", "Sportage", 2024, CategorieLocation.SUV, 5, "Tunis", 220, 1400, 1200, 300);
		ajouter("Peugeot", "508", 2022, CategorieLocation.BERLINE, 5, "Tunis", 180, 1150, 1000, 300);
		ajouter("Fiat", "Doblo Cargo", 2021, CategorieLocation.UTILITAIRE, 2, "Tunis", 120, 750, 700, 200);
		ajouter("Hyundai", "i20", 2023, CategorieLocation.CITADINE, 5, "Sousse", 85, 530, 500, 250);
		// Dernier statut connu de l'agence : sert de repli quand MS5 ne repond pas
		if (verifications.findByAgenceId(AGENCE_DEMO).isEmpty()) {
			verifications.save(new VerificationAgence(AGENCE_DEMO, true));
		}
		LOGGER.info("Parc de demonstration cree : 5 vehicules pour l'agence {}", AGENCE_DEMO);
	}

	private void ajouter(String marque, String modele, int annee, CategorieLocation categorie, int places,
			String ville, int prixJour, int prixSemaine, int caution, int kmParJour) {
		VehiculeLocation vehicule = new VehiculeLocation();
		vehicule.setAgenceId(AGENCE_DEMO);
		vehicule.setMarque(marque);
		vehicule.setModele(modele);
		vehicule.setAnnee(annee);
		vehicule.setCategorie(categorie);
		vehicule.setNbPlaces(places);
		vehicule.setVille(ville);
		vehicule.setActif(true);
		vehicule.setTarif(new Tarif(BigDecimal.valueOf(prixJour), BigDecimal.valueOf(prixSemaine),
				BigDecimal.valueOf(caution), kmParJour));
		vehicules.save(vehicule);
	}
}
