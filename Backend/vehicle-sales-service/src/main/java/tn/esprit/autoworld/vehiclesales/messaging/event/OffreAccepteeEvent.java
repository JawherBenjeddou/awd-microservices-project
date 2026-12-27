package tn.esprit.autoworld.vehiclesales.messaging.event;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;

import tn.esprit.autoworld.vehiclesales.messaging.RabbitMQConfig;

/**
 * The seller accepted one offer; every other pending offer on the listing was refused. MS6 tells
 * each refused buyer, in their own conversation, that their offer was not kept.
 */
public record OffreAccepteeEvent(String evenementId, Long annonceId, String annonceTitre, Long vendeurId,
		Long offreAccepteeId, Long acheteurRetenuId, BigDecimal montantAccepte, List<OffreRefusee> offresRefusees,
		LocalDateTime dateAcceptation) implements VenteEvent {

	public record OffreRefusee(Long offreId, Long acheteurId, BigDecimal montant) {
	}

	@Override
	@JsonIgnore
	public String routingKey() {
		return RabbitMQConfig.RK_OFFRE_ACCEPTEE;
	}
}
