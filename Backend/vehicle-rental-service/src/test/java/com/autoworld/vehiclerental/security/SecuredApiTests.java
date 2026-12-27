package com.autoworld.vehiclerental.security;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.autoworld.vehiclerental.entity.CategorieLocation;
import com.autoworld.vehiclerental.entity.Tarif;
import com.autoworld.vehiclerental.entity.VehiculeLocation;
import com.autoworld.vehiclerental.repository.VehiculeLocationRepository;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Securite de la plateforme (autoworld.security.enabled=true) : roles Keycloak, client tire du jeton,
 * agence du professionnel demandee a MS5, et jeton relaye par OpenFeign a travers le disjoncteur.
 * MS5 et MS6 sont remplaces par un serveur HTTP local qui parle leur vrai contrat et note le jeton recu.
 */
@SpringBootTest(properties = {"autoworld.security.enabled=true",
		"spring.datasource.url=jdbc:h2:mem:rental_secured;MODE=MySQL;DB_CLOSE_DELAY=-1"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecuredApiTests {

	/** Dernier en-tete Authorization recu par chemin. */
	private static final Map<String, String> JETONS = new ConcurrentHashMap<>();
	private static final HttpServer PLATEFORME = demarrer();

	@DynamicPropertySource
	static void pointerVersLaPlateforme(DynamicPropertyRegistry registry) {
		String url = "http://localhost:" + PLATEFORME.getAddress().getPort();
		registry.add("autoworld.services.profiles.url", () -> url);
		registry.add("autoworld.services.payments.url", () -> url);
	}

	@AfterAll
	static void arreter() {
		PLATEFORME.stop(0);
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private VehiculeLocationRepository vehiculeRepository;

	@Test
	void anonymousCallsAreRejectedButTheApiDocsStayPublic() throws Exception {
		mockMvc.perform(get("/api/rentals/vehicles")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/bookings")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
	}

	@Test
	void aCustomerBrowsesTheCatalogueButCannotManageTheFleet() throws Exception {
		mockMvc.perform(get("/api/rentals/vehicles").with(client(2))).andExpect(status().isOk());
		mockMvc.perform(post("/api/rentals/vehicles").with(client(2))
				.contentType(MediaType.APPLICATION_JSON).content(vehicule(3)))
				.andExpect(status().isForbidden());
	}

	@Test
	void anAgencyManagesOnlyItsOwnFleet() throws Exception {
		mockMvc.perform(post("/api/rentals/vehicles").with(agence("agence-3"))
				.contentType(MediaType.APPLICATION_JSON).content(vehicule(3)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.agenceId", is(3)));
		assertEquals("Bearer agence-3", JETONS.get("/api/pros/me"), "le jeton doit etre relaye a MS5");

		mockMvc.perform(post("/api/rentals/vehicles").with(agence("agence-3"))
				.contentType(MediaType.APPLICATION_JSON).content(vehicule(7)))
				.andExpect(status().isForbidden());

		Long vehiculeId = creerVehicule(3L);
		String tarif = "{\"prixJour\":100,\"prixSemaine\":600,\"caution\":500,\"kmInclusParJour\":200}";
		mockMvc.perform(put("/api/rentals/vehicles/" + vehiculeId + "/pricing").with(agence("agence-7"))
				.contentType(MediaType.APPLICATION_JSON).content(tarif))
				.andExpect(status().isForbidden());
		mockMvc.perform(put("/api/rentals/vehicles/" + vehiculeId + "/pricing").with(agence("sans-agence"))
				.contentType(MediaType.APPLICATION_JSON).content(tarif))
				.andExpect(status().isForbidden());
		mockMvc.perform(put("/api/rentals/vehicles/" + vehiculeId + "/pricing").with(admin())
				.contentType(MediaType.APPLICATION_JSON).content(tarif))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.tarif.prixJour").value(100.0))
				.andExpect(jsonPath("$.tarif.caution").value(500.0));
	}

	@Test
	void aBookingBelongsToTheProfileOfTheToken() throws Exception {
		Long vehiculeId = creerVehicule(3L);
		LocalDate debut = LocalDate.now().plusDays(30);
		String demande = "{\"vehiculeId\":" + vehiculeId + ",\"clientId\":\"999\",\"dateDebut\":\"" + debut
				+ "\",\"dateFin\":\"" + debut.plusDays(3) + "\"}";

		String reponse = mockMvc.perform(post("/api/bookings").with(client(2))
				.contentType(MediaType.APPLICATION_JSON).content(demande))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.clientId", is("2")))
				.andExpect(jsonPath("$.paiementId", is(77)))
				.andExpect(jsonPath("$.statut", is("EN_ATTENTE_PAIEMENT")))
				.andReturn().getResponse().getContentAsString();
		String id = reponse.replaceAll("^\\{\"id\":(\\d+).*$", "$1");
		assertEquals("Bearer client-2", JETONS.get("/api/payments"),
				"le jeton doit traverser le thread du disjoncteur jusqu'a MS6");

		// Un autre client ne voit ni ne touche cette reservation
		mockMvc.perform(get("/api/bookings/" + id).with(client(5))).andExpect(status().isForbidden());
		mockMvc.perform(get("/api/bookings?clientId=2").with(client(5)))
				.andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
		mockMvc.perform(get("/api/bookings").with(client(2)))
				.andExpect(status().isOk()).andExpect(jsonPath("$[0].id", is(Integer.valueOf(id))));
		mockMvc.perform(get("/api/bookings/history").with(client(2)))
				.andExpect(status().isOk()).andExpect(jsonPath("$[0].clientId", is("2")));

		// Seule l'agence du vehicule traite la reservation
		mockMvc.perform(put("/api/bookings/" + id + "/decision").with(client(2))
				.contentType(MediaType.APPLICATION_JSON).content("{\"decision\":\"REFUSER\"}"))
				.andExpect(status().isForbidden());
		mockMvc.perform(put("/api/bookings/" + id + "/decision").with(agence("agence-7"))
				.contentType(MediaType.APPLICATION_JSON).content("{\"decision\":\"REFUSER\"}"))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/bookings").with(agence("agence-7")))
				.andExpect(status().isOk()).andExpect(jsonPath("$[?(@.id == " + id + ")]", hasSize(0)));
		mockMvc.perform(get("/api/bookings").with(agence("agence-3")))
				.andExpect(status().isOk()).andExpect(jsonPath("$[?(@.id == " + id + ")]", hasSize(1)));
		mockMvc.perform(put("/api/bookings/" + id + "/decision").with(agence("agence-3"))
				.contentType(MediaType.APPLICATION_JSON).content("{\"decision\":\"REFUSER\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.statut", is("ANNULEE")));
	}

	@Test
	void anAccountWithoutProfileCannotBook() throws Exception {
		Long vehiculeId = creerVehicule(3L);
		LocalDate debut = LocalDate.now().plusDays(60);
		mockMvc.perform(post("/api/bookings")
				.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"vehiculeId\":" + vehiculeId + ",\"dateDebut\":\"" + debut + "\",\"dateFin\":\""
						+ debut.plusDays(2) + "\"}"))
				.andExpect(status().isForbidden());
	}

	private static RequestPostProcessor client(int profileId) {
		return jwt().jwt(token -> token.tokenValue("client-" + profileId).claim("profile_id", profileId))
				.authorities(new SimpleGrantedAuthority("ROLE_USER"));
	}

	private static RequestPostProcessor agence(String jeton) {
		return jwt().jwt(token -> token.tokenValue(jeton).claim("profile_id", 40))
				.authorities(new SimpleGrantedAuthority("ROLE_USER"), new SimpleGrantedAuthority("ROLE_PRO"));
	}

	private static RequestPostProcessor admin() {
		return jwt().jwt(token -> token.tokenValue("admin").claim("profile_id", 1))
				.authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
	}

	private static String vehicule(int agenceId) {
		return "{\"agenceId\":" + agenceId + ",\"marque\":\"Kia\",\"modele\":\"Rio\",\"annee\":2024,"
				+ "\"categorie\":\"CITADINE\",\"nbPlaces\":5,\"ville\":\"Tunis\"}";
	}

	private Long creerVehicule(Long agenceId) {
		VehiculeLocation vehicule = new VehiculeLocation();
		vehicule.setAgenceId(agenceId);
		vehicule.setMarque("Kia");
		vehicule.setModele("Rio");
		vehicule.setAnnee(2024);
		vehicule.setCategorie(CategorieLocation.CITADINE);
		vehicule.setNbPlaces(5);
		vehicule.setVille("Tunis");
		vehicule.setTarif(new Tarif(BigDecimal.valueOf(90), BigDecimal.valueOf(560), BigDecimal.valueOf(500), 250));
		return vehiculeRepository.saveAndFlush(vehicule).getId();
	}

	private static HttpServer demarrer() {
		try {
			HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
			server.setExecutor(Executors.newFixedThreadPool(4));
			server.createContext("/api/", SecuredApiTests::repondre);
			server.start();
			return server;
		}
		catch (IOException exception) {
			throw new IllegalStateException(exception);
		}
	}

	/** Contrat reel de MS5 (pros/me, pros/{id}/verified) et de MS6 (POST payments). */
	private static void repondre(HttpExchange exchange) throws IOException {
		String path = exchange.getRequestURI().getPath();
		String jeton = exchange.getRequestHeaders().getFirst("Authorization");
		JETONS.put(path, jeton == null ? "" : jeton);
		int status = 200;
		String body;
		if (path.equals("/api/pros/me")) {
			if (jeton != null && jeton.startsWith("Bearer agence-")) {
				String id = jeton.substring("Bearer agence-".length());
				body = "{\"id\":" + id + ",\"publicId\":\"aaaaaaaa-0000-0000-0000-000000000003\",\"proprietaireId\":4,"
						+ "\"raisonSociale\":\"AutoLoc Tunis\",\"type\":\"AGENCE_LOCATION\",\"ville\":\"Tunis\","
						+ "\"statut\":\"VERIFIE\",\"horaires\":[]}";
			}
			else {
				status = jeton == null ? 401 : 404;
				body = "{\"status\":" + status + "}";
			}
		}
		else if (path.endsWith("/verified")) {
			body = "{\"proId\":3,\"keycloakId\":\"kc\",\"verified\":true,\"statut\":\"VERIFIE\","
					+ "\"type\":\"AGENCE_LOCATION\",\"raisonSociale\":\"AutoLoc Tunis\"}";
		}
		else if (path.equals("/api/payments")) {
			status = 201;
			body = "{\"paiementId\":77}";
		}
		else {
			status = 404;
			body = "{\"status\":404}";
		}
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, bytes.length);
		exchange.getResponseBody().write(bytes);
		exchange.close();
	}
}
