package com.autoworld.spareparts;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import com.autoworld.spareparts.integration.SalesLoadBalancerConfiguration;
import com.autoworld.spareparts.integration.SalesVehicleClient;

@io.swagger.v3.oas.annotations.security.SecurityScheme(name = "BearerJWT", type = io.swagger.v3.oas.annotations.enums.SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
@OpenAPIDefinition(
        security = @io.swagger.v3.oas.annotations.security.SecurityRequirement(name = "BearerJWT"),
        info = @Info(title = "AutoWorld MS4 - Pièces détachées", version = "1.0.0"),
        servers = @Server(url = "/", description = "Origine de la documentation"))
@EnableDiscoveryClient
@EnableFeignClients
@LoadBalancerClient(name = SalesVehicleClient.SERVICE, configuration = SalesLoadBalancerConfiguration.class)
@SpringBootApplication
public class SparePartsServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(SparePartsServiceApplication.class, args);
    }
}
