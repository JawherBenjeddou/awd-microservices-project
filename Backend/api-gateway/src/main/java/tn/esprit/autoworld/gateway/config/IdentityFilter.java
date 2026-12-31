package tn.esprit.autoworld.gateway.config;

import java.net.URI;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class IdentityFilter implements GlobalFilter {

    /**
     * Identity of the caller, written from the validated token and never taken from the browser.
     * MS6 (Node.js) does not read the JWT: it trusts these headers. The profile is the one of MS5,
     * the subject is the customer id of MS3, the roles protect the moderation endpoints.
     */
    private static final List<String> IDENTITY_HEADERS = List.of("X-Profile-Id", "X-User-Id", "X-User-Roles");

    private record Caller(String profile, String subject, String roles) {
        static final Caller ANONYMOUS = new Caller("", "", "");

        static Caller of(Jwt token) {
            String profile = token.getClaimAsString("profile_id");
            Map<String, Object> realm = token.getClaimAsMap("realm_access");
            String roles = realm != null && realm.get("roles") instanceof Collection<?> names
                    ? names.stream().map(String::valueOf).collect(Collectors.joining(",")) : "";
            return new Caller(profile == null ? "" : profile, token.getSubject() == null ? "" : token.getSubject(),
                    roles);
        }
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        var request = exchange.getRequest();
        String path = request.getPath().value();
        // A service behind the Gateway may answer /api/payments/5/REFUND like /refund: the rules
        // on who may call a path compare it in lower case.
        String lower = path.toLowerCase(Locale.ROOT);
        // Only MS1 may create conversations and post system messages.
        // Only MS2 and MS4 may open or refund a payment: a browser pays with POST /api/payments/{id}/pay.
        if (request.getMethod() == HttpMethod.POST && (lower.matches("/api/interactions/messagerie/conversations/?")
                || lower.matches("/api/payments/?") || lower.matches("/api/payments/[^/]+/refund/?"))) {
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
            .map(auth -> Caller.of(auth.getToken()))
            .defaultIfEmpty(Caller.ANONYMOUS)
            .flatMap(caller -> {
                // MS6 trusts X-Profile-Id to find the owner of a payment: no profile, no payments.
                if (caller.profile().isBlank() && lower.startsWith("/api/payments")) {
                    exchange.getResponse().setStatusCode(HttpStatus.FORBIDDEN);
                    return exchange.getResponse().setComplete();
                }
                return chain.filter(exchange.mutate().request(request.mutate().headers(headers -> {
                    // "Connection" belongs to the link between the client and the Gateway. Forwarded,
                    // it names headers for the Gateway to drop on the way: "Connection: X-Profile-Id"
                    // would remove the identity written below.
                    headers.remove(HttpHeaders.CONNECTION);
                    IDENTITY_HEADERS.forEach(headers::remove);
                    if (!caller.profile().isBlank()) headers.set("X-Profile-Id", caller.profile());
                    if (!caller.subject().isBlank()) headers.set("X-User-Id", caller.subject());
                    if (!caller.roles().isBlank()) headers.set("X-User-Roles", caller.roles());
                }).build()).build());
            });
    }
}
