package com.autoworld.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cloud.circuitbreaker.resilience4j.ReactiveResilience4JCircuitBreakerFactory;
import org.springframework.test.context.ActiveProfiles;

import reactor.core.publisher.Mono;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ApiGatewayApplicationTests {

	@LocalServerPort
	private int port;

	@Autowired
	private ReactiveResilience4JCircuitBreakerFactory circuitBreakerFactory;

	@Test
	void fallbackReturnsServiceUnavailableAndIdentifiesTheUnavailableService() throws Exception {
		HttpResponse<String> response = get("/fallback/ms");

		assertEquals(503, response.statusCode());
		assertTrue(response.body().contains("\"service\":\"vehicle-rental-service\""));
		assertTrue(response.body().contains("\"path\":\"/fallback/ms\""));
	}

	@Test
	void unavailableRentalServiceIsRoutedToFallback() throws Exception {
		HttpResponse<String> response = get("/api/rentals/vehicles");

		assertEquals(503, response.statusCode());
		assertTrue(response.body().contains("\"service\":\"vehicle-rental-service\""));
	}

	@Test
	void vehicleSalesHealthRouteUsesServiceDiscovery() throws Exception {
		HttpResponse<String> response = get("/services/vehicle-sales/actuator/health");

		assertEquals(503, response.statusCode());
	}

	@Test
	void openApiCatalogIsAvailable() throws Exception {
		HttpResponse<String> response = get("/v3/api-docs");

		assertEquals(200, response.statusCode());
		assertTrue(response.body().contains("\"openapi\""));
	}

	@Test
	void actuatorExposesApplicationInfoAndHealthProbes() throws Exception {
		HttpResponse<String> info = get("/actuator/info");
		HttpResponse<String> liveness = get("/actuator/health/liveness");
		HttpResponse<String> readiness = get("/actuator/health/readiness");

		assertEquals(200, info.statusCode());
		assertTrue(info.body().contains("\"name\":\"api-gateway\""));
		assertEquals(200, liveness.statusCode());
		assertTrue(liveness.body().contains("\"status\":\"UP\""));
		assertEquals(200, readiness.statusCode());
		assertTrue(readiness.body().contains("\"status\":\"UP\""));
	}

	@Test
	void resilienceConfigurationDefinesTimeoutThresholdAndWindow() {
		circuitBreakerFactory.create("vehicleRental")
				.run(Mono.just("ok"), error -> Mono.just("fallback"))
				.block();
		String timeoutFallback = circuitBreakerFactory.create("vehicleRental")
				.run(Mono.<String>never(), error -> Mono.just("timeout-fallback"))
				.block(Duration.ofSeconds(5));

		var breakerConfig = circuitBreakerFactory.getCircuitBreakerRegistry()
				.circuitBreaker("vehicleRental").getCircuitBreakerConfig();
		var timeLimiterConfig = circuitBreakerFactory.getTimeLimiterRegistry()
				.timeLimiter("vehicleRental").getTimeLimiterConfig();

		assertEquals(4, breakerConfig.getSlidingWindowSize());
		assertEquals(2, breakerConfig.getMinimumNumberOfCalls());
		assertEquals(50.0f, breakerConfig.getFailureRateThreshold());
		assertEquals(2, breakerConfig.getPermittedNumberOfCallsInHalfOpenState());
		assertEquals(15_000L, breakerConfig.getWaitIntervalFunctionInOpenState().apply(1));
		assertEquals(Duration.ofSeconds(3), timeLimiterConfig.getTimeoutDuration());
		assertEquals("timeout-fallback", timeoutFallback);
	}

	private HttpResponse<String> get(String path) throws Exception {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
				.GET()
				.build();
		return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
	}
}
