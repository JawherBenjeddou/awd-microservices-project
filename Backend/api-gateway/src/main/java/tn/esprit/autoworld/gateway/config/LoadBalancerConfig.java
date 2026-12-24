package tn.esprit.autoworld.gateway.config;

import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.context.annotation.Configuration;

/**
 * Atelier 6 - Partie 3, question 3 : strategie de load balancing specifique
 * au service repair-maintenance-service (Random), sans impact sur les autres routes.
 */
@Configuration
@LoadBalancerClient(name = "repair-maintenance-service",
		configuration = RepairRandomLoadBalancerConfiguration.class)
public class LoadBalancerConfig {

}