package tn.esprit.autoworld.gateway.fallback;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import reactor.core.publisher.Mono;

/**
 * Atelier 6 - reponse de repli du filtre CircuitBreaker (fallbackUri=forward:/fallback/ms).
 * Le repli garde la methode de la requete d'origine (GET, POST, PUT, DELETE).
 */
@RestController
public class FallbackController {

	@RequestMapping("/fallback/ms")
	public Mono<ResponseEntity<Map<String, Object>>> ms2() {
		return Mono.just(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
				"status", 503,
				"service", "vehicle-rental-service",
				"message", "Service de location temporairement indisponible. Réessayez dans un instant.",
				"degraded", true)));
	}
}
