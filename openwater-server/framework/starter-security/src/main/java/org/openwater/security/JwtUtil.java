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
        var b = Jwts.builder()
            .subject(String.valueOf(userId))
            .claim("username", username)
            .claim("roles", roleCodes)
            .issuer(props.getIssuer())
            .issuedAt(new Date())
            .expiration(new Date(System.currentTimeMillis() + props.getExpireDays() * 86_400_000L));
        return b.signWith(key(), Jwts.SIG.HS256).compact();
    }

    public Claims verify(String token) {
        return Jwts.parser().verifyWith(key()).requireIssuer(props.getIssuer())
            .build().parseSignedClaims(token).getPayload();
    }
}
