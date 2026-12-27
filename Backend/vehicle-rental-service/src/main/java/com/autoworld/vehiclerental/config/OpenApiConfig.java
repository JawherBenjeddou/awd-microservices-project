package com.autoworld.vehiclerental.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

/** Document OpenAPI de MS2, agrege dans le portail Swagger de la Gateway (bouton Authorize : jeton Keycloak). */
@Configuration
public class OpenApiConfig {

	@Bean
	OpenAPI vehicleRentalOpenApi() {
		return new OpenAPI()
				.info(new Info()
						.title("AutoWorld - Location de véhicules (MS2)")
						.version("1.0.0")
						.description("""
								API REST du microservice MS2 : parc des agences, tarifs, indisponibilités,
								réservations, contrats et états des lieux.
								Equipe : Jihen BJAOUI."""))
				.components(new Components().addSecuritySchemes("keycloak", new SecurityScheme()
						.type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
				.addSecurityItem(new SecurityRequirement().addList("keycloak"));
	}
}
