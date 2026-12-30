package com.autoworld.repairmaintenance;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
@SpringBootTest(properties = {"eureka.client.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:repair", "spring.rabbitmq.listener.simple.auto-startup=false",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://localhost/keys"})
class RepairMaintenanceServiceApplicationTests {

	@Test
	void protectsCustomerIdentity(@Autowired MockMvc mvc) throws Exception {
		mvc.perform(get("/api/internal/notification-owner")).andExpect(status().isUnauthorized());
	}

	@Test
	void documentsGatewaySecurity(@Autowired MockMvc mvc) throws Exception {
		mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
			.andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
			.andExpect(jsonPath("$.security[0].bearerAuth").isArray())
			.andExpect(jsonPath("$.paths['/api/service-categories'].post.responses['403']").exists())
			.andExpect(jsonPath("$.paths['/api/internal/notification-owner']").doesNotExist());
	}

}
