package com.autoworld.vehiclerental.messaging;

public interface DamageReportedPublisher {
	void publier(DamageReportedEvent event);
}
