package tn.esprit.autoworld.vehiclesales.exception;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import feign.FeignException;
import feign.RetryableException;
import feign.codec.DecodeException;

@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	/** A business rule refuses the request (listing not published, duplicate offer) -> 409. */
	@ExceptionHandler(ConflictException.class)
	@ResponseStatus(HttpStatus.CONFLICT)
	public Map<String, Object> handleConflict(ConflictException ex) {
		return body(HttpStatus.CONFLICT, ex.getMessage());
	}

	/** Same offer saved twice at the same time: the unique constraint catches it -> 409. */
	@ExceptionHandler(DataIntegrityViolationException.class)
	@ResponseStatus(HttpStatus.CONFLICT)
	public Map<String, Object> handleDataIntegrity(DataIntegrityViolationException ex) {
		return body(HttpStatus.CONFLICT, "The request conflicts with existing data");
	}

	/** Input breaks a business rule (offer date in the future) -> 400. */
	@ExceptionHandler(BadRequestException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	public Map<String, Object> handleBadRequest(BadRequestException ex) {
		return body(HttpStatus.BAD_REQUEST, ex.getMessage());
	}

	// ---- Errors of remote calls (OpenFeign). The most specific handler wins. ----

	/** The remote service answered 404 -> 404. */
	@ExceptionHandler(FeignException.NotFound.class)
	@ResponseStatus(HttpStatus.NOT_FOUND)
	public Map<String, Object> handleRemoteNotFound(FeignException.NotFound ex) {
		return body(HttpStatus.NOT_FOUND, "Remote resource not found: " + ex.request().url());
	}

	/** The remote JSON could not be converted to the DTO -> 502. */
	@ExceptionHandler(DecodeException.class)
	@ResponseStatus(HttpStatus.BAD_GATEWAY)
	public Map<String, Object> handleDecode(DecodeException ex) {
		log.warn("Unreadable response from a remote service", ex);
		return body(HttpStatus.BAD_GATEWAY, "Unreadable response from a remote service");
	}

	/** Connection refused or timeout: the instance is stopped -> 503. */
	@ExceptionHandler(RetryableException.class)
	@ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
	public Map<String, Object> handleRetryable(RetryableException ex) {
		return body(HttpStatus.SERVICE_UNAVAILABLE, "Remote service unreachable: " + ex.getMessage());
	}

	/**
	 * Any other remote error. When the service is absent from Eureka, the load balancer answers
	 * 503 "Load balancer does not contain an instance for the service" and it lands here -> 503.
	 */
	@ExceptionHandler(FeignException.class)
	@ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
	public Map<String, Object> handleFeign(FeignException ex) {
		log.warn("Remote call failed with status {}: {}", ex.status(), ex.getMessage());
		return body(HttpStatus.SERVICE_UNAVAILABLE, "Remote service unavailable (status " + ex.status() + ")");
	}

	/** Unknown id -> 404. */
	@ExceptionHandler(ResourceNotFoundException.class)
	@ResponseStatus(HttpStatus.NOT_FOUND)
	public Map<String, Object> handleNotFound(ResourceNotFoundException ex) {
		return body(HttpStatus.NOT_FOUND, ex.getMessage());
	}

	/** @Valid failed -> 400 with one message per invalid field. */
	@ExceptionHandler(MethodArgumentNotValidException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	public Map<String, Object> handleValidation(MethodArgumentNotValidException ex) {
		Map<String, String> fieldErrors = new LinkedHashMap<>();
		ex.getBindingResult().getFieldErrors()
				.forEach(error -> fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage()));
		Map<String, Object> body = body(HttpStatus.BAD_REQUEST, "Validation failed");
		body.put("fieldErrors", fieldErrors);
		return body;
	}

	/** Missing or malformed JSON, or an unknown enum value -> 400. */
	@ExceptionHandler(HttpMessageNotReadableException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	public Map<String, Object> handleUnreadableBody(HttpMessageNotReadableException ex) {
		return body(HttpStatus.BAD_REQUEST, "Request body is missing or malformed");
	}

	/** A business rule refuses the operation (wrong status, seller buying his own car...) -> 409. */
	@ExceptionHandler(RegleMetierException.class)
	@ResponseStatus(HttpStatus.CONFLICT)
	public Map<String, Object> handleBusinessRule(RegleMetierException ex) {
		return body(HttpStatus.CONFLICT, ex.getMessage());
	}

	/** MS3 or MS6 did not answer -> 503, with the name of the missing service. */
	@ExceptionHandler(ServiceIndisponibleException.class)
	@ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
	public Map<String, Object> handleServiceUnavailable(ServiceIndisponibleException ex) {
		Map<String, Object> body = body(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
		body.put("service", ex.getService());
		return body;
	}

	private Map<String, Object> body(HttpStatus status, String message) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("status", status.value());
		body.put("error", status.getReasonPhrase());
		body.put("message", message);
		return body;
	}
}
