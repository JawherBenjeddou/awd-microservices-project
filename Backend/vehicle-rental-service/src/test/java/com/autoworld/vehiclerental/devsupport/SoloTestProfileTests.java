package com.autoworld.vehiclerental.devsupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.autoworld.vehiclerental.client.PaymentsClient;
import com.autoworld.vehiclerental.client.ProfilesClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
@ActiveProfiles("solo-test")
@TestPropertySource(properties = {
		"spring.datasource.url=jdbc:h2:mem:solo_test_profile;MODE=MySQL;DB_CLOSE_DELAY=-1",
		"spring.datasource.driver-class-name=org.h2.Driver",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"spring.jpa.hibernate.ddl-auto=create-drop"
})
class SoloTestProfileTests {

	private static final int SERVER_PORT = reservePort();
	private static final String BASE_URL = "http://localhost:" + SERVER_PORT;
	private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();
	private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

	@Autowired
	private ProfilesClient profilesClient;

	@Autowired
	private PaymentsClient paymentsClient;

	@DynamicPropertySource
	static void configureLocalFeignUrls(DynamicPropertyRegistry registry) {
		registry.add("server.port", () -> SERVER_PORT);
		registry.add("autoworld.services.profiles.url", () -> "http://localhost:" + SERVER_PORT);
		registry.add("autoworld.services.payments.url", () -> "http://localhost:" + SERVER_PORT);
	}

	@Test
	void demonstratesVehicleBookingPaymentAndDamageFlowWithoutMs5Ms6OrRabbit() throws Exception {
		assertTrue(profilesClient.estVerifiee(12345L));

		Map<String, Object> vehicleRequest = Map.of(
				"agenceId", 12345,
				"marque", "Peugeot",
				"modele", "Solo test",
				"annee", 2024,
				"categorie", "CITADINE",
				"nbPlaces", 5,
				"ville", "Tunis");
		HttpResponse<String> vehicleResponse = request("POST", "/api/rentals/vehicles", vehicleRequest);
		assertEquals(201, vehicleResponse.statusCode());
		Long vehicleId = idFrom(readMap(vehicleResponse));

		Map<String, Object> tariffRequest = Map.of(
				"prixJour", new BigDecimal("60.00"),
				"prixSemaine", new BigDecimal("350.00"),
				"caution", new BigDecimal("500.00"),
				"kmInclusParJour", 200);
		HttpResponse<String> tariffResponse = request("PUT",
				"/api/rentals/vehicles/" + vehicleId + "/pricing", tariffRequest);
		assertEquals(200, tariffResponse.statusCode());

		Map<String, Object> bookingRequest = Map.of(
				"vehiculeId", vehicleId,
				"clientId", "solo-test-client",
				"dateDebut", LocalDate.now().plusDays(10).toString(),
				"dateFin", LocalDate.now().plusDays(12).toString());
		HttpResponse<String> bookingResponse = request("POST", "/api/bookings", bookingRequest);
		assertEquals(201, bookingResponse.statusCode());
		Map<String, Object> booking = readMap(bookingResponse);
		Long bookingId = ((Number) booking.get("id")).longValue();
		Long paymentId = ((Number) booking.get("paiementId")).longValue();
		assertEquals("PENDING", paymentsClient.statut(paymentId).statut());

		HttpResponse<String> confirmationResponse = request(
				"POST", "/api/test-support/payments/" + paymentId + "/complete", null);
		assertEquals(200, confirmationResponse.statusCode());
		assertEquals("COMPLETED", paymentsClient.statut(paymentId).statut());

		Map<String, Object> inspection = Map.of(
				"kilometrage", 12000,
				"niveauCarburant", 80);
		HttpResponse<String> checkinResponse = request(
				"POST", "/api/bookings/" + bookingId + "/checkin", inspection);
		assertEquals(201, checkinResponse.statusCode());

		Map<String, Object> checkout = Map.of(
				"kilometrage", 12100,
				"niveauCarburant", 70,
				"dommages", "Rayure de démonstration");
		HttpResponse<String> checkoutResponse = request(
				"POST", "/api/bookings/" + bookingId + "/checkout", checkout);
		assertEquals(201, checkoutResponse.statusCode());

		HttpResponse<String> damageEvents = request("GET", "/api/test-support/events/damages", null);
		assertEquals(200, damageEvents.statusCode());
		assertEquals(1, OBJECT_MAPPER.readTree(damageEvents.body()).size());
	}

	private static HttpResponse<String> request(String method, String path, Object body) throws Exception {
		HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(BASE_URL + path));
		if (body == null) {
			builder.method(method, HttpRequest.BodyPublishers.noBody());
		}
		else {
			builder.header("Content-Type", "application/json")
					.method(method, HttpRequest.BodyPublishers.ofString(OBJECT_MAPPER.writeValueAsString(body)));
		}
		return HTTP_CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());
	}

	private static Map<String, Object> readMap(HttpResponse<String> response) throws Exception {
		return OBJECT_MAPPER.readValue(response.body(), new TypeReference<>() {
		});
	}

	private static Long idFrom(Map<String, Object> response) {
		return ((Number) response.get("id")).longValue();
	}

	private static int reservePort() {
		try (ServerSocket socket = new ServerSocket(0)) {
			return socket.getLocalPort();
		}
		catch (IOException exception) {
			throw new ExceptionInInitializerError(exception);
		}
	}
}
