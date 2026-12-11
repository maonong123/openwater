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

/**
 * JWT 配置：签发令牌。
 *
 * <p>密钥由 {@code water.jwt.secret} 注入；生产必须通过环境变量提供强随机密钥，
 * 禁止使用源码中的历史默认值。空值、过短和已泄露默认值由
 * {@link com.water.supply.security.SecretValidator} 在启动阶段拒绝。</p>
 */
@Component
public class JwtConfig {
    @Value("${water.jwt.secret:}")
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
