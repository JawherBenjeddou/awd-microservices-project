package tn.esprit.autoworld.vehiclesales.messaging;

import java.io.IOException;
import java.util.List;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tn.esprit.autoworld.vehiclesales.entity.AnnonceVente;
import tn.esprit.autoworld.vehiclesales.entity.StatutAnnonce;
import tn.esprit.autoworld.vehiclesales.entity.StatutOffre;
import tn.esprit.autoworld.vehiclesales.messaging.event.AnnonceRetireeEvent;
import tn.esprit.autoworld.vehiclesales.repository.AnnonceVenteRepository;
import tn.esprit.autoworld.vehiclesales.repository.OffreAchatRepository;

/**
 * Asynchronous entry of MS1. When an administrator accepts a report, MS6 does not call MS1: it
 * publishes "ListingRemoved". The listing leaves the market (RETIREE) and the offers still open on
 * it are refused. The queue is durable, so a decision taken while MS1 is stopped is applied when
 * it starts again. A sold listing is left as it is: the sale is already concluded.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ModerationListener {

	private final ObjectMapper objectMapper;

	private final AnnonceVenteRepository annonceRepository;

	private final OffreAchatRepository offreRepository;

	@RabbitListener(queues = RabbitMQConfig.QUEUE_ANNONCE_RETIREE)
	@Transactional
	public void annonceRetiree(Message message) {
		AnnonceRetireeEvent evenement;
		try {
			evenement = objectMapper.readValue(message.getBody(), AnnonceRetireeEvent.class);
		}
		catch (IOException ex) {
			// Never redelivered: a message that cannot be read will not become readable.
			throw new AmqpRejectAndDontRequeueException("ListingRemoved illisible", ex);
		}
		if (evenement.listingId() == null) {
			throw new AmqpRejectAndDontRequeueException("ListingRemoved sans listingId");
		}
		AnnonceVente annonce = annonceRepository.lockById(evenement.listingId()).orElse(null);
		if (annonce == null || annonce.getStatut() == StatutAnnonce.VENDUE
				|| Boolean.TRUE.equals(annonce.getRetireeParModeration())) {
			log.info("[RabbitMQ] ListingRemoved {} ignore : annonce {} absente, vendue ou deja retiree par la moderation",
					evenement.eventId(), evenement.listingId());
			return;
		}
		// Also marked when its seller had already paused it: only this mark keeps it off the market.
		annonce.setStatut(StatutAnnonce.RETIREE);
		annonce.setRetireeParModeration(true);
		int refusees = 0;
		for (StatutOffre ouvert : List.of(StatutOffre.EN_ATTENTE, StatutOffre.ACCEPTEE)) {
			for (var offre : offreRepository.findByAnnonce_IdAndStatut(annonce.getId(), ouvert)) {
				offre.setStatut(StatutOffre.REFUSEE);
				refusees++;
			}
		}
		log.info("[RabbitMQ] ListingRemoved {} : annonce {} retiree par la moderation ({}), {} offre(s) refusee(s)",
				evenement.eventId(), annonce.getId(), evenement.motif(), refusees);
	}

}
