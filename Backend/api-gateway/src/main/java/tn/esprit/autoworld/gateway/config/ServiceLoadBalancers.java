package tn.esprit.autoworld.gateway.config;

import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Un algorithme par microservice : Random pour MS2, Weighted pour MS1. Les autres services gardent
 * Round Robin, la strategie par defaut de Spring Cloud LoadBalancer.
 */
@Configuration
@LoadBalancerClient(name = "vehicle-rental-service", configuration = RentalRandomLoadBalancerConfig.class)
public class ServiceLoadBalancers {

	/** Le profil "random" applique deja Random a MS1 (RandomLoadBalancingConfig). */
	@Configuration
	@Profile("!random")
	@LoadBalancerClient(name = "vehicle-sales-service", configuration = SalesWeightedLoadBalancerConfig.class)
	static class Sales {
	}
}
