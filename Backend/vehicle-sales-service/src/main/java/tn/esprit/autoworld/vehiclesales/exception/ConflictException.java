package tn.esprit.autoworld.vehiclesales.exception;

/** A business rule refuses the request in the current state. Mapped to HTTP 409. */
public class ConflictException extends RuntimeException {

	public ConflictException(String message) {
		super(message);
	}
}
