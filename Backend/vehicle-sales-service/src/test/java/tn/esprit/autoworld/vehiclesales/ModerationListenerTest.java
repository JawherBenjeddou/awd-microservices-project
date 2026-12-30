package tn.esprit.autoworld.vehiclesales;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;

import com.fasterxml.jackson.databind.ObjectMapper;

import tn.esprit.autoworld.vehiclesales.entity.AnnonceVente;
import tn.esprit.autoworld.vehiclesales.entity.OffreAchat;
import tn.esprit.autoworld.vehiclesales.entity.StatutAnnonce;
import tn.esprit.autoworld.vehiclesales.entity.StatutOffre;
import tn.esprit.autoworld.vehiclesales.messaging.ModerationListener;
import tn.esprit.autoworld.vehiclesales.repository.AnnonceVenteRepository;
import tn.esprit.autoworld.vehiclesales.repository.OffreAchatRepository;

/** "ListingRemoved" of the MS6 moderation, as MS1 consumes it from RabbitMQ. */
class ModerationListenerTest {

	private final AnnonceVenteRepository annonces = mock(AnnonceVenteRepository.class);

	private final OffreAchatRepository offres = mock(OffreAchatRepository.class);

	private final ModerationListener listener = new ModerationListener(new ObjectMapper(), annonces, offres);

	private static Message message(String json) {
		return new Message(json.getBytes(StandardCharsets.UTF_8));
	}

	@Test
	void withdrawsTheListingAndRefusesItsOpenOffers() {
		AnnonceVente annonce = AnnonceVente.builder().id(7L).statut(StatutAnnonce.RESERVEE).build();
		OffreAchat enAttente = OffreAchat.builder().id(1L).statut(StatutOffre.EN_ATTENTE).build();
		OffreAchat acceptee = OffreAchat.builder().id(2L).statut(StatutOffre.ACCEPTEE).build();
		when(annonces.lockById(7L)).thenReturn(Optional.of(annonce));
		when(offres.findByAnnonce_IdAndStatut(7L, StatutOffre.EN_ATTENTE)).thenReturn(List.of(enAttente));
		when(offres.findByAnnonce_IdAndStatut(7L, StatutOffre.ACCEPTEE)).thenReturn(List.of(acceptee));

		// MS6 sends more fields than MS1 reads: they are ignored.
		listener.annonceRetiree(message("""
				{"eventId":"report-3","version":1,"listingId":7,"vendeurId":1,"titre":"BMW","motif":"FRAUDE"}"""));

		assertEquals(StatutAnnonce.RETIREE, annonce.getStatut());
		assertEquals(Boolean.TRUE, annonce.getRetireeParModeration());
		assertEquals(StatutOffre.REFUSEE, enAttente.getStatut());
		assertEquals(StatutOffre.REFUSEE, acceptee.getStatut());
	}

	@Test
	void leavesASoldListingAsItIs() {
		AnnonceVente vendue = AnnonceVente.builder().id(8L).statut(StatutAnnonce.VENDUE).build();
		when(annonces.lockById(8L)).thenReturn(Optional.of(vendue));

		listener.annonceRetiree(message("{\"eventId\":\"report-4\",\"version\":1,\"listingId\":8}"));

		assertEquals(StatutAnnonce.VENDUE, vendue.getStatut());
		verify(offres, never()).findByAnnonce_IdAndStatut(anyLong(), any());
	}

	/** RETIREE alone is a pause the seller can end: the listing must carry the mark of the moderation. */
	@Test
	void marksAListingItsSellerHadAlreadyPaused() {
		AnnonceVente enPause = AnnonceVente.builder().id(10L).statut(StatutAnnonce.RETIREE).build();
		when(annonces.lockById(10L)).thenReturn(Optional.of(enPause));

		listener.annonceRetiree(message("{\"eventId\":\"report-8\",\"listingId\":10}"));

		assertEquals(StatutAnnonce.RETIREE, enPause.getStatut());
		assertEquals(Boolean.TRUE, enPause.getRetireeParModeration());
	}

	@Test
	void ignoresAnUnknownListingAndARepeatedEvent() {
		AnnonceVente retiree = AnnonceVente.builder().id(9L).statut(StatutAnnonce.RETIREE)
				.retireeParModeration(true).build();
		when(annonces.lockById(9L)).thenReturn(Optional.of(retiree));
		when(annonces.lockById(404L)).thenReturn(Optional.empty());

		listener.annonceRetiree(message("{\"eventId\":\"report-5\",\"listingId\":9}"));
		listener.annonceRetiree(message("{\"eventId\":\"report-6\",\"listingId\":404}"));

		verify(offres, never()).findByAnnonce_IdAndStatut(anyLong(), any());
	}

	@Test
	void rejectsAMessageItCannotReadWithoutRequeuingIt() {
		assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.annonceRetiree(message("pas du json")));
		assertThrows(AmqpRejectAndDontRequeueException.class,
				() -> listener.annonceRetiree(message("{\"eventId\":\"report-7\"}")));
		verify(annonces, never()).lockById(anyLong());
	}

}
