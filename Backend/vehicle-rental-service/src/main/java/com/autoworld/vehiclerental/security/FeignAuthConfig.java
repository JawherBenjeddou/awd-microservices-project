package com.autoworld.vehiclerental.security;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.cloud.client.circuitbreaker.Customizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import feign.RequestInterceptor;

/**
 * Atelier 5 - propagation du jeton : chaque appel OpenFeign (MS5, MS6) repart avec le jeton
 * Keycloak de la requete en cours. Sans requete (relance planifiee des paiements), aucun en-tete.
 */
@Configuration
public class FeignAuthConfig {

	@Bean
	RequestInterceptor bearerTokenRelay() {
		return template -> {
			Authentication auth = SecurityContextHolder.getContext().getAuthentication();
			if (auth instanceof JwtAuthenticationToken jwt) {
				template.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt.getToken().getTokenValue());
			}
		};
	}

	/**
	 * Le disjoncteur Resilience4j execute l'appel Feign dans un autre thread (TimeLimiter).
	 * Ce pool recopie le contexte de securite du thread appelant, sinon le jeton serait perdu.
	 */
	@Bean
	Customizer<Resilience4JCircuitBreakerFactory> securityContextForCircuitBreakers() {
		ExecutorService executor = new DelegatingSecurityContextExecutorService(Executors.newCachedThreadPool());
		return factory -> {
			factory.configureExecutorService(executor);
			factory.configureGroupExecutorService(group -> executor);
		};
	}
}
