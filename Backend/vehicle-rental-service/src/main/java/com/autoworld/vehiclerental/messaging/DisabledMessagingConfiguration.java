package com.autoworld.vehiclerental.messaging;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import com.autoworld.vehiclerental.exception.ServiceUnavailableException;

@Configuration
@Profile("!solo-test")
@ConditionalOnProperty(name = "autoworld.messaging.enabled", havingValue = "false")
public class DisabledMessagingConfiguration {

	@Bean
	DamageReportedPublisher unavailableDamageReportedPublisher() {
		return event -> {
			throw new ServiceUnavailableException("La publication RabbitMQ est désactivée");
		};
	}
}
