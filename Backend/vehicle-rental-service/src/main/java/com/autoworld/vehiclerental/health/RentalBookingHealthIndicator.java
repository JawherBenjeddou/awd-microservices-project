package com.autoworld.vehiclerental.health;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.AbstractHealthIndicator;
import org.springframework.boot.health.contributor.Health;
import org.springframework.stereotype.Component;

/**
 * HealthIndicator personnalise de MS2 (atelier Observabilite).
 *
 * Apparait dans /actuator/health sous le nom "rentalBooking".
 * - rental.booking.enabled=true  -> UP
 * - rental.booking.enabled=false -> OUT_OF_SERVICE (service retire volontairement :
 *   HTTP 503 sur /actuator/health, et statut OUT_OF_SERVICE dans le dashboard Eureka)
 */
@Component("rentalBooking")
public class RentalBookingHealthIndicator extends AbstractHealthIndicator {

	private final boolean bookingEnabled;

	public RentalBookingHealthIndicator(@Value("${rental.booking.enabled:true}") boolean bookingEnabled) {
		this.bookingEnabled = bookingEnabled;
	}

	@Override
	protected void doHealthCheck(Health.Builder builder) {
		if (bookingEnabled) {
			builder.up().withDetail("bookings", "ENABLED");
		}
		else {
			builder.outOfService()
					.withDetail("bookings", "DISABLED")
					.withDetail("reason", "rental.booking.enabled=false");
		}
	}

}
