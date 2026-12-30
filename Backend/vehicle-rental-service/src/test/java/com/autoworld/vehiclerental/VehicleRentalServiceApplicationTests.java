package com.autoworld.vehiclerental;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.autoworld.vehiclerental.entity.CategorieLocation;
import com.autoworld.vehiclerental.entity.Tarif;
import com.autoworld.vehiclerental.entity.VehiculeLocation;
import com.autoworld.vehiclerental.entity.VerificationAgence;
import com.autoworld.vehiclerental.repository.VerificationAgenceRepository;
import com.autoworld.vehiclerental.repository.VehiculeLocationRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class VehicleRentalServiceApplicationTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private VehiculeLocationRepository vehiculeRepository;

	@Autowired
	private VerificationAgenceRepository verificationAgenceRepository;

	@Test
	void contextLoads() {
	}

	@Test
	void validationErrorsUseTheUniformApiShape() throws Exception {
		mockMvc.perform(post("/api/bookings")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"vehiculeId":null,"clientId":"","dateDebut":null,"dateFin":null}
						"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status", is(400)))
				.andExpect(jsonPath("$.error", is("Bad Request")))
				.andExpect(jsonPath("$.timestamp").exists())
				.andExpect(jsonPath("$.path", is("/api/bookings")));
	}

	@Test
	void bookingForUnknownVehicleReturnsNotFound() throws Exception {
		mockMvc.perform(post("/api/bookings")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"vehiculeId":999999,"clientId":"client-test","dateDebut":"%s","dateFin":"%s"}
						""".formatted(java.time.LocalDate.now(), java.time.LocalDate.now().plusDays(2))))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status", is(404)))
				.andExpect(jsonPath("$.path", is("/api/bookings")));
	}

	@Test
	void publishingWithoutMs5OrKnownLocalVerificationReturnsServiceUnavailable() throws Exception {
		mockMvc.perform(post("/api/rentals/vehicles")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"agenceId": 7654321, "marque": "Test", "modele": "MS5",
						 "annee": 2025, "categorie": "CITADINE", "nbPlaces": 5, "ville": "Tunis"}
						"""))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status", is(503)))
				.andExpect(jsonPath("$.message", is("Impossible de vérifier l'agence auprès de MS5")));
	}

	@Test
	void openApiDocumentListsTheRentalApi() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("/api/bookings/{id}/checkin")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("/api/rentals/vehicles/search")))
				.andExpect(content().string(org.hamcrest.Matchers.not(
						org.hamcrest.Matchers.containsString("/api/test-support"))));
	}

	@Test
	void repositoriesPersistVehicleAndItsTariffInH2() {
		VehiculeLocation vehicule = new VehiculeLocation();
		vehicule.setAgenceId(987654L);
		vehicule.setMarque("Test");
		vehicule.setModele("H2");
		vehicule.setAnnee(2026);
		vehicule.setCategorie(CategorieLocation.CITADINE);
		vehicule.setNbPlaces(5);
		vehicule.setVille("Tunis");
		vehicule.setTarif(new Tarif(new java.math.BigDecimal("60.00"),
				new java.math.BigDecimal("350.00"), new java.math.BigDecimal("500.00"), 200));

		VehiculeLocation saved = vehiculeRepository.saveAndFlush(vehicule);

		assertEquals(saved.getId(), vehiculeRepository.findById(saved.getId()).orElseThrow().getId());
		assertEquals(saved.getId(), vehiculeRepository.verrouillerPourReservation(saved.getId())
				.orElseThrow().getId());
		assertTrue(vehiculeRepository.findByActifTrueAndVilleIgnoreCase("Tunis")
				.stream().anyMatch(found -> found.getId().equals(saved.getId())
						&& found.getTarif().getPrixJour().compareTo(new java.math.BigDecimal("60.00")) == 0));
	}

	@Test
	void canListVehiclesAndAddUnavailability() throws Exception {
		// Test lister tous les véhicules
		mockMvc.perform(get("/api/rentals/vehicles"))
				.andExpect(status().isOk());

		// Test lister toutes les réservations
		mockMvc.perform(get("/api/bookings"))
				.andExpect(status().isOk());

		// Créer un véhicule via POST avec résilience fallback
		verificationAgenceRepository.save(new VerificationAgence(12345L, true));
		String vehicleJson = """
				{
					"agenceId": 12345,
					"marque": "Peugeot",
					"modele": "208",
					"annee": 2024,
					"categorie": "CITADINE",
					"nbPlaces": 5,
					"ville": "Sousse"
				}
				""";
		String response = mockMvc.perform(post("/api/rentals/vehicles")
				.contentType(MediaType.APPLICATION_JSON)
				.content(vehicleJson))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.marque", is("Peugeot")))
				.andReturn().getResponse().getContentAsString();

		com.fasterxml.jackson.databind.JsonNode rootNode = new com.fasterxml.jackson.databind.ObjectMapper().readTree(response);
		long vehicleId = rootNode.get("id").asLong();

		// Ajouter une indisponibilité
		String unavailJson = """
				{
					"debut": "2026-10-01",
					"fin": "2026-10-05",
					"motif": "Contrôle technique annuel"
				}
				""";
		mockMvc.perform(post("/api/rentals/vehicles/" + vehicleId + "/unavailabilities")
				.contentType(MediaType.APPLICATION_JSON)
				.content(unavailJson))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.motif", is("Contrôle technique annuel")));

		// Lister les indisponibilités
		mockMvc.perform(get("/api/rentals/vehicles/" + vehicleId + "/unavailabilities"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].motif", is("Contrôle technique annuel")));
	}
}
