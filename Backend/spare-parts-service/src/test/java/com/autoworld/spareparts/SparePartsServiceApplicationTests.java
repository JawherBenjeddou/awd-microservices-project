package com.autoworld.spareparts;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// Sans Eureka : le test ne s'inscrit pas dans le registre d'une plateforme lancée sur le poste.
@SpringBootTest(properties = "eureka.client.enabled=false")
class SparePartsServiceApplicationTests {

	@Test
	void contextLoads() {
	}

}
