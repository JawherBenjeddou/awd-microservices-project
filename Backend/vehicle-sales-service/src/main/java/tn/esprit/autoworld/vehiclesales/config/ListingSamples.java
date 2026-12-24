package tn.esprit.autoworld.vehiclesales.config;

import java.math.BigDecimal;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import tn.esprit.autoworld.vehiclesales.entity.*;
import tn.esprit.autoworld.vehiclesales.repository.AnnonceVenteRepository;

@Component
@RequiredArgsConstructor
public class ListingSamples implements CommandLineRunner {
    private final AnnonceVenteRepository listings;

    @Transactional
    public void run(String... args) {
        if (listings.count() != 0) return;
        sample("BMW", "M3", 2018, 54000, Carburant.ESSENCE, 128000, "Tunis");
        sample("Audi", "RS 6 Avant", 2020, 79000, Carburant.ESSENCE, 115000, "Sousse");
        sample("Porsche", "Panamera Turbo", 2022, 18000, Carburant.ESSENCE, 415000, "La Marsa");
    }

    private void sample(String brand, String model, int year, int km, Carburant fuel, int price, String city) {
        var vehicle = Vehicule.builder().marque(brand).modele(model).annee(year).kilometrage(km)
                .carburant(fuel).immatriculation("220 TU " + year).build();
        var listing = AnnonceVente.builder().titre(brand + " " + model).vehicule(vehicle).vendeurId(1L)
                .description(city + " · Entretien suivi, essai sur rendez-vous.").negociable(true)
                .statut(StatutAnnonce.PUBLIEE).prix(BigDecimal.valueOf(price)).build();
        listing.getPhotos().add(PhotoVehicule.builder().annonce(listing).ordre(1).principale(true)
                .url("/" + brand.toLowerCase(java.util.Locale.ROOT) + ".jpg").build());
        listings.save(listing);
    }
}
