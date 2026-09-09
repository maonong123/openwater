package com.water.supply.security;

import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.water.supply.feign.UserClient;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 统一鉴权拦截器：
 * <ul>
 *   <li>方法上标注 {@link InternalApi}：接受有效 {@code X-Internal-Secret} 或登录 JWT/Sa-Token</li>
 *   <li>非 {@link InternalApi} 接口：必须已登录（Sa-Token 会话有效），否则 401</li>
 *   <li>健康检查、Swagger、登录注册等路径通过白名单直接放行</li>
 * </ul>
 * 注册位置：{@code WebAuthAutoConfiguration#authInterceptorRegistration}，
 * 通过 {@code META-INF/spring/.../AutoConfiguration.imports} 在各业务服务自动装配。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {

    private final ObjectMapper objectMapper;
    private final JwtUtil jwtUtil;
    private final ObjectProvider<UserClient> userClientProvider;

    @Value("${water.internal.secret:water-internal-secret-2026}")
    private String internalSecret;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 放行白名单
        String uri = request.getRequestURI();
        if (isWhitelist(uri)) {
            return true;
        }

        // CORS 预检放行
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            response.setStatus(HttpServletResponse.SC_OK);
            return true;
        }

        HandlerMethod method = handler instanceof HandlerMethod hm ? hm : null;
        boolean isInternal = method != null && method.hasMethodAnnotation(InternalApi.class);

        if (isInternal) {
            String secret = request.getHeader("X-Internal-Secret");
            // 有效内部密钥代表系统调用，跳过业务角色检查。
            if (secret != null && constantTimeEquals(secret, internalSecret)) {
                return true;
            }
            if (!authenticateUser(request, response, false)) {
                writeUnauthorized(response, 403, "内部接口需要有效的 X-Internal-Secret 或登录态");
                return false;
            }
        } else if (!authenticateUser(request, response, true)) {
            return false;
        }

        RequireRoles required = method == null ? null : method.getMethodAnnotation(RequireRoles.class);
        if (required != null && !RequireRolesCheck.matches(resolveUserRoles(request), required.value())) {
            writeUnauthorized(response, 403, "没有相关权限");
            return false;
        }
        return true;
    }

    /**
     * @param writeOnFail true 时按原逻辑写 401；false 时失败不写 body（由调用方写 403）
     */
    private boolean authenticateUser(HttpServletRequest request, HttpServletResponse response, boolean writeOnFail)
            throws Exception {
        String auth = request.getHeader("Authorization");
        if (auth != null && !auth.isBlank()) {
            String jwt = auth.startsWith("Bearer ") ? auth.substring(7) : auth;
            try {
                Claims claims = jwtUtil.verify(jwt);
                String userId = claims.getSubject();
                if (userId != null && !StpUtil.isLogin()) {
                    StpUtil.login(Long.valueOf(userId));
                }
                return true;
            } catch (Exception e) {
                log.warn("[Auth] JWT 验证失败 uri={}, msg={}", request.getRequestURI(), e.getMessage());
                if (writeOnFail) {
                    writeUnauthorized(response, 401, "Token 无效或已过期");
                }
                return false;
            }
        }
        try {
            StpUtil.checkLogin();
            return true;
        } catch (Exception e) {
            log.warn("[Auth] 未登录访问 uri={}, msg={}", request.getRequestURI(), e.getMessage());
            if (writeOnFail) {
                writeUnauthorized(response, 401, "未登录或登录已过期");
            }
            return false;
        }
    }

    /**
     * 解析当前请求用户的角色集合，用于 {@link RequireRoles} 校验。
     * 优先从 JWT 的 {@code roleKeys}/{@code roleKey} claims 读取；
     * 无 Bearer Token（如 Sa-Token 会话登录）时回退调用 UserClient 查询当前用户。
     */
    private Set<String> resolveUserRoles(HttpServletRequest request) {
        String auth = request.getHeader("Authorization");
        if (auth != null && !auth.isBlank()) {
            String jwt = auth.startsWith("Bearer ") ? auth.substring(7) : auth;
            try {
                Set<String> roles = new HashSet<>();
                Claims claims = jwtUtil.verify(jwt);
                Object roleKeys = claims.get("roleKeys");
                if (roleKeys instanceof List<?> list) {
                    for (Object o : list) {
                        if (o != null) roles.add(String.valueOf(o));
                    }
                }
                if (roles.isEmpty()) {
                    Object roleKey = claims.get("roleKey");
                    if (roleKey != null) roles.add(String.valueOf(roleKey));
                }
                if (!roles.isEmpty()) {
                    return roles;
                }
            } catch (Exception e) {
                log.warn("[Auth] 解析角色 claim 失败 uri={}, msg={}", request.getRequestURI(), e.getMessage());
            }
        }
        return resolveRolesFromCurrentUser();
    }

    /** 回退：经 Sa-Token 会话 + UserClient 查询当前用户角色（尽力而为，失败返回空集）。 */
    private Set<String> resolveRolesFromCurrentUser() {
        try {
            UserClient client = userClientProvider.getIfAvailable();
            if (client == null) {
                return Collections.emptySet();
            }
            Map<String, Object> me = client.currentUser();
            if (me == null) {
                return Collections.emptySet();
            }
            Set<String> roles = new HashSet<>();
            collectRoleKey(me, roles);
            Object data = me.get("data");
            if (data instanceof Map<?, ?> m) {
                collectRoleKey(m, roles);
            }
            return roles;
        } catch (Exception e) {
            log.warn("[Auth] 查询当前用户角色失败, msg={}", e.getMessage());
            return Collections.emptySet();
        }
    }

    @SuppressWarnings("unchecked")
    private void collectRoleKey(Map<?, ?> map, Set<String> roles) {
        Object roleKey = map.get("roleKey");
        if (roleKey != null) roles.add(String.valueOf(roleKey));
    }

    private boolean isWhitelist(String uri) {
        if (uri == null) return true;
        // 登录注册、健康检查、文档
        if (uri.equals("/user/login") || uri.equals("/user/register")
                || uri.equals("/login") || uri.equals("/register")) {
            return true;
        }
        return uri.startsWith("/doc.html")
                || uri.startsWith("/swagger-resources")
                || uri.startsWith("/v3/api-docs")
                || uri.startsWith("/webjars")
                || uri.startsWith("/favicon.ico")
                || uri.startsWith("/actuator");
    }

    private boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        if (a.length() != b.length()) return false;
        int diff = 0;
        for (int i = 0; i < a.length(); i++) {
            diff |= a.charAt(i) ^ b.charAt(i);
        }
        return diff == 0;
    }

    private void writeUnauthorized(HttpServletResponse response, int code, String msg) throws Exception {
        response.setStatus(HttpServletResponse.SC_OK); // 业务约定 200，由 body code 表达
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        Map<String, Object> body = new HashMap<>();
        body.put("code", code);
        body.put("message", msg);
        body.put("msg", msg);
        body.put("data", null);
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }

    /**
     * 暴露给 Gateway 过滤器：校验内部 secret（常量时间比较）。
     */
    public static boolean checkInternalSecret(String provided, String expected) {
        if (provided == null || expected == null) return false;
        if (provided.length() != expected.length()) return false;
        int diff = 0;
        for (int i = 0; i < provided.length(); i++) {
            diff |= provided.charAt(i) ^ expected.charAt(i);
        }
        return diff == 0;
    }

    /**
     * 暴露给 Gateway 过滤器：判断 URI 是否属于白名单（直接放行）。
     */
    public static boolean isWhitelistUri(String uri) {
        if (uri == null) return true;
        if (uri.equals("/user/login") || uri.equals("/user/register")
                || uri.equals("/login") || uri.equals("/register")) {
            return true;
        }
        return uri.startsWith("/doc.html")
                || uri.startsWith("/swagger-resources")
                || uri.startsWith("/v3/api-docs")
                || uri.startsWith("/webjars")
                || uri.startsWith("/favicon.ico")
                || uri.startsWith("/actuator");
    }

    public String getInternalSecret() {
        return internalSecret;
    }
}
