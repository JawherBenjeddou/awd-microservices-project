package tn.esprit.autoworld.vehiclesales;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import tn.esprit.autoworld.vehiclesales.client.ProfileClient;
import tn.esprit.autoworld.vehiclesales.entity.AnnonceVente;
import tn.esprit.autoworld.vehiclesales.entity.Carburant;
import tn.esprit.autoworld.vehiclesales.entity.StatutAnnonce;
import tn.esprit.autoworld.vehiclesales.entity.Vehicule;
import tn.esprit.autoworld.vehiclesales.exception.RegleMetierException;
import tn.esprit.autoworld.vehiclesales.repository.AnnonceVenteRepository;
import tn.esprit.autoworld.vehiclesales.repository.OffreAchatRepository;
import tn.esprit.autoworld.vehiclesales.service.impl.AnnonceVenteServiceImpl;

/** RETIREE is a pause for the seller, and final when the moderation of MS6 decided it. */
class ModeratedListingTest {

	private static final long SELLER = 1;

	private final AnnonceVenteRepository annonces = mock(AnnonceVenteRepository.class);

	private final AnnonceVenteServiceImpl service = new AnnonceVenteServiceImpl(annonces,
			mock(OffreAchatRepository.class), mock(ApplicationEventPublisher.class), mock(ProfileClient.class));

	@BeforeEach
	void theSellerIsConnected() {
		Jwt token = Jwt.withTokenValue("t").header("alg", "none").subject("seller").claim("profile_id", SELLER).build();
		SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token));
	}

	@AfterEach
	void nobodyIsConnected() {
		SecurityContextHolder.clearContext();
	}

	private static AnnonceVente listing(StatutAnnonce statut, Boolean retireeParModeration) {
		return AnnonceVente.builder().id(7L).vendeurId(SELLER).titre("BMW M3").prix(BigDecimal.valueOf(128000))
				.statut(statut).retireeParModeration(retireeParModeration)
				.vehicule(Vehicule.builder().marque("BMW").modele("M3").annee(2018).kilometrage(54000)
						.carburant(Carburant.ESSENCE).build())
				.build();
	}

	@Test
	void aSellerPutsAPausedListingBackOnTheMarket() {
		AnnonceVente paused = listing(StatutAnnonce.RETIREE, null);
		when(annonces.lockById(7L)).thenReturn(Optional.of(paused));

		service.update(7L, listing(StatutAnnonce.PUBLIEE, null));

		assertEquals(StatutAnnonce.PUBLIEE, paused.getStatut());
	}

	@Test
	void aSellerCannotUndoTheDecisionOfTheModeration() {
		AnnonceVente removed = listing(StatutAnnonce.RETIREE, true);
		when(annonces.lockById(7L)).thenReturn(Optional.of(removed));

		assertThrows(RegleMetierException.class, () -> service.update(7L, listing(StatutAnnonce.PUBLIEE, null)));
		assertThrows(RegleMetierException.class, () -> service.update(7L, listing(StatutAnnonce.BROUILLON, null)));

		assertEquals(StatutAnnonce.RETIREE, removed.getStatut());
	}

}
