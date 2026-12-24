package tn.esprit.autoworld.vehiclesales.exception;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import feign.FeignException;

@RestControllerAdvice
public class GlobalExceptionHandler {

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

	/** A Feign error no service method translated (should not happen) -> 503. */
	@ExceptionHandler(FeignException.class)
	@ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
	public Map<String, Object> handleFeign(FeignException ex) {
		return body(HttpStatus.SERVICE_UNAVAILABLE, "Appel a un autre microservice en echec (HTTP " + ex.status() + ")");
	}

	private Map<String, Object> body(HttpStatus status, String message) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("status", status.value());
		body.put("error", status.getReasonPhrase());
		body.put("message", message);
		return body;
	}
}
