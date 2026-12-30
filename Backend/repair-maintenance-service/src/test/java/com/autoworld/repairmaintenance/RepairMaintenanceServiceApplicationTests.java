package com.autoworld.repairmaintenance;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {"eureka.client.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:repair", "spring.rabbitmq.listener.simple.auto-startup=false",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://localhost/keys"})
class RepairMaintenanceServiceApplicationTests {

	@Test
	void contextLoads() {
	}

}
