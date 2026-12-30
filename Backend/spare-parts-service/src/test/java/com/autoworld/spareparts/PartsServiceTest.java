package com.autoworld.spareparts;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import com.autoworld.spareparts.domain.CommandePieces;
import com.autoworld.spareparts.domain.StatutCommande;
import com.autoworld.spareparts.repository.CommandePiecesRepository;
import com.autoworld.spareparts.repository.OffrePieceRepository;
import com.autoworld.spareparts.repository.PieceRepository;
import com.autoworld.spareparts.events.PartsEvents;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "eureka.client.enabled=false")
@org.springframework.security.test.context.support.WithMockUser(roles = {"USER", "ADMIN"})
@AutoConfigureMockMvc
@ActiveProfiles("demo")
class PartsServiceTest {

    @Autowired MockMvc http;
    @Autowired JdbcTemplate jdbc;
    @Autowired PieceRepository pieces;
    @Autowired OffrePieceRepository offres;
    @Autowired CommandePiecesRepository commandes;
    @Autowired PartsEvents events;

    @Test
    void rechercheParReferenceEtVehicule() throws Exception {
        http.perform(get("/api/parts/search").param("reference", "flt-001"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].reference").value("FLT-001"));
        http.perform(get("/api/parts/search").param("marque", "renault").param("modele", "clio")
                        .param("annee", "2016"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].reference").value("FLT-001"));
        http.perform(get("/api/parts/search").param("marque", "Renault"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void publieUneOffrePuisLitLeDetailEtLeStock() throws Exception {
        long pieceId = idPiece("BAT-001");
        http.perform(post("/api/parts/offers").contentType(MediaType.APPLICATION_JSON).content("""
                {"pieceId":%d,"vendeurId":550,"etat":"RECONDITIONNEE","prix":212.50,"stock":3}
                """.formatted(pieceId)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.vendeurId").value(550));
        http.perform(get("/api/parts/{id}", pieceId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.offres", hasSize(2)));
        http.perform(get("/api/parts/{id}/availability", pieceId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.stockTotal").value(7))
                .andExpect(jsonPath("$.prixMinimum").value(212.50));
        http.perform(get("/api/parts/{id}", Long.MAX_VALUE)).andExpect(status().isNotFound());
        http.perform(get("/api/parts/{id}/availability", Long.MAX_VALUE)).andExpect(status().isNotFound());
    }

    @Test
    void refuseUneOffreInvalide() throws Exception {
        http.perform(post("/api/parts/offers").contentType(MediaType.APPLICATION_JSON).content("""
                {"pieceId":1,"vendeurId":550,"etat":"NEUVE","prix":-5,"stock":3}
                """)).andExpect(status().isBadRequest());
    }

    @Test
    void controleLeStockEtNePersistePasSansPaiementMs6() throws Exception {
        var offre = offres.findByPiece_IdOrderByPrixAscIdAsc(idPiece("FLT-001")).get(0);
        long nombreAvant = commandes.count();
        http.perform(post("/api/parts-orders").contentType(MediaType.APPLICATION_JSON).content("""
                {"acheteurId":901,"lignes":[{"offreId":%d,"quantite":1}]}
                """.formatted(offre.id())))
                .andExpect(status().isServiceUnavailable());
        http.perform(post("/api/parts-orders").contentType(MediaType.APPLICATION_JSON).content("""
                {"acheteurId":901,"lignes":[{"offreId":%d,"quantite":8},{"offreId":%d,"quantite":8}]}
                """.formatted(offre.id(), offre.id())))
                .andExpect(status().isConflict());
        http.perform(post("/api/parts-orders").contentType(MediaType.APPLICATION_JSON).content("""
                {"acheteurId":901,"lignes":[]}
                """)).andExpect(status().isBadRequest());
        assertEquals(nombreAvant, commandes.count());
        assertEquals(offre.stock(), offres.findById(offre.id()).orElseThrow().stock());
        http.perform(get("/api/parts-orders/history").param("acheteurId", "901"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void expedieUneCommandePayeeIssueUniquementDesDonneesDeTest() throws Exception {
        var offre = offres.findByPiece_IdOrderByPrixAscIdAsc(idPiece("RET-001")).get(0);
        var commande = new CommandePieces(902L, Instant.now(), new BigDecimal("115.00"), 700L, StatutCommande.PAYEE);
        commande.ajouterLigne(offre, 1);
        long id = commandes.saveAndFlush(commande).id();
        String expedition = """
                {"transporteur":"Transport Test","numeroSuivi":"TEST-001","livraisonPrevue":"%s"}
                """.formatted(LocalDate.now().plusDays(3));
        http.perform(put("/api/parts-orders/{id}/ship", id).contentType(MediaType.APPLICATION_JSON).content(expedition))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("EXPEDIEE"))
                .andExpect(jsonPath("$.expedition.numeroSuivi").value("TEST-001"));
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from parts_event_outbox where routing_key = 'PartOrderShipped' and payload like ?",
                Integer.class, "%\"orderId\":" + id + ",%"));
        http.perform(get("/api/parts-orders/history").param("acheteurId", "902"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].expedition.numeroSuivi").value("TEST-001"));
        http.perform(put("/api/parts-orders/{id}/ship", id).contentType(MediaType.APPLICATION_JSON).content(expedition))
                .andExpect(status().isConflict());
        http.perform(put("/api/parts-orders/{id}/ship", Long.MAX_VALUE)
                        .contentType(MediaType.APPLICATION_JSON).content(expedition))
                .andExpect(status().isNotFound());
    }

    @Test
    void confirmeUnPaiementUneSeuleFoisEtRetireLeStock() {
        var offre = offres.findByPiece_IdOrderByPrixAscIdAsc(idPiece("RET-001")).get(0);
        int stock = offre.stock();
        var commande = new CommandePieces(903L, Instant.now(), offre.prix(), null,
                StatutCommande.EN_ATTENTE_PAIEMENT);
        commande.ajouterLigne(offre, 1);
        long id = commandes.saveAndFlush(commande).id();
        var event = new PartsEvents.PaymentCompleted("payment-test-903", 1, id, 903L, offre.prix());
        events.paymentCompleted(event);
        events.paymentCompleted(event);
        assertEquals(StatutCommande.PAYEE, commandes.findById(id).orElseThrow().statut());
        assertEquals(stock - 1, offres.findById(offre.id()).orElseThrow().stock());
    }

    @Test
    void retireSeulementLesOffresAssocieesEtRefuseUneNouvelleOffre() throws Exception {
        String payload = """
                {"pieceId":1,"vendeurId":950,"etat":"NEUVE","prix":25,"stock":3,"listingId":987654}
                """;
        http.perform(post("/api/parts/offers").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isCreated());
        var event = new PartsEvents.ListingRemoved("listing-test-987654", 1, 987654);
        events.listingRemoved(event);
        events.listingRemoved(event);
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from offres_pieces where listing_id = ? and desactivee = true", Integer.class, 987654));
        http.perform(post("/api/parts/offers").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isConflict());
    }

    @Test
    void simuleUneIndisponibiliteDuCataloguePuisLeRetablit() throws Exception {
        http.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.components.parts.status").value("UP"))
                .andExpect(jsonPath("$.components.db.details.database").value("H2"));
        try {
            http.perform(put("/demo/catalogue/availability").param("disponible", "false"))
                    .andExpect(status().isOk());
            http.perform(get("/actuator/health")).andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.components.parts.details.simulation").value(true))
                    .andExpect(jsonPath("$.components.db.status").value("UP"));
            http.perform(get("/api/parts/search").param("q", "BAT")).andExpect(status().isServiceUnavailable());
        } finally {
            http.perform(put("/demo/catalogue/availability").param("disponible", "true"))
                    .andExpect(status().isOk());
        }
        http.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }


    @Test
    void documenteLesErreursEtConserveLOrigineDuPortail() throws Exception {
        http.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.servers[0].url").value("/"))
                .andExpect(jsonPath("$.paths['/api/parts/offers'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/demo/catalogue/availability']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/parts-orders'].post.responses['503'].content['application/problem+json']").exists())
                .andExpect(jsonPath("$.paths['/api/parts-orders/{id}/ship'].put.responses['409']").exists());
    }

    @Test
    void laBaseInterditUnStockNegatifMemeSansControleur() {
        long id = offres.findByPiece_IdOrderByPrixAscIdAsc(idPiece("FLT-001")).get(0).id();
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("update offres_pieces set stock = -1 where id = ?", id));
    }

    @Test
    void retourneLesChampsInvalidesEnProblemDetail() throws Exception {
        http.perform(post("/api/parts/offers").contentType(MediaType.APPLICATION_JSON).content("""
                {"pieceId":1,"vendeurId":550,"etat":"NEUVE","prix":-5,"stock":3}
                """)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erreurs[0].champ").value("prix"));
    }

    @Test
    void refuseUnTotalQuiDepasseLaPrecisionDeCommande() throws Exception {
        long pieceId = idPiece("PLQ-001");
        http.perform(post("/api/parts/offers").contentType(MediaType.APPLICATION_JSON).content("""
                {"pieceId":%d,"vendeurId":551,"etat":"NEUVE","prix":9999999999.99,"stock":3}
                """.formatted(pieceId))).andExpect(status().isCreated());
        long offreId = offres.findByPiece_IdOrderByPrixAscIdAsc(pieceId).stream()
                .filter(offre -> offre.vendeurId() == 551).findFirst().orElseThrow().id();
        http.perform(post("/api/parts-orders").contentType(MediaType.APPLICATION_JSON).content("""
                {"acheteurId":901,"lignes":[{"offreId":%d,"quantite":2}]}
                """.formatted(offreId))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Montant de commande trop élevé."));
    }

    private long idPiece(String reference) {
        return pieces.rechercher(null, reference, null, null, null).get(0).id();
    }
}
