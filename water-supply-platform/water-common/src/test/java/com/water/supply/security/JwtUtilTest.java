package com.water.supply.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.*;

class JwtUtilTest {
    private static final String SECRET = "test-secret-key-must-be-at-least-256-bits-long";

    private JwtUtil jwtUtil() throws Exception {
        JwtUtil util = new JwtUtil();
        Field secret = JwtUtil.class.getDeclaredField("secret");
        secret.setAccessible(true);
        secret.set(util, SECRET);
        return util;
    }

    @Test
    void verifiesTokenSignedWithCorrectKey() throws Exception {
        JwtUtil util = jwtUtil();
        String token = util.sign(7L, "alice");
        Claims claims = util.verify(token);
        assertEquals("7", claims.getSubject());
        assertEquals("alice", claims.get("username"));
    }

    @Test
    void rejectsTamperedToken() throws Exception {
        JwtUtil util = jwtUtil();
        String token = util.sign(7L, "alice");
        String tampered = token.substring(0, token.length() - 2) + "xx";
        assertThrows(JwtException.class, () -> util.verify(tampered));
    }
}
