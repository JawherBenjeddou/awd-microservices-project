package tn.esprit.autoworld.vehiclesales.messaging.event;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonIgnore;

import tn.esprit.autoworld.vehiclesales.messaging.RabbitMQConfig;

/**
 * The seller confirmed the sale to the buyer whose offer was accepted. MS6 closes every
 * conversation about the listing, with a last message to the buyer and to the other contacts.
 */
public record AnnonceVendueEvent(String evenementId, Long annonceId, String annonceTitre, Long vendeurId,
		Long acheteurId, BigDecimal prixVente, LocalDateTime dateVente) implements VenteEvent {

	@Override
	@JsonIgnore
	public String routingKey() {
		return RabbitMQConfig.RK_ANNONCE_VENDUE;
	}
}
