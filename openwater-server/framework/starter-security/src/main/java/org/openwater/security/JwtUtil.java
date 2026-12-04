package org.openwater.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

@RequiredArgsConstructor
public class JwtUtil {
    private final JwtProperties props;

    private SecretKey key() {
        return Keys.hmacShaKeyFor(props.getSecret().getBytes(StandardCharsets.UTF_8));
    }

    public String sign(Long userId, String username, List<String> roleCodes) {
        // iat 与 exp 必须取同一时间基准，否则两次读取时钟之间的流逝会让 exp-iat 偏离 expireDays。
        long now = System.currentTimeMillis();
        var b = Jwts.builder()
            .subject(String.valueOf(userId))
            .claim("username", username)
            .claim("roles", roleCodes)
            .issuer(props.getIssuer())
            .issuedAt(new Date(now))
            .expiration(new Date(now + props.getExpireDays() * 86_400_000L));
        return b.signWith(key(), Jwts.SIG.HS256).compact();
    }

    public Claims verify(String token) {
        return Jwts.parser().verifyWith(key()).requireIssuer(props.getIssuer())
            .build().parseSignedClaims(token).getPayload();
    }
}
