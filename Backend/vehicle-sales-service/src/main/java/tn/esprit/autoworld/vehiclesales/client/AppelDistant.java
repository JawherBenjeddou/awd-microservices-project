package tn.esprit.autoworld.vehiclesales.client;

import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import feign.FeignException;
import tn.esprit.autoworld.vehiclesales.exception.RegleMetierException;
import tn.esprit.autoworld.vehiclesales.exception.ServiceIndisponibleException;

/**
 * Runs a Feign call and turns its failures into errors this service understands:
 * <ul>
 * <li>404 from the other service: rethrown as is, the caller decides what it means;</li>
 * <li>other 4xx: the other service refused the request, so a {@link RegleMetierException} (409)
 * carrying its message;</li>
 * <li>5xx, timeout, connection refused, no instance in Eureka: {@link ServiceIndisponibleException}
 * (503).</li>
 * </ul>
 */
public final class AppelDistant {

	public static final String MS3 = "MS3 Reparation";

	public static final String MS6 = "MS6 Messagerie";

	private static final Pattern MESSAGE = Pattern.compile("\"message\"\\s*:\\s*\"([^\"]*)\"");

	private AppelDistant() {
	}

	public static <T> T executer(String service, Supplier<T> appel) {
		try {
			return appel.get();
		}
		catch (FeignException.NotFound ex) {
			throw ex;
		}
		catch (FeignException ex) {
			if (ex.status() >= 400 && ex.status() < 500) {
				throw new RegleMetierException(service + " a refuse la demande : " + messageDistant(ex));
			}
			throw new ServiceIndisponibleException(service, ex);
		}
	}

	public static void executer(String service, Runnable appel) {
		executer(service, () -> {
			appel.run();
			return null;
		});
	}

	/** The "message" field of the other service's JSON error, or its raw body. */
	private static String messageDistant(FeignException ex) {
		String corps = ex.contentUTF8();
		if (corps == null || corps.isBlank()) {
			return "HTTP " + ex.status();
		}
		Matcher matcher = MESSAGE.matcher(corps);
		return matcher.find() ? matcher.group(1) : corps;
	}
}
