package com.autoworld.vehiclerental.devsupport;

import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.autoworld.vehiclerental.messaging.DamageReportedEvent;
import com.autoworld.vehiclerental.messaging.DamageReportedPublisher;

@Component
@Profile("solo-test")
public class SoloTestDamageReportedPublisher implements DamageReportedPublisher {

	private final ConcurrentLinkedQueue<DamageReportedEvent> events = new ConcurrentLinkedQueue<>();

	@Override
	public void publier(DamageReportedEvent event) {
		events.add(event);
	}

	public List<DamageReportedEvent> evenements() {
		return List.copyOf(events);
	}
}
