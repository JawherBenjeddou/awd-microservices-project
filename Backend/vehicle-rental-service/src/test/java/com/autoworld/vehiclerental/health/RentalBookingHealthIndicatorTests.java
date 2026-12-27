package com.autoworld.vehiclerental.health;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

class RentalBookingHealthIndicatorTests {

	@Test
	void isUpWhenBookingIsEnabled() {
		Health health = new RentalBookingHealthIndicator(true).health();

		assertEquals(Status.UP, health.getStatus());
		assertEquals("ENABLED", health.getDetails().get("bookings"));
	}

	@Test
	void isOutOfServiceWhenBookingIsDisabled() {
		Health health = new RentalBookingHealthIndicator(false).health();

		assertEquals(Status.OUT_OF_SERVICE, health.getStatus());
		assertEquals("DISABLED", health.getDetails().get("bookings"));
	}

}
