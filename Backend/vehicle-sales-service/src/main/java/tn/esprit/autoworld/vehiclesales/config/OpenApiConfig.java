package tn.esprit.autoworld.vehiclesales.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

/**
 * OpenAPI document of MS1, shown in the Swagger portal of the Gateway.
 * The bearer scheme gives the portal its Authorize button: every route of MS1 needs a Keycloak token.
 */
@Configuration
public class OpenApiConfig {

	@Bean
	OpenAPI vehicleSalesOpenApi() {
		return new OpenAPI()
				.info(new Info()
						.title("AutoWorld - Vente de véhicules (MS1)")
						.version("1.0.0")
						.description("""
								API REST du microservice MS1 : annonces de vente, photos, favoris, comparaison,
								offres d'achat, contact du vendeur (MS6), carnet d'entretien et inspection (MS3).
								Authorize : coller un jeton d'accès Keycloak du realm autoworld.
								Equipe : Jawher BENJEDDOU."""))
				.components(new Components().addSecuritySchemes("keycloak", new SecurityScheme()
						.type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
				.addSecurityItem(new SecurityRequirement().addList("keycloak"));
	}
}
