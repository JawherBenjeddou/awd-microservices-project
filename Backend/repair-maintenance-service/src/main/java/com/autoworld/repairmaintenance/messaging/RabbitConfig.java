package com.autoworld.repairmaintenance.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Atelier 4 - topologie RabbitMQ alignee sur le diagramme d'equipe :
 * MS5 publie BusinessStatusChanged sur autoworld.profiles ; MS3 publie ses evenements
 * metier sur autoworld.repair ; un couple TTL + DLX porte les rappels differes.
 */
@Configuration
public class RabbitConfig {

	public static final String PROFILES_EXCHANGE = "autoworld.profiles";
	public static final String REPAIR_EXCHANGE = "autoworld.repair";
	public static final String DELAY_EXCHANGE = "autoworld.repair.delay";
	public static final String DLX_EXCHANGE = "autoworld.repair.dlx";

	public static final String GARAGE_STATUS_QUEUE = "ms3.garage-status";
	public static final String NOTIFICATIONS_REPAIR_QUEUE = "ms6.notifications.repair";
	public static final String NOTIFICATIONS_APPOINTMENT_QUEUE = "ms6.notifications.appointment";
	public static final String REMINDER_DELAY_QUEUE = "ms3.appointment.reminder.delay";
	public static final String REMINDER_QUEUE = "ms3.appointment.reminder";

	public static final String GARAGE_STATUS_KEY = "business.status.changed";
	public static final String STATUS_CHANGED_KEY = "repair.request.status-changed";
	public static final String APPOINTMENT_CANCELLED_KEY = "repair.appointment.cancelled";
	public static final String APPOINTMENT_REMINDER_KEY = "repair.appointment.reminder";
	public static final String REMINDER_ROUTING_KEY = "appointment.reminder";

	@Bean
	public TopicExchange profilesExchange() {
		return new TopicExchange(PROFILES_EXCHANGE, true, false);
	}

	@Bean
	public TopicExchange repairExchange() {
		return new TopicExchange(REPAIR_EXCHANGE, true, false);
	}

	@Bean
	public DirectExchange delayExchange() {
		return new DirectExchange(DELAY_EXCHANGE, true, false);
	}

	@Bean
	public DirectExchange dlxExchange() {
		return new DirectExchange(DLX_EXCHANGE, true, false);
	}

	@Bean
	public Queue garageStatusQueue() {
		return QueueBuilder.durable(GARAGE_STATUS_QUEUE).build();
	}

	@Bean
	public Binding garageStatusBinding(Queue garageStatusQueue, TopicExchange profilesExchange) {
		return BindingBuilder.bind(garageStatusQueue).to(profilesExchange).with(GARAGE_STATUS_KEY);
	}

	@Bean
	public Queue notificationsRepairQueue() {
		return QueueBuilder.durable(NOTIFICATIONS_REPAIR_QUEUE).build();
	}

	@Bean
	public Binding notificationsRepairBinding(Queue notificationsRepairQueue, TopicExchange repairExchange) {
		return BindingBuilder.bind(notificationsRepairQueue).to(repairExchange).with(STATUS_CHANGED_KEY);
	}

	@Bean
	public Queue notificationsAppointmentQueue() {
		return QueueBuilder.durable(NOTIFICATIONS_APPOINTMENT_QUEUE).build();
	}

	@Bean
	public Binding notificationsAppointmentCancelledBinding(Queue notificationsAppointmentQueue,
			TopicExchange repairExchange) {
		return BindingBuilder.bind(notificationsAppointmentQueue).to(repairExchange).with(APPOINTMENT_CANCELLED_KEY);
	}

	@Bean
	public Binding notificationsAppointmentReminderBinding(Queue notificationsAppointmentQueue,
			TopicExchange repairExchange) {
		return BindingBuilder.bind(notificationsAppointmentQueue).to(repairExchange).with(APPOINTMENT_REMINDER_KEY);
	}

	@Bean
	public Queue reminderDelayQueue() {
		return QueueBuilder.durable(REMINDER_DELAY_QUEUE)
				.deadLetterExchange(DLX_EXCHANGE)
				.deadLetterRoutingKey(REMINDER_ROUTING_KEY)
				.build();
	}

	@Bean
	public Binding reminderDelayBinding(Queue reminderDelayQueue, DirectExchange delayExchange) {
		return BindingBuilder.bind(reminderDelayQueue).to(delayExchange).with(REMINDER_ROUTING_KEY);
	}

	@Bean
	public Queue reminderQueue() {
		return QueueBuilder.durable(REMINDER_QUEUE).build();
	}

	@Bean
	public Binding reminderBinding(Queue reminderQueue, DirectExchange dlxExchange) {
		return BindingBuilder.bind(reminderQueue).to(dlxExchange).with(REMINDER_ROUTING_KEY);
	}

	@Bean
	public Jackson2JsonMessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
		return new Jackson2JsonMessageConverter(objectMapper);
	}

}
