package com.autoworld.professional.exception;

import java.time.Instant;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class ApiExceptionHandler {

	private static final Logger LOGGER = LoggerFactory.getLogger(ApiExceptionHandler.class);

	public record ApiError(Instant timestamp, int status, String error, String message, String path) {
	}

	@ExceptionHandler(ResourceNotFoundException.class)
	public ResponseEntity<ApiError> notFound(ResourceNotFoundException exception, WebRequest request) {
		return error(HttpStatus.NOT_FOUND, exception.getMessage(), request);
	}

	@ExceptionHandler(ConflictException.class)
	public ResponseEntity<ApiError> conflict(ConflictException exception, WebRequest request) {
		return error(HttpStatus.CONFLICT, exception.getMessage(), request);
	}

	@ExceptionHandler(ServiceUnavailableException.class)
	public ResponseEntity<ApiError> unavailable(ServiceUnavailableException exception, WebRequest request) {
		LOGGER.warn("Service distant indisponible : {}", exception.getMessage(), exception);
		return error(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage(), request);
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ApiError> invalidBody(MethodArgumentNotValidException exception, WebRequest request) {
		String message = exception.getBindingResult().getFieldErrors().stream()
				.map(e -> e.getField() + ": " + e.getDefaultMessage())
				.collect(Collectors.joining("; "));
		return error(HttpStatus.BAD_REQUEST, message, request);
	}

	@ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
	public ResponseEntity<ApiError> invalidRequest(Exception exception, WebRequest request) {
		return error(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
	}

	private ResponseEntity<ApiError> error(HttpStatus status, String message, WebRequest request) {
		String path = request.getDescription(false).replace("uri=", "");
		return ResponseEntity.status(status).body(new ApiError(Instant.now(), status.value(),
				status.getReasonPhrase(), message, path));
	}
}
