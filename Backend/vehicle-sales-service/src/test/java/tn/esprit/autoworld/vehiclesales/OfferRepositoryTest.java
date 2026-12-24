package tn.esprit.autoworld.vehiclesales;

import static org.assertj.core.api.Assertions.assertThat;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import tn.esprit.autoworld.vehiclesales.entity.*;
import tn.esprit.autoworld.vehiclesales.repository.*;

@DataJpaTest
class OfferRepositoryTest {
    @Autowired AnnonceVenteRepository listings;
    @Autowired OffreAchatRepository offers;

    @Test
    void queriesFollowListingAssociationAndRetainPreviousOffers() {
        var vehicle = Vehicule.builder().marque("Audi").modele("A4").annee(2020)
                .kilometrage(50000).carburant(Carburant.DIESEL).build();
        var car = listings.save(AnnonceVente.builder().vendeurId(1L).titre("Audi A4").vehicule(vehicle)
                .prix(BigDecimal.valueOf(50000)).statut(StatutAnnonce.PUBLIEE).build());
        for (var state : new StatutOffre[]{StatutOffre.EXPIREE, StatutOffre.EN_ATTENTE}) {
            offers.saveAndFlush(OffreAchat.builder().annonce(car).acheteurId(2L)
                    .montant(BigDecimal.valueOf(48000)).statut(state).build());
        }
        assertThat(offers.findByAnnonce_IdOrderByDateOffreDesc(car.getId())).hasSize(2);
        assertThat(offers.findByAnnonce_IdAndAcheteurIdAndStatut(car.getId(), 2L, StatutOffre.EN_ATTENTE))
                .hasSize(1);
    }
}
