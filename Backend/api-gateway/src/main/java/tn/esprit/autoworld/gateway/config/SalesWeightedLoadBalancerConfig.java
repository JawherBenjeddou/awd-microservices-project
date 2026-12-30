package tn.esprit.autoworld.gateway.config;

import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;

/**
 * Weighted, pour MS1 seulement : chaque instance recoit un nombre de requetes proportionnel a son
 * poids, lu dans Eureka (eureka.instance.metadata-map.weight, 1 par defaut).
 */
public class SalesWeightedLoadBalancerConfig {

	@Bean
	ServiceInstanceListSupplier weightedInstances(ConfigurableApplicationContext context) {
		return ServiceInstanceListSupplier.builder().withDiscoveryClient().withWeighted().build(context);
	}
}
