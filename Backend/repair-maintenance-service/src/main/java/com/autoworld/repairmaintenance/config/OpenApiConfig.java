package com.autoworld.repairmaintenance.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;

@Configuration
public class OpenApiConfig {

	@Bean
	OpenAPI repairMaintenanceOpenApi() {
		return new OpenAPI().info(new Info()
				.title("AutoWorld - Reparation et entretien (MS3)")
				.version("1.0.0")
				.description("""
						API REST du microservice MS3 : categories de service, prestations garage,
						demandes de reparation et rendez-vous d'entretien.
						Equipe : AzmiGHABI."""));
	}

}
