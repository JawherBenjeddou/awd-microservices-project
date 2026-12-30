package tn.esprit.autoworld.gateway.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** What the Gateway forwards to the services, and what it refuses before any service is called. */
class IdentityFilterTest {

    private static final String SUBJECT = "e58c778a-ef4b-4d21-ad47-4d04b36ee998";

    private final IdentityFilter filter = new IdentityFilter();
    /** The request a service would receive; null when the Gateway answered by itself. */
    private ServerHttpRequest forwarded;
    private final GatewayFilterChain chain = exchange -> {
        forwarded = exchange.getRequest();
        return Mono.empty();
    };

    private static Jwt token(Object profile, String... roles) {
        Jwt.Builder token = Jwt.withTokenValue("token").header("alg", "none").subject(SUBJECT)
                .claim("realm_access", Map.of("roles", List.of(roles)));
        if (profile != null) token.claim("profile_id", profile);
        return token.build();
    }

    private HttpStatus call(MockServerHttpRequest.BaseBuilder<?> request, Jwt token) {
        ServerWebExchange exchange = MockServerWebExchange.from(request);
        if (token != null) {
            exchange = exchange.mutate().principal(Mono.just(new JwtAuthenticationToken(token))).build();
        }
        filter.filter(exchange, chain).block();
        return (HttpStatus) exchange.getResponse().getStatusCode();
    }

    @ParameterizedTest
    @ValueSource(strings = { "/api/payments", "/api/payments/", "/api/payments/5/refund", "/api/payments/5/refund/",
            "/api/payments/5/REFUND", "/api/payments/5/Refund/", "/api/interactions/messagerie/conversations",
            "/api/interactions/messagerie/Conversations/" })
    void refusesTheCallsReservedToTheServicesHoweverThePathIsSpelled(String path) {
        assertThat(call(MockServerHttpRequest.post(path), token(2, "USER"))).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(forwarded).isNull();
    }

    @Test
    void forwardsAPaymentWithTheIdentityOfTheToken() {
        call(MockServerHttpRequest.post("/api/payments/5/pay"), token(2, "USER", "PRO"));

        assertThat(forwarded.getHeaders().getFirst("X-Profile-Id")).isEqualTo("2");
        assertThat(forwarded.getHeaders().getFirst("X-User-Id")).isEqualTo(SUBJECT);
        assertThat(forwarded.getHeaders().getFirst("X-User-Roles")).isEqualTo("USER,PRO");
    }

    @Test
    void replacesTheIdentityHeadersSentByTheClient() {
        call(MockServerHttpRequest.get("/api/reports").header("X-Profile-Id", "1").header("X-User-Id", "someone")
                .header("X-User-Roles", "ADMIN"), token(2, "USER"));

        assertThat(forwarded.getHeaders().get("X-Profile-Id")).containsExactly("2");
        assertThat(forwarded.getHeaders().get("X-User-Id")).containsExactly(SUBJECT);
        assertThat(forwarded.getHeaders().get("X-User-Roles")).containsExactly("USER");
    }

    @Test
    void forwardsNoIdentityWithoutAToken() {
        call(MockServerHttpRequest.get("/api/listings").header("X-Profile-Id", "1").header("X-User-Roles", "ADMIN"),
                null);

        assertThat(forwarded.getHeaders().containsKey("X-Profile-Id")).isFalse();
        assertThat(forwarded.getHeaders().containsKey("X-User-Id")).isFalse();
        assertThat(forwarded.getHeaders().containsKey("X-User-Roles")).isFalse();
    }

    /** "Connection: X-Profile-Id" asks a proxy to drop that header: MS6 would then see no owner to check. */
    @Test
    void doesNotLetTheClientNameHeadersToDrop() {
        call(MockServerHttpRequest.get("/api/payments/5").header(HttpHeaders.CONNECTION, "keep-alive, X-Profile-Id"),
                token(2, "USER"));

        assertThat(forwarded.getHeaders().containsKey(HttpHeaders.CONNECTION)).isFalse();
        assertThat(forwarded.getHeaders().getFirst("X-Profile-Id")).isEqualTo("2");
    }

    @ParameterizedTest
    @ValueSource(strings = { "/api/payments", "/api/payments/5", "/api/payments/5/pay" })
    void refusesThePaymentsToATokenWithoutProfile(String path) {
        assertThat(call(MockServerHttpRequest.get(path), token(null, "USER"))).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(forwarded).isNull();
    }
}
