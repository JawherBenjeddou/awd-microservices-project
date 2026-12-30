package tn.esprit.autoworld.vehiclesales.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * RabbitMQ topology of the sale events.
 *
 * MS1 publishes to the topic exchange "autoworld.vente" with one routing key per event. The
 * Messagerie module of MS6 (Node.js) consumes one queue per event.
 *
 * The queues and bindings are declared here as well as in MS6 (both declarations are identical,
 * so RabbitMQ accepts them twice). This way a message published while MS6 has never been started
 * still waits in its queue instead of being dropped as unroutable.
 */
@Configuration
public class RabbitMQConfig {

	public static final String EXCHANGE_VENTE = "autoworld.vente";

	public static final String RK_OFFRE_CREEE = "vente.offre.creee";

	public static final String RK_OFFRE_ACCEPTEE = "vente.offre.acceptee";

	public static final String RK_ANNONCE_VENDUE = "vente.annonce.vendue";

	public static final String QUEUE_OFFRE_CREEE = "messagerie.offre-creee";

	public static final String QUEUE_OFFRE_ACCEPTEE = "messagerie.offre-acceptee";

	public static final String QUEUE_ANNONCE_VENDUE = "messagerie.annonce-vendue";

	/** Shared exchange of the platform: MS6 publishes its moderation decisions on it. */
	public static final String EXCHANGE_EVENTS = "autoworld.events";

	public static final String RK_ANNONCE_RETIREE = "ListingRemoved";

	/** Consumed by MS1 itself (see ModerationListener). */
	public static final String QUEUE_ANNONCE_RETIREE = "vente.annonce-retiree";

	@Bean
	public TopicExchange venteExchange() {
		return new TopicExchange(EXCHANGE_VENTE, true, false);
	}

	@Bean
	public Queue offreCreeeQueue() {
		return new Queue(QUEUE_OFFRE_CREEE, true);
	}

	@Bean
	public Queue offreAccepteeQueue() {
		return new Queue(QUEUE_OFFRE_ACCEPTEE, true);
	}

	@Bean
	public Queue annonceVendueQueue() {
		return new Queue(QUEUE_ANNONCE_VENDUE, true);
	}

	@Bean
	public Binding offreCreeeBinding() {
		return BindingBuilder.bind(offreCreeeQueue()).to(venteExchange()).with(RK_OFFRE_CREEE);
	}

	@Bean
	public Binding offreAccepteeBinding() {
		return BindingBuilder.bind(offreAccepteeQueue()).to(venteExchange()).with(RK_OFFRE_ACCEPTEE);
	}

	@Bean
	public Binding annonceVendueBinding() {
		return BindingBuilder.bind(annonceVendueQueue()).to(venteExchange()).with(RK_ANNONCE_VENDUE);
	}

	@Bean
	public TopicExchange eventsExchange() {
		return new TopicExchange(EXCHANGE_EVENTS, true, false);
	}

	@Bean
	public Queue annonceRetireeQueue() {
		return new Queue(QUEUE_ANNONCE_RETIREE, true);
	}

	@Bean
	public Binding annonceRetireeBinding() {
		return BindingBuilder.bind(annonceRetireeQueue()).to(eventsExchange()).with(RK_ANNONCE_RETIREE);
	}

	/**
	 * Events travel as JSON so the Node.js consumer can read them. Spring Boot's ObjectMapper
	 * writes dates as ISO-8601 strings.
	 */
	@Bean
	public MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
		return new Jackson2JsonMessageConverter(objectMapper);
	}
}
