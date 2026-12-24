package tn.esprit.autoworld.vehiclesales.messaging.event;

/**
 * An event of the sale workflow. evenementId is unique per event: the consumer uses it to ignore
 * a message RabbitMQ delivers twice.
 */
public interface VenteEvent {

	String evenementId();

	/** Routing key on the "autoworld.vente" exchange. */
	String routingKey();
}
