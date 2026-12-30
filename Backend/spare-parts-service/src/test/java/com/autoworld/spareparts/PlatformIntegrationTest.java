package com.autoworld.spareparts;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import com.autoworld.spareparts.domain.StatutCommande;
import com.autoworld.spareparts.events.PartsEvents;
import com.autoworld.spareparts.integration.PaymentClient;
import com.autoworld.spareparts.repository.CommandePiecesRepository;
import com.autoworld.spareparts.repository.OffrePieceRepository;
import com.autoworld.spareparts.security.TokenConfig;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MS4 dans la plateforme : contrat lu par MS3, commande payée par MS6 (client OpenFeign simulé),
 * cycle de vie de la commande et contrôle du propriétaire d'après le profil du jeton.
 * Base H2 séparée de celle des autres classes de test.
 */
@SpringBootTest(properties = {"eureka.client.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:parts_platform;DB_CLOSE_DELAY=-1"})
@AutoConfigureMockMvc
class PlatformIntegrationTest {

    private static final long ACHETEUR = 2;
    /** MS6 numérote ses paiements : un même identifiant ne règle jamais deux commandes. */
    private static final AtomicLong PAIEMENTS = new AtomicLong(4242);

    @Autowired MockMvc http;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired OffrePieceRepository offres;
    @Autowired CommandePiecesRepository commandes;
    @Autowired PartsEvents events;
    @Autowired PlatformTransactionManager transactions;
    @MockitoBean PaymentClient paiements;

    @BeforeEach
    void ms6OuvreLesPaiements() {
        when(paiements.ouvrir(any())).thenAnswer(appel -> new PaymentClient.Paiement(PAIEMENTS.getAndIncrement(), null));
    }

