package com.autoworld.repairmaintenance.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.servers.Server;
import io.swagger.v3.oas.models.responses.ApiResponse;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(
    info = @Info(title = "AutoWorld — Réparation et entretien (MS3)", version = "1.0.0",
        description = "Prestations, demandes, devis et rendez-vous d’entretien. Équipe : AzmiGHABI."),
    servers = @Server(url = "/"),
    security = @SecurityRequirement(name = "bearerAuth"))
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {
    @Bean
    OpenApiCustomizer repairResponses() {
        return api -> {
            api.getPaths().keySet().removeIf(path -> path.startsWith("/api/internal/"));
            api.getPaths().forEach((path, item) -> item.readOperationsMap().forEach((method, operation) -> {
                var responses = operation.getResponses();
                responses.putIfAbsent("401", new ApiResponse().description("Jeton Keycloak absent ou invalide"));
                responses.putIfAbsent("403", new ApiResponse().description("Rôle ou propriétaire non autorisé"));
                if (path.contains("{")) {
                    responses.putIfAbsent("404", new ApiResponse().description("Ressource introuvable"));
                }
                if (path.contains("{") || operation.getRequestBody() != null) {
                    responses.putIfAbsent("400", new ApiResponse().description("Paramètres ou données invalides"));
                }
                if (path.contains("appointments") || path.contains("repair-requests") || path.contains("quotes")) {
                    responses.putIfAbsent("409", new ApiResponse().description("Conflit de réservation ou état incompatible"));
                    responses.putIfAbsent("503", new ApiResponse().description("Service distant indisponible"));
                }
            }));
        };
    }
}
