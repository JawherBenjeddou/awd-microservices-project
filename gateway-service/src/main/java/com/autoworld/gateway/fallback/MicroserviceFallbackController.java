package com.autoworld.gateway.fallback;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;

@RestController
public class MicroserviceFallbackController {

	@RequestMapping("/fallback/ms")
	public ResponseEntity<Map<String, String>> fallback(ServerWebExchange exchange) {
		return indisponible("vehicle-rental-service", exchange);
	}

	@RequestMapping("/fallback/professional")
	public ResponseEntity<Map<String, String>> fallbackProfessional(ServerWebExchange exchange) {
		return indisponible("professional-service", exchange);
	}

	private ResponseEntity<Map<String, String>> indisponible(String service, ServerWebExchange exchange) {
		Map<String, String> body = Map.of(
				"service", service,
				"message", "Le microservice demandé est temporairement indisponible.",
				"path", exchange.getRequest().getURI().getPath());
		return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
	}
}
