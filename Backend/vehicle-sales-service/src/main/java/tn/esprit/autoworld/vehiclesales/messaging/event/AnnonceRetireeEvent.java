package tn.esprit.autoworld.vehiclesales.messaging.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * "ListingRemoved", published by the Modération module of MS6 when an administrator accepts a
 * report. MS1 reads the listing and the reason; MS4 reads the same event for its part offers.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AnnonceRetireeEvent(String eventId, Long listingId, String motif) {
}
