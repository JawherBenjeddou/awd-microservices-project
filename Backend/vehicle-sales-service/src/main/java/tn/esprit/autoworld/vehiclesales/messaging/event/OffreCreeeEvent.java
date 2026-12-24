package tn.esprit.autoworld.vehiclesales.messaging.event;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonIgnore;

import tn.esprit.autoworld.vehiclesales.messaging.RabbitMQConfig;

/**
 * A buyer made an offer on a listing. MS6 posts it in the buyer/seller conversation so the seller
 * sees it. ecartPourcentage is the gap to the asking price (-7.2 means 7.2 % below).
 */
public record OffreCreeeEvent(String evenementId, Long offreId, Long annonceId, String annonceTitre,
		BigDecimal prixAffiche, Long vendeurId, Long acheteurId, BigDecimal montant, BigDecimal ecartPourcentage,
		String message, LocalDateTime dateOffre) implements VenteEvent {

	@Override
	@JsonIgnore
	public String routingKey() {
		return RabbitMQConfig.RK_OFFRE_CREEE;
	}
}
