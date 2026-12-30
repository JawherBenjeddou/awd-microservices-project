package com.autoworld.spareparts.integration;

import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.loadbalancer.core.DelegatingServiceInstanceListSupplier;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.cloud.openfeign.loadbalancer.LoadBalancerFeignRequestTransformer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Flux;

public class SalesLoadBalancerConfiguration {

    @Bean
    ServiceInstanceListSupplier orderedSalesInstances(ConfigurableApplicationContext context) {
        var discovery = ServiceInstanceListSupplier.builder().withBlockingDiscoveryClient().build(context);
        return new DelegatingServiceInstanceListSupplier(discovery) {
            @Override
            public Flux<List<ServiceInstance>> get() {
                return delegate.get().map(instances -> instances.stream()
                        .sorted(Comparator.comparing(ServiceInstance::getHost)
                                .thenComparingInt(ServiceInstance::getPort))
                        .toList());
            }
        };
    }

    @Configuration(proxyBeanMethods = false)
    static class FeignSelectionLogging {

        private static final Logger LOG = LoggerFactory.getLogger(FeignSelectionLogging.class);

        @Bean
        LoadBalancerFeignRequestTransformer logSelectedInstance() {
            return (request, instance) -> {
                LOG.debug("Feign {} -> {}:{}", instance.getServiceId(), instance.getHost(), instance.getPort());
                return request;
            };
        }
    }
}
