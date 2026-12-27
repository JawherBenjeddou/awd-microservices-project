package com.autoworld.repairmaintenance.web;

import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import feign.FeignException;
import feign.RetryableException;
import feign.codec.DecodeException;

/**
 * Atelier 3/4 - traduit les erreurs d'un appel distant OpenFeign en reponses HTTP locales :
 * 404 ressource distante introuvable, 503 service arrete/absent d'Eureka, 502 JSON illisible.
 */
@RestControllerAdvice
public class RemoteServiceExceptionHandler {

	@ExceptionHandler(FeignException.NotFound.class)
	public ResponseEntity<Map<String, Object>> handleRemoteNotFound(FeignException ex) {
		return body(HttpStatus.NOT_FOUND, "Ressource distante introuvable",
				"La ressource demandee n'existe pas dans " + serviceName(ex));
	}

	@ExceptionHandler(DecodeException.class)
	public ResponseEntity<Map<String, Object>> handleDecode(DecodeException ex) {
		return body(HttpStatus.BAD_GATEWAY, "Reponse distante illisible",
				"La reponse de " + serviceName(ex) + " ne peut pas etre convertie en DTO");
	}

	@ExceptionHandler({ RetryableException.class, FeignException.ServiceUnavailable.class })
	public ResponseEntity<Map<String, Object>> handleUnavailable(Exception ex) {
		return body(HttpStatus.SERVICE_UNAVAILABLE, "Service distant indisponible",
				serviceName((FeignException) ex) + " est arrete ou absent du registre Eureka");
	}

	@ExceptionHandler(FeignException.class)
	public ResponseEntity<Map<String, Object>> handleFeign(FeignException ex) {
		return body(HttpStatus.SERVICE_UNAVAILABLE, "Erreur d'appel distant",
				"Appel a " + serviceName(ex) + " en echec (statut " + ex.status() + ")");
	}

	/** Regles metier (400/404/409) : conserve le statut et expose le motif en clair. */
	@ExceptionHandler(ResponseStatusException.class)
	public ResponseEntity<Map<String, Object>> handleStatus(ResponseStatusException ex) {
		HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
		if (status == null) {
			status = HttpStatus.INTERNAL_SERVER_ERROR;
		}
		String message = ex.getReason() != null ? ex.getReason() : status.getReasonPhrase();
		return body(status, status.getReasonPhrase(), message);
	}

	/** Nom logique du service appele, extrait de l'URL Feign (ex. http://spare-parts-service/...). */
	private String serviceName(FeignException ex) {
		if (ex.request() != null && ex.request().url() != null) {
			try {
				String host = URI.create(ex.request().url()).getHost();
				if (host != null) {
					return host;
				}
			} catch (IllegalArgumentException ignored) {
			}
		}
		return "service distant";
	}

	private ResponseEntity<Map<String, Object>> body(HttpStatus status, String error, String message) {
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("timestamp", Instant.now());
		payload.put("status", status.value());
		payload.put("error", error);
		payload.put("message", message);
		return ResponseEntity.status(status).body(payload);
	}

}
