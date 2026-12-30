package com.autoworld.repairmaintenance.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import feign.RequestInterceptor;

/**
 * Atelier 5 - propage le jeton Bearer de l'utilisateur courant dans les appels Feign sortants
 * (MS1, MS4, MS5, MS6) pour que l'identite traverse toute la chaine de microservices.
 */
@Configuration
public class FeignAuthConfig {

	@Bean
	public RequestInterceptor bearerTokenInterceptor() {
		return template -> {
			Authentication auth = SecurityContextHolder.getContext().getAuthentication();
			if (auth instanceof JwtAuthenticationToken jwtAuth) {
				template.header("Authorization", "Bearer " + jwtAuth.getToken().getTokenValue());
			}
		};
	}

}
