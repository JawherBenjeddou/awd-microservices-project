package tn.esprit.autoworld.vehiclesales.exception;

/** A business rule refuses the operation in the current state. Mapped to HTTP 409. */
public class RegleMetierException extends RuntimeException {

	public RegleMetierException(String message) {
		super(message);
	}
}
