package tn.esprit.autoworld.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

/**
 * Atelier 5 - gateway reactive : valide le jeton Keycloak sur /api/** et le relaie aux
 * microservices ; acteur, Swagger et les documents OpenAPI agreges restent publics.
 */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

	@Bean
	SecurityWebFilterChain springSecurityFilterChain(ServerHttpSecurity http) {
		http
				.csrf(ServerHttpSecurity.CsrfSpec::disable)
				.authorizeExchange(ex -> ex
						.pathMatchers("/actuator/health", "/realms/autoworld/**", "/resources/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
								"/webjars/**", "/favicon.ico",
								"/repair-maintenance/v3/api-docs/**", "/vehicle-sales/v3/api-docs/**",
								"/profiles-professionals/v3/api-docs/**", "/vehicle-rental/v3/api-docs/**",
								"/spare-parts/v3/api-docs/**", "/interactions/v3/api-docs")
						.permitAll()
						.anyExchange().authenticated())
				.oauth2ResourceServer(oauth -> oauth.jwt(Customizer.withDefaults()));
		return http.build();
	}

}
