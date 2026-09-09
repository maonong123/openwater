package com.water.supply.config;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Map;

@Component
public class JwtConfig {
    @Value("${water.jwt.secret:water-platform-secret-key-must-be-at-least-256-bits-long}")
    private String secret;
    private static final long EXPIRATION = 30L * 24 * 60 * 60 * 1000; // 30天

    private SecretKey getKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String sign(Long userId, String username) {
        return sign(userId, username, null, null);
    }

    /**
     * 签发并写入角色 claim：{@code roleKey}（主角色，取第一个）与 {@code roleKeys}（完整列表）。
     * 保留无角色入参的 {@link #sign(Long, String)} 兼容。
     */
    public String sign(Long userId, String username, String primaryRoleKey, List<String> roleKeys) {
        io.jsonwebtoken.JwtBuilder builder = Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("username", username)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + EXPIRATION))
                .signWith(getKey(), Jwts.SIG.HS256);
        if (primaryRoleKey != null && !primaryRoleKey.isBlank()) {
            builder.claim("roleKey", primaryRoleKey);
        }
        if (roleKeys != null && !roleKeys.isEmpty()) {
            builder.claim("roleKeys", roleKeys);
        }
        return builder.compact();
    }

    public Claims verify(String token) {
        return Jwts.parser().verifyWith(getKey()).build().parseSignedClaims(token).getPayload();
    }
}
