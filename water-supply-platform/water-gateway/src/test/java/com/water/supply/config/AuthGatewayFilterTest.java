package com.water.supply.config;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthGatewayFilterTest {
    private static final String SECRET = "test-gateway-jwt-secret-must-be-at-least-256-bits";
    private static final String INTERNAL = "test-internal-secret";

    private String token(Date expiration) {
        return tokenSignedWith(expiration, SECRET);
    }

    /** 用错误密钥签发，确定性验签失败（截断末位受 base64url padding 影响，可能仍解码出相同字节） */
    private String tokenSignedWith(Date expiration, String secret) {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder().subject("7").claim("roleKey", "admin")
                .issuedAt(new Date(System.currentTimeMillis() - 1000))
                .expiration(expiration).signWith(key, Jwts.SIG.HS256).compact();
    }

    @Test
    void validTokenIsAllowed() {
        assertEquals(AuthGatewayFilter.Decision.ALLOW_JWT,
                AuthGatewayFilter.decide("GET", "/api/meter/list", null,
                        "Bearer " + token(new Date(System.currentTimeMillis() + 60_000)), INTERNAL, SECRET));
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        String foreign = tokenSignedWith(new Date(System.currentTimeMillis() + 60_000),
                "attacker-controlled-jwt-secret-must-also-be-long-enough");
        assertEquals(AuthGatewayFilter.Decision.UNAUTHORIZED,
                AuthGatewayFilter.decide("GET", "/api/meter/list", null,
                        "Bearer " + foreign, INTERNAL, SECRET));
    }

    @Test
    void expiredTokenIsRejected() {
        assertEquals(AuthGatewayFilter.Decision.UNAUTHORIZED,
                AuthGatewayFilter.decide("GET", "/api/meter/list", null,
                        "Bearer " + token(new Date(System.currentTimeMillis() - 60_000)), INTERNAL, SECRET));
    }

    @Test
    void validInternalSecretIsAllowed() {
        assertEquals(AuthGatewayFilter.Decision.ALLOW_INTERNAL,
                AuthGatewayFilter.decide("GET", "/api/meter/list", INTERNAL, null, INTERNAL, SECRET));
    }

    @Test
    void noCredentialsAreRejected() {
        assertEquals(AuthGatewayFilter.Decision.UNAUTHORIZED,
                AuthGatewayFilter.decide("GET", "/api/meter/list", null, null, INTERNAL, SECRET));
    }

    @Test
    void wrongInternalSecretWithoutJwtIsForbidden() {
        assertEquals(AuthGatewayFilter.Decision.FORBIDDEN,
                AuthGatewayFilter.decide("GET", "/api/meter/list", "wrong", null, INTERNAL, SECRET));
    }

    @Test
    void whitelistUsesGatewayExternalPath() {
        assertTrue(AuthGatewayFilter.isWhitelisted("/api/user/user/login"));
        assertTrue(AuthGatewayFilter.isWhitelisted("/api/auth/refresh"));
        assertTrue(AuthGatewayFilter.isWhitelisted("/v3/api-docs/water-user"));
    }

    @Test
    void deniedRequestUsesHttpUnauthorizedStatus() {
        AuthGatewayFilter filter = new AuthGatewayFilter();
        ReflectionTestUtils.setField(filter, "internalSecret", INTERNAL);
        ReflectionTestUtils.setField(filter, "jwtSecret", SECRET);
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/meter/list").build());
        GatewayFilterChain chain = e -> Mono.error(new AssertionError("denied request must not reach downstream"));

        filter.filter(exchange, chain).block();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void publicDefaultSecretsAreRejectedByValidator() {
        AuthGatewayFilter filter = new AuthGatewayFilter();
        ReflectionTestUtils.setField(filter, "jwtSecret", AuthGatewayFilter.PUBLIC_JWT_SECRET);
        ReflectionTestUtils.setField(filter, "internalSecret", AuthGatewayFilter.PUBLIC_INTERNAL_SECRET);

        assertThatThrownBy(filter::validateSecrets)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("公开默认密钥");
    }
}