    /** Jeton du realm : le profil MS5 est dans « profile_id », les rôles viennent du convertisseur. */
    private static RequestPostProcessor profil(long id, String... roles) {
        return jwt().jwt(jeton -> jeton.claim("profile_id", id).claim("azp", "autoworld-client"))
                .authorities(List.of(roles).stream()
                        .<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role)).toList());
    }

    private static RequestPostProcessor client() {
        return profil(ACHETEUR, "USER");
    }

    private static RequestPostProcessor admin() {
        return profil(1, "USER", "ADMIN");
    }

    /** Pièce neuve du catalogue avec une seule offre : chaque test a son propre stock. */
    private long offre(String reference, String marque, String modele, String prix, int stock) {
        jdbc.update("insert into pieces (reference, nom, categorie, fabricant) values (?, ?, 'ENTRETIEN', 'Test')",
                reference, "Pièce " + reference);
        long piece = jdbc.queryForObject("select id from pieces where reference = ?", Long.class, reference);
        jdbc.update("insert into compatibilites (piece_id, marque, modele, annee_debut, annee_fin) "
                + "values (?, ?, ?, 2000, 2030)", piece, marque, modele);
        jdbc.update("insert into offres_pieces (piece_id, vendeur_id, etat, prix, stock) values (?, 1, 'NEUVE', ?, ?)",
                piece, new BigDecimal(prix), stock);
        return jdbc.queryForObject("select id from offres_pieces where piece_id = ?", Long.class, piece);
    }

    private long pieceDe(long offreId) {
        return jdbc.queryForObject("select piece_id from offres_pieces where id = ?", Long.class, offreId);
    }

    private JsonNode commander(long offreId, int quantite) throws Exception {
        String reponse = http.perform(post("/api/parts-orders").with(client())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"acheteurId":%d,"lignes":[{"offreId":%d,"quantite":%d}]}
                                """.formatted(ACHETEUR, offreId, quantite)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE_PAIEMENT"))
                .andReturn().getResponse().getContentAsString();
        return json.readTree(reponse);
    }

    private PartsEvents.PaymentCompleted paye(JsonNode commande) {
        return new PartsEvents.PaymentCompleted("evt-" + commande.get("id").asLong(), 1, commande.get("id").asLong(),
                commande.get("paiementId").asLong(), commande.get("total").decimalValue());
    }

    @Test
    void repondAuContratDeMs3() throws Exception {
        long offreId = offre("CTR-001", "Seat", "Leon", "40.00", 5);
        long piece = pieceDe(offreId);
        // Le garage de MS3 envoie la marque, le modèle et l'année du véhicule.
        http.perform(get("/api/parts/compatible").with(client())
                        .param("marque", "seat").param("modele", "LEON").param("annee", "2019"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.partId == %d)].name".formatted(piece)).value("Pièce CTR-001"))
                .andExpect(jsonPath("$.items[?(@.partId == %d)].price".formatted(piece)).value(40.0))
                .andExpect(jsonPath("$.items[?(@.partId == %d)].stock".formatted(piece)).value(5));
        http.perform(get("/api/parts/compatible").with(client())
                        .param("marque", "Seat").param("modele", "Ibiza").param("annee", "2019"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[*].partId", not(hasItem((int) piece))));
        http.perform(get("/api/parts/compatible").with(client())).andExpect(status().isBadRequest());

        http.perform(post("/api/parts/availability").with(client()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"partId\":%d,\"quantity\":3}]}".formatted(piece)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allAvailable").value(true))
                .andExpect(jsonPath("$.total").value(120.0))
                .andExpect(jsonPath("$.lines[0].unitPrice").value(40.0))
                .andExpect(jsonPath("$.lines[0].lineTotal").value(120.0))
                .andExpect(jsonPath("$.lines[0].stock").value(5));
        http.perform(post("/api/parts/availability").with(client()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"partId\":%d,\"quantity\":6}]}".formatted(piece)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allAvailable").value(false))
                .andExpect(jsonPath("$.lines[0].available").value(false));
        http.perform(post("/api/parts/availability").with(client()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"partId\":%d,\"quantity\":1},{\"partId\":%d,\"quantity\":1}]}"
                                .formatted(piece, piece)))
                .andExpect(status().isBadRequest());
        http.perform(post("/api/parts/availability").with(client()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"partId\":987654321,\"quantity\":1}]}"))
                .andExpect(status().isNotFound());
        http.perform(post("/api/parts/availability").with(client()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unConsommableUniverselConvientATousLesVehicules() throws Exception {
        long piece = pieceDe(offre("UNI-001", "*", "*", "68.00", 9));
        http.perform(get("/api/parts/compatible").with(client())
                        .param("marque", "Dacia").param("modele", "Logan").param("annee", "2021"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[*].partId", hasItem((int) piece)));
        http.perform(get("/api/parts/search").with(client())
                        .param("marque", "Dacia").param("modele", "Logan").param("annee", "2021"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[*].reference", hasItem("UNI-001")));
        // Sans critère, la recherche ouvre tout le catalogue ; une marque seule reste refusée.
        http.perform(get("/api/parts/search").with(client()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[*].reference", hasItem("UNI-001")));
        http.perform(get("/api/parts/search").with(client()).param("marque", "Dacia"))
                .andExpect(status().isBadRequest());
        // Hors des années couvertes, même un consommable universel n'est pas proposé.
        http.perform(get("/api/parts/compatible").with(client())
                        .param("marque", "Dacia").param("modele", "Logan").param("annee", "1995"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[*].partId", not(hasItem((int) piece))));
    }

    @Test
    void commandePayeeExpedieePuisRecue() throws Exception {
        long offreId = offre("CMD-001", "Seat", "Leon", "24.90", 4);
        JsonNode commande = commander(offreId, 2);
        long id = commande.get("id").asLong();
        assertEquals(0, new BigDecimal("49.80").compareTo(commande.get("total").decimalValue()));
        assertEquals("CMD-001", commande.get("lignes").get(0).get("reference").asText());
        // MS6 a ouvert le paiement ; le stock n'est retiré qu'au paiement.
        long paiement = commande.get("paiementId").asLong();
        assertEquals(4, offres.findById(offreId).orElseThrow().stock());

        http.perform(get("/api/parts-orders/{id}", id).with(client()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.paiementId").value(paiement));
        String expedition = """
                {"transporteur":"Aramex","numeroSuivi":"AW-001","livraisonPrevue":"%s"}
                """.formatted(LocalDate.now().plusDays(2));
        http.perform(put("/api/parts-orders/{id}/ship", id).with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content(expedition))
                .andExpect(status().isConflict());

        // PaymentCompleted publié par MS6, livré deux fois : appliqué une seule fois.
        events.paymentCompleted(paye(commande));
        events.paymentCompleted(paye(commande));
        assertEquals(StatutCommande.PAYEE, commandes.findById(id).orElseThrow().statut());
        assertEquals(2, offres.findById(offreId).orElseThrow().stock());

        http.perform(put("/api/parts-orders/{id}/cancel", id).with(client())).andExpect(status().isConflict());
        http.perform(put("/api/parts-orders/{id}/deliver", id).with(client())).andExpect(status().isConflict());
        http.perform(put("/api/parts-orders/{id}/ship", id).with(client())
                        .contentType(MediaType.APPLICATION_JSON).content(expedition))
                .andExpect(status().isForbidden());
        http.perform(put("/api/parts-orders/{id}/ship", id).with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content(expedition))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("EXPEDIEE"));
        http.perform(put("/api/parts-orders/{id}/deliver", id).with(client()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("LIVREE"));
        http.perform(get("/api/parts-orders/history").with(client()).param("acheteurId", "" + ACHETEUR))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.id == %d)].statut".formatted(id)).value("LIVREE"));
    }

    @Test
    void annulerUneCommandeFermeSonPaiementDansMs6() throws Exception {
        long offreId = offre("ANN-001", "Seat", "Leon", "10.00", 3);
        JsonNode commande = commander(offreId, 1);
        long id = commande.get("id").asLong();
        http.perform(put("/api/parts-orders/{id}/cancel", id).with(client()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statut").value("ANNULEE"));
        verify(paiements).rembourser(commande.get("paiementId").asLong());
        http.perform(put("/api/parts-orders/{id}/cancel", id).with(client())).andExpect(status().isConflict());
        // Un paiement arrivé après l'annulation n'est pas appliqué : MS6 le rembourse.
        events.paymentCompleted(paye(commande));
        verify(paiements, times(2)).rembourser(commande.get("paiementId").asLong());
        assertEquals(StatutCommande.ANNULEE, commandes.findById(id).orElseThrow().statut());
        assertEquals(3, offres.findById(offreId).orElseThrow().stock());
    }

    @Test
    void leDernierExemplaireVaAuPremierPayeurLeSecondEstRembourse() throws Exception {
        long offreId = offre("DER-001", "Seat", "Leon", "115.00", 1);
        JsonNode premiere = commander(offreId, 1);
        JsonNode seconde = commander(offreId, 1);
        events.paymentCompleted(paye(premiere));
        assertEquals(0, offres.findById(offreId).orElseThrow().stock());

        assertThrows(PartsEvents.StockEpuise.class, () -> events.paymentCompleted(paye(seconde)));
        verify(paiements, never()).rembourser(seconde.get("paiementId").asLong());
        events.annulerFauteDeStock(paye(seconde));
        assertEquals(StatutCommande.ANNULEE, commandes.findById(seconde.get("id").asLong()).orElseThrow().statut());
        assertEquals(StatutCommande.PAYEE, commandes.findById(premiere.get("id").asLong()).orElseThrow().statut());
        verify(paiements).rembourser(seconde.get("paiementId").asLong());
    }

    /**
     * Le paiement lit les offres de la commande avant de les verrouiller. Entre les deux, un autre
     * paiement peut retirer du stock : l'offre est relue sous le verrou, pas reprise de la première lecture.
     */
    @Test
    void lePaiementCompteLeStockLuSousLeVerrou() throws Exception {
        long offreId = offre("VER-001", "Seat", "Leon", "10.00", 5);
        JsonNode commande = commander(offreId, 2);
        var paiement = new TransactionTemplate(transactions);
        var autrePaiement = new TransactionTemplate(transactions);
        autrePaiement.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        assertThrows(PartsEvents.StockEpuise.class, () -> paiement.executeWithoutResult(etat -> {
            assertEquals(5, offres.findById(offreId).orElseThrow().stock());
            autrePaiement.executeWithoutResult(autre -> offres.findById(offreId).orElseThrow().retirerStock(4));
            events.paymentCompleted(paye(commande));
        }));
        assertEquals(1, offres.findById(offreId).orElseThrow().stock());
        assertEquals(StatutCommande.EN_ATTENTE_PAIEMENT,
                commandes.findById(commande.get("id").asLong()).orElseThrow().statut());
    }

    @Test
    void uneCommandeNAppartientQuASonAcheteur() throws Exception {
        long offreId = offre("PRO-001", "Seat", "Leon", "15.00", 6);
        long id = commander(offreId, 1).get("id").asLong();
        String pourUnAutre = """
                {"acheteurId":77,"lignes":[{"offreId":%d,"quantite":1}]}
                """.formatted(offreId);
        http.perform(post("/api/parts-orders").with(client()).contentType(MediaType.APPLICATION_JSON)
                .content(pourUnAutre)).andExpect(status().isForbidden());
        http.perform(get("/api/parts-orders/{id}", id).with(profil(77, "USER"))).andExpect(status().isForbidden());
        http.perform(put("/api/parts-orders/{id}/cancel", id).with(profil(77, "USER")))
                .andExpect(status().isForbidden());
        http.perform(get("/api/parts-orders/history").with(profil(77, "USER")).param("acheteurId", "" + ACHETEUR))
                .andExpect(status().isForbidden());
        http.perform(get("/api/parts-orders").with(client())).andExpect(status().isForbidden());
        // L'administrateur prépare les expéditions : il voit toutes les commandes.
        http.perform(get("/api/parts-orders").with(admin()).param("statut", "EN_ATTENTE_PAIEMENT"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[*].id", hasItem((int) id)));
        http.perform(get("/api/parts-orders/{id}", id).with(admin())).andExpect(status().isOk());
        http.perform(get("/api/parts-orders/{id}", 987654321).with(admin())).andExpect(status().isNotFound());
        http.perform(get("/api/parts-orders/{id}", id)).andExpect(status().isUnauthorized());
    }

    @Test
    void sansReponseDeMs6RienNEstEcrit() throws Exception {
        long offreId = offre("KO-001", "Seat", "Leon", "15.00", 6);
        when(paiements.ouvrir(any())).thenThrow(new IllegalStateException("MS6 arrêté"));
        long avant = commandes.count();
        http.perform(post("/api/parts-orders").with(client()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"acheteurId":%d,"lignes":[{"offreId":%d,"quantite":1}]}
                        """.formatted(ACHETEUR, offreId)))
                .andExpect(status().isServiceUnavailable());
        assertEquals(avant, commandes.count());
    }

    @Test
    void accepteLeJetonDuRealmPartage() {
        var base = Jwt.withTokenValue("t").header("alg", "RS256").subject("u").issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60));
        // Keycloak place le client dans « azp » ; un jeton avec « aud » reste accepté.
        assertTrue(TokenConfig.issuedForClient(base.claim("azp", "autoworld-client").build()));
        assertTrue(TokenConfig.issuedForClient(
                base.claim("azp", "autre").audience(List.of("autoworld-client")).build()));
        assertFalse(TokenConfig.issuedForClient(base.claim("azp", "autre").audience(List.of("account")).build()));
    }

    /** Un professionnel vérifié par MS5 (rôle PRO) établit des devis dans MS3, qui lit les pièces avec son jeton. */
    @Test
    void unProfessionnelLitLeCatalogue() throws Exception {
        var jeton = Jwt.withTokenValue("t").header("alg", "RS256").subject("u")
                .claim("realm_access", java.util.Map.of("roles", List.of("PRO", "offline_access"))).build();
        assertEquals(List.of("ROLE_PRO"), new TokenConfig().roles().convert(jeton).getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).toList());
        http.perform(get("/api/parts/compatible").with(profil(7, "PRO")).param("marque", "Seat"))
                .andExpect(status().isOk());
        http.perform(get("/api/parts-orders").with(profil(7, "PRO"))).andExpect(status().isForbidden());
    }
}
