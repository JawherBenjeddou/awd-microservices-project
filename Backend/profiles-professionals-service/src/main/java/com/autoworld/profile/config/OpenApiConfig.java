package com.autoworld.profile.config;

import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.autoworld.profile.security.CurrentUser;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.OAuthFlow;
import io.swagger.v3.oas.models.security.OAuthFlows;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

/** Swagger UI: http://localhost:8085/swagger-ui.html  (Authorize → Keycloak login, or paste a token). */
@Configuration
public class OpenApiConfig {

    static {
        // CurrentUser is resolved from the JWT, not a request parameter
        SpringDocUtils.getConfig().addRequestWrapperToIgnore(CurrentUser.class);
    }

    @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri:http://localhost:8180/realms/autoworld}")
    private String issuer;

    @Bean
    public OpenAPI profileServiceOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("AutoWorld · MS5 Profils & professionnels")
                        .version("1.0.0")
                        .description("Profils, véhicules personnels, professionnels vérifiés (PostgreSQL + PostGIS). "
                                + "Identité dans Keycloak, profil métier ici."))
                .components(new Components()
                        .addSecuritySchemes("bearer", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT"))
                        .addSecuritySchemes("keycloak", new SecurityScheme()
                                .type(SecurityScheme.Type.OAUTH2)
                                .flows(new OAuthFlows().authorizationCode(new OAuthFlow()
                                        .authorizationUrl(issuer + "/protocol/openid-connect/auth")
                                        .tokenUrl(issuer + "/protocol/openid-connect/token")))))
                .addSecurityItem(new SecurityRequirement().addList("bearer"))
                .addSecurityItem(new SecurityRequirement().addList("keycloak"));
    }
}
