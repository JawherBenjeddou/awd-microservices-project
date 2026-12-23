package com.autoworld.gateway.loadbalancer;

import java.util.List;

import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;

import reactor.core.publisher.Flux;

final class FixedServiceInstanceListSupplier implements ServiceInstanceListSupplier {

	private final String serviceId;
	private final List<ServiceInstance> instances;

	FixedServiceInstanceListSupplier(String serviceId, List<ServiceInstance> instances) {
		this.serviceId = serviceId;
		this.instances = List.copyOf(instances);
	}

	@Override
	public String getServiceId() {
		return serviceId;
	}

	@Override
	public Flux<List<ServiceInstance>> get() {
		return Flux.just(instances);
	}
}
