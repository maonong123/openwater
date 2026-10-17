package org.openwater.security;

import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtUtilTest {

    /** 满足 HS256 >= 32 字符要求的测试密钥（仅供单测，非生产值）。 */
    private static final String SECRET = "0123456789abcdef0123456789abcdef01";

    private JwtProperties props() {
        JwtProperties props = new JwtProperties();
        props.setSecret(SECRET);
        return props;
    }

    @Test
    void roundTripShouldPreserveSubjectUsernameRolesIssuer() {
        JwtUtil jwtUtil = new JwtUtil(props());
        String token = jwtUtil.sign(42L, "zhangsan", List.of("admin", "operator"));
        Claims claims = jwtUtil.verify(token);
        assertEquals("42", claims.getSubject());
        assertEquals("zhangsan", claims.get("username", String.class));
        assertEquals(List.of("admin", "operator"), claims.get("roles", List.class));
        assertEquals("openwater", claims.getIssuer());
    }

    @Test
    void expirationShouldFollowExpireDaysDefaultThirtyDays() {
        JwtUtil jwtUtil = new JwtUtil(props());
        Claims claims = jwtUtil.verify(jwtUtil.sign(42L, "zhangsan", List.of("admin")));
        assertEquals(30L * 86_400_000L,
                claims.getExpiration().getTime() - claims.getIssuedAt().getTime());
    }

    @Test
    void expirationShouldFollowConfiguredExpireDays() {
        JwtProperties props = props();
        props.setExpireDays(1);
        JwtUtil jwtUtil = new JwtUtil(props);
        Claims claims = jwtUtil.verify(jwtUtil.sign(42L, "zhangsan", List.of("admin")));
        assertEquals(86_400_000L,
                claims.getExpiration().getTime() - claims.getIssuedAt().getTime());
    }

    @Test
    void tamperedTokenShouldBeRejected() {
        JwtUtil jwtUtil = new JwtUtil(props());
        String token = jwtUtil.sign(42L, "zhangsan", List.of("admin", "operator"));
        String tampered = token.substring(0, token.length() - 4) + "AAAA"; // 篡改签名段
        assertThrows(Exception.class, () -> jwtUtil.verify(tampered));
    }

    @Test
    void issuerMismatchShouldBeRejected() {
        JwtProperties props = props();
        String token = new JwtUtil(props).sign(42L, "zhangsan", List.of("admin"));
        JwtProperties otherIssuer = props();
        otherIssuer.setIssuer("water-supply");
        assertThrows(Exception.class, () -> new JwtUtil(otherIssuer).verify(token));
    }

    @Test
    void nullRolesShouldOmitRolesClaim() {
        JwtUtil jwtUtil = new JwtUtil(props());
        Claims claims = jwtUtil.verify(jwtUtil.sign(42L, "zhangsan", null));
        assertFalse(claims.containsKey("roles"));
    }
}
