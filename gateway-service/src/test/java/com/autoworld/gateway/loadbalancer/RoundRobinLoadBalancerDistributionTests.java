package com.autoworld.gateway.loadbalancer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.DefaultRequest;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClients;
import org.springframework.cloud.loadbalancer.core.RoundRobinLoadBalancer;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;

import com.autoworld.gateway.ApiGatewayApplication;

class RoundRobinLoadBalancerDistributionTests {

	@Test
	void vehicleSalesUsesRoundRobinAcrossTwoInstances() {
		LoadBalancerClients clients = ApiGatewayApplication.class.getAnnotation(LoadBalancerClients.class);
		assertNotNull(clients);
		LoadBalancerClient salesClient = List.of(clients.value()).stream()
				.filter(client -> client.name().equals("vehicle-sales-service"))
				.findFirst()
				.orElseThrow();
		assertEquals(RoundRobinLoadBalancerConfiguration.class, salesClient.configuration()[0]);

		List<ServiceInstance> instances = List.of(
				new DefaultServiceInstance("sales-8081", "vehicle-sales-service", "localhost", 8081, false),
				new DefaultServiceInstance("sales-8086", "vehicle-sales-service", "localhost", 8086, false));
		StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
		beanFactory.addBean("serviceInstanceListSupplier",
				new FixedServiceInstanceListSupplier("vehicle-sales-service", instances));
		RoundRobinLoadBalancer loadBalancer = new RoundRobinLoadBalancer(
				beanFactory.getBeanProvider(ServiceInstanceListSupplier.class), "vehicle-sales-service");

		Map<Integer, Long> selections = IntStream.range(0, 100)
				.mapToObj(index -> loadBalancer.choose(new DefaultRequest<>()).block().getServer().getPort())
				.collect(Collectors.groupingBy(port -> port, Collectors.counting()));

		assertEquals(Map.of(8081, 50L, 8086, 50L), selections);
	}
}
