package com.autoworld.repairmaintenance.config;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Atelier 5 - resource server OAuth2 (Keycloak) : tout /api/** exige un jeton valide,
 * les DELETE sont reserves au role ADMIN, acteur/Swagger restent publics.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

	@Bean
	SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
		http
				.csrf(csrf -> csrf.disable())
				.authorizeHttpRequests(auth -> auth
						.requestMatchers("/actuator/health", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
						.permitAll()
						.requestMatchers(HttpMethod.DELETE, "/api/**").hasRole("ADMIN")
						.requestMatchers(HttpMethod.POST, "/api/garage-services/**", "/api/workshop/services/**", "/api/service-categories",
                                "/api/appointments/*/quote", "/api/appointments/*/intervention",
                                "/api/repair-requests/*/quote", "/api/repair-requests/*/estimate").hasAnyRole("PRO", "ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/garage-services/**", "/api/workshop/services/**", "/api/service-categories/**",
                                "/api/appointments/*/status", "/api/repair-requests/*").hasAnyRole("PRO", "ADMIN")
                        .anyRequest().authenticated())
				.oauth2ResourceServer(oauth -> oauth
						.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthConverter())));
		return http.build();
	}

	/** Convertit les roles Keycloak (realm_access.roles) en autorites Spring ROLE_*. */
	private JwtAuthenticationConverter jwtAuthConverter() {
		JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
		converter.setJwtGrantedAuthoritiesConverter(this::realmRoles);
		return converter;
	}

	@SuppressWarnings("unchecked")
	private Collection<GrantedAuthority> realmRoles(Jwt jwt) {
		Map<String, Object> realmAccess = jwt.getClaim("realm_access");
		if (realmAccess == null || !(realmAccess.get("roles") instanceof Collection<?> roles)) {
			return List.of();
		}
		return ((Collection<String>) roles).stream()
				.map(role -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + role))
				.collect(Collectors.toList());
	}

}
