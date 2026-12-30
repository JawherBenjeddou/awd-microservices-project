package tn.esprit.autoworld.gateway.config;

import java.net.URI;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class IdentityFilter implements GlobalFilter {
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        var request = exchange.getRequest();
        String path = request.getPath().value();
        // Only MS1 may create conversations and post system messages.
        // Only MS2 may open or refund a payment: a browser pays with POST /api/payments/{id}/pay.
        if (request.getMethod() == HttpMethod.POST && (path.matches("/api/interactions/messagerie/conversations/?")
                || path.matches("/api/payments/?") || path.matches("/api/payments/[^/]+/refund/?"))) {
            exchange.getResponse().setStatusCode(HttpStatus.FORBIDDEN);
            return exchange.getResponse().setComplete();
        }
        exchange.getResponse().beforeCommit(() -> {
            URI target = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_REQUEST_URL_ATTR);
            // Port -1 : reponse de repli du circuit breaker, aucune instance n'a repondu
            if (target != null && target.getPort() > 0 && path.startsWith("/api/")) {
                exchange.getResponse().getHeaders().set("X-Instance-Port", String.valueOf(target.getPort()));
            }
            return Mono.empty();
        });
        return exchange.getPrincipal().ofType(JwtAuthenticationToken.class)
            .map(auth -> auth.getToken().getClaimAsString("profile_id") == null ? ""
                    : auth.getToken().getClaimAsString("profile_id"))
            .defaultIfEmpty("")
            .flatMap(id -> {
                // MS6 trusts X-Profile-Id to find the owner of a payment: no profile, no payments.
                if (id.isBlank() && path.startsWith("/api/payments")) {
                    exchange.getResponse().setStatusCode(HttpStatus.FORBIDDEN);
                    return exchange.getResponse().setComplete();
                }
                return chain.filter(exchange.mutate().request(request.mutate().headers(headers -> {
                    headers.remove("X-Profile-Id");
                    if (!id.isBlank()) headers.set("X-Profile-Id", id);
                }).build()).build());
            });
    }
}
