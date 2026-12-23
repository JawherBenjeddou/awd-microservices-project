package com.autoworld.gateway.loadbalancer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.DefaultRequest;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClients;
import org.springframework.cloud.loadbalancer.core.RandomLoadBalancer;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;

import com.autoworld.gateway.ApiGatewayApplication;

class RandomLoadBalancerDistributionTests {

	@Test
	void configuredRandomBalancerSelectsBothAvailableInstances() {
		LoadBalancerClients clients = ApiGatewayApplication.class.getAnnotation(LoadBalancerClients.class);
		assertNotNull(clients);
		LoadBalancerClient rentalClient = List.of(clients.value()).stream()
				.filter(client -> client.name().equals("vehicle-rental-service"))
				.findFirst()
				.orElseThrow();
		assertEquals(RandomLoadBalancerConfiguration.class, rentalClient.configuration()[0]);

		List<ServiceInstance> instances = List.of(
				new DefaultServiceInstance("ms2-8083", "vehicle-rental-service", "localhost", 8083, false),
				new DefaultServiceInstance("ms2-8084", "vehicle-rental-service", "localhost", 8084, false));
		StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
		beanFactory.addBean("serviceInstanceListSupplier",
				new FixedServiceInstanceListSupplier("vehicle-rental-service", instances));
		RandomLoadBalancer loadBalancer = new RandomLoadBalancer(
				beanFactory.getBeanProvider(ServiceInstanceListSupplier.class), "vehicle-rental-service");

		Set<Integer> selectedPorts = IntStream.range(0, 256)
				.mapToObj(index -> loadBalancer.choose(new DefaultRequest<>()).block().getServer().getPort())
				.collect(java.util.stream.Collectors.toSet());

		assertEquals(Set.of(8083, 8084), selectedPorts);
	}
}
