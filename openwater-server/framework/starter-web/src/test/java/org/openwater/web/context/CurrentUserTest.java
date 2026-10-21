package org.openwater.web.context;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.*;

/** CurrentUser util 单测（B1-1）：principal=Long userId / credentials=username 契约（filter 组装口径同源）。 */
class CurrentUserTest {

    @AfterEach
    void clear() { SecurityContextHolder.clearContext(); }

    @Test
    void userIdReturnsPrincipalLong() {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(5001L, "admin", null));
        assertEquals(5001L, CurrentUser.userId());
    }

    @Test
    void usernameReturnsCredentials() {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(5001L, "admin", null));
        assertEquals("admin", CurrentUser.usernameOr("系统"));
    }

    @Test
    void literalNullStringFallsBack() {
        // "null" 字面量边缘（旧源已知限制）：credentials="null" → 回退默认
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(5001L, "null", null));
        assertEquals("系统", CurrentUser.usernameOr("系统"));
    }

    @Test
    void blankCredentialsFallBack() {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(5001L, "  ", null));
        assertEquals("系统", CurrentUser.usernameOr("系统"));
    }

    @Test
    void anonymousReturnsDefault() {
        assertEquals("系统", CurrentUser.usernameOr("系统"));
        assertNull(CurrentUser.userId());
    }
}
