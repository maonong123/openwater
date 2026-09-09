package com.water.supply.config;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthGatewayFilterTest {
    private static final String SECRET = "test-gateway-jwt-secret-must-be-at-least-256-bits";
    private static final String INTERNAL = "test-internal-secret";

    private String token(Date expiration) {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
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
    void tamperedTokenIsRejected() {
        String valid = token(new Date(System.currentTimeMillis() + 60_000));
        String tampered = valid.substring(0, valid.length() - 1) + (valid.endsWith("a") ? "b" : "a");
        assertEquals(AuthGatewayFilter.Decision.UNAUTHORIZED,
                AuthGatewayFilter.decide("GET", "/api/meter/list", null,
                        "Bearer " + tampered, INTERNAL, SECRET));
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
}
