package tn.esprit.autoworld.vehiclesales.exception;

/** Input that passes @Valid but breaks a business rule. Mapped to HTTP 400. */
public class BadRequestException extends RuntimeException {

	public BadRequestException(String message) {
		super(message);
	}
}
