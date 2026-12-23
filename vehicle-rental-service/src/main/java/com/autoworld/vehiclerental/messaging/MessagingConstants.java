package com.autoworld.vehiclerental.messaging;

public final class MessagingConstants {

	public static final String EXCHANGE_PROPERTY = "autoworld.messaging.exchange";
	public static final String DAMAGE_ROUTING_PROPERTY = "autoworld.messaging.routing.damage-reported";
	public static final String PAYMENT_ROUTING_PROPERTY = "autoworld.messaging.routing.payment-completed";
	public static final String VERIFIED_ROUTING_PROPERTY = "autoworld.messaging.routing.professional-verified";
	public static final String PAYMENT_QUEUE_PROPERTY = "autoworld.messaging.queues.payment-completed";
	public static final String VERIFIED_QUEUE_PROPERTY = "autoworld.messaging.queues.professional-verified";

	private MessagingConstants() {
	}
}
