package org.openwater.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    /** 满足 HS256 >= 32 字符要求的测试密钥（仅供单测，非生产值）。 */
    private static final String SECRET = "0123456789abcdef0123456789abcdef01";

    @Mock
    private StringRedisTemplate redisTemplate;

    private JwtUtil jwtUtil;
    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        JwtProperties props = new JwtProperties();
        props.setSecret(SECRET);
        jwtUtil = new JwtUtil(props);
        filter = new JwtAuthenticationFilter(jwtUtil, redisTemplate);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private MockHttpServletRequest bearer(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", JwtAuthenticationFilter.BEARER + token);
        return request;
    }

    @Test
    void validTokenShouldAuthenticateWithRoleAuthorities() throws Exception {
        String token = jwtUtil.sign(42L, "zhangsan", List.of("admin", "operator"));
        when(redisTemplate.hasKey(JwtAuthenticationFilter.BLACKLIST_PREFIX + token)).thenReturn(false);

        filter.doFilter(bearer(token), new MockHttpServletResponse(), new MockFilterChain());

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertEquals(42L, authentication.getPrincipal());
        assertEquals("zhangsan", authentication.getCredentials());
        assertEquals(2, authentication.getAuthorities().size());
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_admin".equals(a.getAuthority())));
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_operator".equals(a.getAuthority())));
    }

    @Test
    void tamperedTokenShouldStayAnonymousAndProceedChain() throws Exception {
        String token = jwtUtil.sign(42L, "zhangsan", List.of("admin"));
        String tampered = token.substring(0, token.length() - 4) + "AAAA";
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(bearer(tampered), new MockHttpServletResponse(), chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNotNull(chain.getRequest()); // 无效 token 也放行链路，由授权规则统一 401
    }

    @Test
    void missingHeaderShouldStayAnonymousAndProceedChain() throws Exception {
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNotNull(chain.getRequest());
    }

    @Test
    void blacklistedTokenShouldNotAuthenticateAndProceedChain() throws Exception {
        String token = jwtUtil.sign(42L, "zhangsan", List.of("admin"));
        when(redisTemplate.hasKey(JwtAuthenticationFilter.BLACKLIST_PREFIX + token)).thenReturn(true);
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(bearer(token), new MockHttpServletResponse(), chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNotNull(chain.getRequest());
    }

    @Test
    void nullRolesClaimShouldAuthenticateWithEmptyAuthorities() throws Exception {
        String token = jwtUtil.sign(42L, "zhangsan", null);
        when(redisTemplate.hasKey(anyString())).thenReturn(false);

        filter.doFilter(bearer(token), new MockHttpServletResponse(), new MockFilterChain());

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertEquals(42L, authentication.getPrincipal());
        assertTrue(authentication.getAuthorities().isEmpty());
    }

    @Test
    void redisFailureOnBlacklistCheckShouldFailClosedAndProceedChain() throws Exception {
        String token = jwtUtil.sign(42L, "zhangsan", List.of("admin"));
        when(redisTemplate.hasKey(anyString())).thenThrow(new DataAccessResourceFailureException("redis down"));
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(bearer(token), new MockHttpServletResponse(), chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication()); // fail-closed：按拒绝处理
        assertNotNull(chain.getRequest());
    }
}
