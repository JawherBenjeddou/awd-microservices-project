package com.autoworld.vehiclerental.security;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Atelier 5 - MS2 est un serveur de ressources OAuth2 : chaque requete porte le jeton Keycloak
 * relaye par la Gateway. Les roles du realm (realm_access.roles) deviennent ROLE_USER, ROLE_PRO,
 * ROLE_ADMIN.
 * <ul>
 *   <li>Consulter le catalogue et reserver : tout utilisateur connecte.</li>
 *   <li>Gerer le parc, decider d'une reservation, etats des lieux : PRO ou ADMIN.</li>
 * </ul>
 * autoworld.security.enabled=false (profils test et solo-test) ouvre l'API sans jeton.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

	private static final String[] GESTIONNAIRE = {"PRO", "ADMIN"};

	@Bean
	@ConditionalOnProperty(name = "autoworld.security.enabled", havingValue = "true", matchIfMissing = true)
	SecurityFilterChain securedApi(HttpSecurity http) throws Exception {
		http
				.csrf(AbstractHttpConfigurer::disable)
				.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(auth -> auth
						.requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info",
								"/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
						// Parc de l'agence
						.requestMatchers(HttpMethod.POST, "/api/rentals/vehicles/**").hasAnyRole(GESTIONNAIRE)
						.requestMatchers(HttpMethod.PUT, "/api/rentals/vehicles/**").hasAnyRole(GESTIONNAIRE)
						.requestMatchers(HttpMethod.DELETE, "/api/rentals/vehicles/**").hasAnyRole(GESTIONNAIRE)
						// Traitement d'une reservation par l'agence
						.requestMatchers(HttpMethod.PUT, "/api/bookings/*/decision").hasAnyRole(GESTIONNAIRE)
						.requestMatchers(HttpMethod.POST, "/api/bookings/*/checkin", "/api/bookings/*/checkout")
						.hasAnyRole(GESTIONNAIRE)
						.anyRequest().authenticated())
				.oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(realmRoles())));
		return http.build();
	}

	@Bean
	@ConditionalOnProperty(name = "autoworld.security.enabled", havingValue = "false")
	SecurityFilterChain openApi(HttpSecurity http) throws Exception {
		http.csrf(AbstractHttpConfigurer::disable)
				.authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
		return http.build();
	}

	/** Roles du realm Keycloak : {"realm_access": {"roles": ["USER", "PRO"]}}. */
	private static JwtAuthenticationConverter realmRoles() {
		JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
		converter.setJwtGrantedAuthoritiesConverter(jwt -> {
			Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
			Object roles = realmAccess == null ? null : realmAccess.get("roles");
			Collection<GrantedAuthority> authorities = new java.util.ArrayList<>();
			if (roles instanceof List<?> list) {
				for (Object role : list) {
					authorities.add(new SimpleGrantedAuthority("ROLE_" + role.toString().toUpperCase()));
				}
			}
			return authorities;
		});
		return converter;
	}
}
