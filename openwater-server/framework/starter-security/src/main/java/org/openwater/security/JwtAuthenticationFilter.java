package org.openwater.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Slf4j
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    public static final String BEARER = "Bearer ";

    /** authorities 前缀（filter 组装与登录侧剥前缀还原同源，M-6 魔数清理）。 */
    public static final String ROLE_PREFIX = "ROLE_";

    private final JwtUtil jwtUtil;
    private final StringRedisTemplate redisTemplate;

    public static final String BLACKLIST_PREFIX = "openwater:jwt:blacklist:";

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse resp, FilterChain chain)
            throws ServletException, IOException {
        String auth = req.getHeader("Authorization");
        if (auth != null && auth.startsWith(BEARER)) {
            String token = auth.substring(BEARER.length());
            try {
                Claims claims = jwtUtil.verify(token);
                try {
                    if (Boolean.TRUE.equals(redisTemplate.hasKey(BLACKLIST_PREFIX + token))) {
                        log.warn("[安全] 黑名单 token 请求，按匿名处理（不打印 token）");
                    } else {
                        setAuthentication(claims);
                    }
                } catch (DataAccessException e) {
                    // Redis 故障：黑名单无法校验，fail-closed 不放行，但必须有日志可见性（评审 follow-up I-2）
                    log.error("[安全] 黑名单校验 Redis 异常，按拒绝处理", e);
                }
            } catch (Exception e) {
                // 无效 token（篡改/过期/malformed/subject 异常）按匿名处理，由授权规则统一拒绝
                log.debug("Bearer token 验证失败: {}", e.getClass().getSimpleName());
            }
        }
        // 全程仅一处 chain 调用点（评审 follow-up I-1：防止黑名单命中路径链路二次执行）
        chain.doFilter(req, resp);
    }

    private void setAuthentication(Claims claims) {
        List<String> roles = claims.get("roles", List.class);
        var authorities = (roles == null ? List.<String>of() : roles).stream()
            .map(r -> new SimpleGrantedAuthority(ROLE_PREFIX + r)).toList();
        var authentication = new UsernamePasswordAuthenticationToken(
            Long.valueOf(claims.getSubject()), claims.get("username", String.class), authorities);
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }
}
