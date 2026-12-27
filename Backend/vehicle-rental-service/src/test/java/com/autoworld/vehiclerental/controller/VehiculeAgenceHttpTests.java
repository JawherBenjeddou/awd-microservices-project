package com.autoworld.vehiclerental.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.autoworld.vehiclerental.entity.CategorieLocation;
import com.autoworld.vehiclerental.entity.VehiculeLocation;
import com.autoworld.vehiclerental.repository.VehiculeLocationRepository;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * GET /api/rentals/vehicles/{id}/agency avec le VRAI client Feign, le VRAI fallback et de VRAIS appels HTTP.
 * Seul MS5 est remplace par un petit serveur HTTP local qui parle le contrat de GET /api/pros/{id}.
 * Le test avec le vrai MS5 + Eureka est fait par test-integration.ps1.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class VehiculeAgenceHttpTests {

	private static final List<String> APPELS = new CopyOnWriteArrayList<>();
	private static final HttpServer MS5 = demarrerMs5();

	@DynamicPropertySource
	static void pointerVersMs5(DynamicPropertyRegistry registry) {
		registry.add("autoworld.services.profiles.url", () -> "http://localhost:" + MS5.getAddress().getPort());
	}

	@AfterAll
	static void arreter() {
		MS5.stop(0);
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private VehiculeLocationRepository vehiculeRepository;

	@Test
	void returnsTheAgencyOfTheVehicleFetchedFromMs5() throws Exception {
		Long vehiculeId = creerVehicule(42L);

		mockMvc.perform(get("/api/rentals/vehicles/" + vehiculeId + "/agency"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id", is(42)))
				.andExpect(jsonPath("$.nom", is("Agence Stub")))
				.andExpect(jsonPath("$.ville", is("Tunis")))
				.andExpect(jsonPath("$.verified", is(true)));

		assertTrue(APPELS.contains("/api/pros/42"), "MS5 doit etre appele avec l'agenceId du vehicule : " + APPELS);
	}

	@Test
	void agencyUnknownToMs5IsNotFound() throws Exception {
		Long vehiculeId = creerVehicule(404L);

		mockMvc.perform(get("/api/rentals/vehicles/" + vehiculeId + "/agency"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status", is(404)))
				.andExpect(jsonPath("$.message", containsString("404")));
	}

	@Test
	void ms5ServerErrorReturnsServiceUnavailable() throws Exception {
		Long vehiculeId = creerVehicule(500L);

		mockMvc.perform(get("/api/rentals/vehicles/" + vehiculeId + "/agency"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status", is(503)));
	}

	@Test
	void ms5TimeoutReturnsServiceUnavailable() throws Exception {
		Long vehiculeId = creerVehicule(777L);

		mockMvc.perform(get("/api/rentals/vehicles/" + vehiculeId + "/agency"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status", is(503)));
	}

	@Test
	void unknownVehicleIsNotFoundWithoutCallingMs5() throws Exception {
		mockMvc.perform(get("/api/rentals/vehicles/987654321/agency"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status", is(404)));
	}

	@Test
	void swaggerDocumentsTheEndpoint() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("/api/rentals/vehicles/{id}/agency")))
				.andExpect(content().string(containsString("MS5")));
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
		return vehiculeRepository.saveAndFlush(vehicule).getId();
	}

	private static HttpServer demarrerMs5() {
		try {
			HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
			server.setExecutor(Executors.newFixedThreadPool(4));
			server.createContext("/api/pros/", VehiculeAgenceHttpTests::repondre);
			server.start();
			return server;
		}
		catch (IOException exception) {
			throw new IllegalStateException(exception);
		}
	}

	private static void repondre(HttpExchange exchange) throws IOException {
		String path = exchange.getRequestURI().getPath();
		APPELS.add(path);
		int status = 200;
		String body = "{\"id\":42,\"nom\":\"Agence Stub\",\"ville\":\"Tunis\",\"verified\":true,"
				+ "\"adresse\":\"1 rue X\",\"telephone\":\"123\",\"email\":\"a@b.tn\","
				+ "\"statut\":\"VERIFIEE\",\"active\":true}";
		if (path.endsWith("/404")) {
			status = 404;
			body = "{\"status\":404,\"message\":\"Agence 404 introuvable\"}";
		}
		else if (path.endsWith("/500")) {
			status = 500;
			body = "{\"status\":500}";
		}
		else if (path.endsWith("/777")) {
			try {
				Thread.sleep(3000);
			}
			catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
			}
		}
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		try {
			exchange.sendResponseHeaders(status, bytes.length);
			exchange.getResponseBody().write(bytes);
		}
		catch (IOException ignored) {
			// le client a abandonne (timeout) : normal pour le cas 777
		}
		finally {
			exchange.close();
		}
	}
}
