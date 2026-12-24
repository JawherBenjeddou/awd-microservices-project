package tn.esprit.autoworld.vehiclesales.exception;

/** Another microservice did not answer (down, not in Eureka, timeout). Mapped to HTTP 503. */
public class ServiceIndisponibleException extends RuntimeException {

	private final String service;

	public ServiceIndisponibleException(String service, Throwable cause) {
		super("Le service " + service + " est indisponible, reessayez plus tard", cause);
		this.service = service;
	}

	public String getService() {
		return service;
	}
}
