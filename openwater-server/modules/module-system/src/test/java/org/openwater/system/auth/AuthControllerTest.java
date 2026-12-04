package org.openwater.system.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.security.JwtAuthenticationFilter;
import org.openwater.system.auth.dto.ChangePasswordRequest;
import org.openwater.system.auth.dto.LoginRequest;
import org.openwater.system.auth.dto.LoginResponse;
import org.openwater.system.menu.MenuTreeVO;
import org.openwater.system.service.PermsLoader;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

/**
 * 认证端点直测（登录链：login/profile/routes/perms/logout/password）。
 *
 * <p>备案：
 * ① SecurityContext 辅助=文末内嵌 SecurityContextHolderSetup（AlarmControllerTest 同款），
 * authorities 携 ROLE_ 前缀（JwtAuthenticationFilter 组装口径同源），profile 端剥前缀还原。
 * ② controller 纯透传形态（login/routes/perms/logout/password 逻辑体逐字在 service/
 * PermsLoader）——直测以 stub 返回→透传断言+verify 参数收敛。
 * ③ profile 的 userId/username 取自 SecurityContext（CurrentUser 单源），非 mock。
 */
class AuthControllerTest {

    private AuthController controller;
    private LoginService loginService;
    private PermsLoader permsLoader;
    private HttpServletRequest http;

    @BeforeEach
    void setUp() {
        loginService = mock(LoginService.class);
        permsLoader = mock(PermsLoader.class);
        controller = new AuthController(loginService, permsLoader);
        http = mock(HttpServletRequest.class);
    }

    @AfterEach
    void clean() {
        SecurityContextHolderSetup.clear();
    }

    @Test
    void loginPassesRequestAndRemoteAddr() {
        LoginRequest req = new LoginRequest("admin", "admin123");
        LoginResponse resp = new LoginResponse(7L, "admin", "token-1");
        when(http.getRemoteAddr()).thenReturn("127.0.0.1");
        when(loginService.login(eq(req), eq("127.0.0.1"))).thenReturn(resp);

        LoginResponse data = controller.login(req, http).getData();

        assertSame(resp, data);
        assertEquals("token-1", data.accessToken());
        assertEquals(7L, data.userId());
        // 备案②：login 逻辑体在 service，controller 仅透传 req + http.getRemoteAddr()
        verify(loginService).login(req, "127.0.0.1");
    }

    @Test
    void profileReturnsUserIdUsernameAndStrippedRoles() {
        // 传入裸角色码，setup 内部统一加 ROLE_ 前缀（filter 组装口径同源）
        SecurityContextHolderSetup.login(7L, "admin", "admin");

        Map<String, Object> data = controller.profile().getData();

        assertEquals(7L, data.get("userId"));
        assertEquals("admin", data.get("username"));
        // 备案①：authorities 携 ROLE_ 前缀，profile 剥前缀还原角色编码
        assertEquals(List.of("admin"), data.get("roles"));
    }

    @Test
    void routesDelegatesToPermsLoader() {
        SecurityContextHolderSetup.login(7L, "admin");
        List<MenuTreeVO> tree = List.of(new MenuTreeVO(1L, "系统管理", "system", null, null, new java.util.ArrayList<>()));
        when(permsLoader.routeTreeOf(7L)).thenReturn(tree);

        List<MenuTreeVO> data = controller.routes().getData();

        assertSame(tree, data);
        verify(permsLoader).routeTreeOf(7L);
    }

    @Test
    void permsDelegatesToPermsLoader() {
        SecurityContextHolderSetup.login(7L, "admin");
        List<String> perms = List.of("system:user:list", "system:user:create");
        when(permsLoader.permsOf(7L)).thenReturn(perms);

        List<String> data = controller.perms().getData();

        assertSame(perms, data);
        assertEquals(2, data.size());
        verify(permsLoader).permsOf(7L);
    }

    @Test
    void logoutBlacklistsTokenWhenBearerPresent() {
        when(http.getHeader("Authorization")).thenReturn("Bearer token-1");

        controller.logout(http);

        verify(loginService).logout("token-1");
        // 登出应清空 SecurityContext
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void logoutWithoutBearerStillClearsContext() {
        when(http.getHeader("Authorization")).thenReturn(null);

        controller.logout(http);

        // 无 Bearer 头：不调 service 登出，但仍清空上下文
        verify(loginService, never()).logout(any());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void changePasswordDelegatesCurrentUserAndBothPasswords() {
        SecurityContextHolderSetup.login(7L, "admin");
        ChangePasswordRequest req = new ChangePasswordRequest("old123", "new456");

        controller.changePassword(req);

        verify(loginService).changePassword(eq(7L), eq("old123"), eq("new456"));
    }

    /**
     * SecurityContext 测试桩（备案①）：authorities 携 ROLE_ 前缀（filter 组装口径同源）。
     */
    private static final class SecurityContextHolderSetup {

        private SecurityContextHolderSetup() {
        }

        static void login(long userId, String username, String... roles) {
            List<GrantedAuthority> authorities = java.util.Arrays.stream(roles)
                    .map(r -> new SimpleGrantedAuthority(JwtAuthenticationFilter.ROLE_PREFIX + r))
                    .map(a -> (GrantedAuthority) a)
                    .toList();
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(userId, username, authorities));
        }

        static void clear() {
            SecurityContextHolder.clearContext();
        }
    }
}
