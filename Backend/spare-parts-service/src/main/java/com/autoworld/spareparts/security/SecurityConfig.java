package com.autoworld.spareparts.security;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, JwtAuthenticationConverter roles) throws Exception {
        return http.csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Une erreur inattendue reste une 500 lisible, au lieu d'un 403 sur la page /error.
                        .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/v3/api-docs", "/v3/api-docs/**",
                                "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers("/actuator/**", "/demo/**", "/api/parts-orders/*/ship").hasRole("ADMIN")
                        .requestMatchers("/api/parts/**", "/api/parts-orders", "/api/parts-orders/**").hasAnyRole("USER", "ADMIN", "PRO")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(roles)))
                .build();
    }

    @Bean(destroyMethod = "shutdown")
    java.util.concurrent.ExecutorService feignSecurityExecutor() {
        return new org.springframework.security.concurrent.DelegatingSecurityContextExecutorService(
                java.util.concurrent.Executors.newCachedThreadPool());
    }

    @Bean
    org.springframework.cloud.client.circuitbreaker.Customizer<org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory>
            feignSecurityContext(java.util.concurrent.ExecutorService feignSecurityExecutor) {
        return factory -> factory.configureExecutorService(feignSecurityExecutor);
    }

    @Bean
    RequestInterceptor bearerTokenInterceptor() {
        return template -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth instanceof JwtAuthenticationToken token && token.isAuthenticated()) {
                template.removeHeader(HttpHeaders.AUTHORIZATION);
                template.header(HttpHeaders.AUTHORIZATION, "Bearer " + token.getToken().getTokenValue());
            }
        };
    }
}
