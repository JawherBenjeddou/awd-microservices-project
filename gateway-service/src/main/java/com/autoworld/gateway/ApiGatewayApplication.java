package com.autoworld.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClients;

import com.autoworld.gateway.loadbalancer.RandomLoadBalancerConfiguration;
import com.autoworld.gateway.loadbalancer.RoundRobinLoadBalancerConfiguration;

@SpringBootApplication
@EnableDiscoveryClient
@LoadBalancerClients({
		@LoadBalancerClient(name = "vehicle-rental-service", configuration = RandomLoadBalancerConfiguration.class),
		@LoadBalancerClient(name = "vehicle-sales-service", configuration = RoundRobinLoadBalancerConfiguration.class)
})
public class ApiGatewayApplication {

	public static void main(String[] args) {
		SpringApplication.run(ApiGatewayApplication.class, args);
	}
}
