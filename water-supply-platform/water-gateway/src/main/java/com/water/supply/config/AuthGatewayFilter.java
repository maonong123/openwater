package com.water.supply.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import jakarta.annotation.PostConstruct;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 网关层强制 JWT 校验 GlobalFilter。
 * <p>判定逻辑抽为静态纯函数（{@link #decide}），便于脱离 WebFlux 上下文单测；filter 仅做薄包装。</p>
 * 规则优先级：
 * <ol>
 *   <li>OPTIONS 预检放行</li>
 *   <li>白名单路径放行（按网关完整外部路径判断）</li>
 *   <li>携带有效 {@code X-Internal-Secret}（常量时间比较）放行，内部调用透传</li>
 *   <li>携带有效 JWT（{@code Authorization: Bearer <token>}，water.jwt.secret 验签且未过期）放行</li>
 *   <li>其余拒绝：写 JSON {@code {code:401|403, message, msg, data:null}}，HTTP 状态保持 200</li>
 * </ol>
 * JWT 放行时透传 {@code X-User-Id}、{@code X-Role-Key} 请求头供下游可选读取；
 * 下游仍走自身 Sa-Token/JWT 鉴权，透传头不得绕过下游鉴权。
 */
@Component
public class AuthGatewayFilter implements GlobalFilter, Ordered {

    /** 已泄露的公开密钥，禁止作为生产配置使用。 */
    public static final String PUBLIC_JWT_SECRET = "5d9829bc3fa2aeeea23b7452efde1a0c5525795feeeb079bdbd7b4569936cf72";
    public static final String PUBLIC_INTERNAL_SECRET = "705a88a81cc9172b7292cf587458622213795d4bd596191ce499a82b3e0316d4";
    private static final String LEGACY_WEAK_JWT = "water-platform-secret-key-must-be-at-least-256-bits-long";
    private static final String LEGACY_WEAK_INTERNAL = "water-internal-secret-2026";

    /** 空值默认仅用于让 SecretValidator 返回清晰错误，绝不提供可用凭据。 */
    private static final String EMPTY_SECRET = "";

    public enum Decision { ALLOW_OPTIONS, ALLOW_WHITELIST, ALLOW_INTERNAL, ALLOW_JWT, UNAUTHORIZED, FORBIDDEN }

    @Value("${water.jwt.secret}")
    private String jwtSecret;

    @Value("${water.internal.secret}")
    private String internalSecret;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 启动校验：拒绝空值/过短/历史弱默认值，防止网关用公开弱密钥验签 */
    @PostConstruct
    public void validateSecrets() {
        checkSecret("water.jwt.secret", jwtSecret, LEGACY_WEAK_JWT, PUBLIC_JWT_SECRET);
        checkSecret("water.internal.secret", internalSecret, LEGACY_WEAK_INTERNAL, PUBLIC_INTERNAL_SECRET);
    }

    private static void checkSecret(String key, String value, String... knownPublicValues) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("[安全] 必须通过环境变量配置 " + key + "，不能为空或沿用默认占位符。");
        }
        if (value.length() < 32) {
            throw new IllegalStateException("[安全] " + key + " 长度不足 32 字符，请使用至少 256 位的强随机密钥。");
        }
        for (String known : knownPublicValues) {
            if (value.equals(known)) {
                throw new IllegalStateException("[安全] " + key + " 使用了公开默认密钥，禁止启动。请通过环境变量注入强随机密钥。");
            }
        }
    }

    /** 白名单判断（网关完整外部路径）。 */
    public static boolean isWhitelisted(String path) {
        if (path == null) return true;
        return path.equals("/api/user/user/login")
                || path.equals("/api/user/user/register")
                || path.equals("/api/user/login")
                || path.equals("/api/user/register")
                || matchesPrefix(path, "/api/auth")
                || matchesPrefix(path, "/doc.html")
                || matchesPrefix(path, "/swagger-resources")
                || matchesPrefix(path, "/v3/api-docs")
                || matchesPrefix(path, "/webjars")
                || path.equals("/favicon.ico")
                // 仅暴露健康检查；env/heapdump/metrics 等敏感端点要求登录态
                || path.equals("/actuator/health")
                || matchesPrefix(path, "/actuator/health/");
    }

    private static boolean matchesPrefix(String path, String prefix) {
        return path.equals(prefix) || path.startsWith(prefix + "/");
    }

    /** 常量时间比较，避免时序侧信道。 */
    public static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) return false;
        int diff = 0;
        for (int i = 0; i < a.length(); i++) {
            diff |= a.charAt(i) ^ b.charAt(i);
        }
        return diff == 0;
    }

    /** 验签；无效/过期返回 null。 */
    public static Claims parseJwt(String authorization, String secret) {
        if (authorization == null || authorization.isBlank() || secret == null) return null;
        String token = authorization.startsWith("Bearer ") ? authorization.substring(7) : authorization;
        if (token.isBlank()) return null;
        try {
            SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
            return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * 纯判定逻辑。
     *
     * @return 放行类 {@link Decision#ALLOW_OPTIONS}/{@link Decision#ALLOW_WHITELIST}/
     *         {@link Decision#ALLOW_INTERNAL}/{@link Decision#ALLOW_JWT}；
     *         拒绝类 {@link Decision#UNAUTHORIZED}(401) 或 {@link Decision#FORBIDDEN}(403，内部 secret 错误)。
     */
    public static Decision decide(String method, String path, String internalHeader,
                                  String authorization, String expectedInternal, String jwtSecret) {
        if ("OPTIONS".equalsIgnoreCase(method)) return Decision.ALLOW_OPTIONS;
        if (isWhitelisted(path)) return Decision.ALLOW_WHITELIST;
        if (constantTimeEquals(internalHeader, expectedInternal)) return Decision.ALLOW_INTERNAL;
        if (parseJwt(authorization, jwtSecret) != null) return Decision.ALLOW_JWT;
        return (internalHeader != null && !internalHeader.isBlank()) ? Decision.FORBIDDEN : Decision.UNAUTHORIZED;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        // 安全：先剥离客户端可伪造的内部身份头（无论是否命中白名单），
        // 下游服务只允许看到本过滤器验签后重新注入的可信值
        ServerHttpRequest sanitizedRequest = exchange.getRequest().mutate()
                .headers(h -> {
                    h.remove("X-User-Id");
                    h.remove("X-User-Name");
                    h.remove("X-Role-Key");
                })
                .build();
        exchange = exchange.mutate().request(sanitizedRequest).build();

        ServerHttpRequest request = exchange.getRequest();
        String internal = request.getHeaders().getFirst("X-Internal-Secret");
        String authorization = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        Decision decision = decide(request.getMethod().name(), request.getURI().getPath(),
                internal, authorization, internalSecret, jwtSecret);

        if (decision == Decision.ALLOW_JWT) {
            Claims claims = parseJwt(authorization, jwtSecret);
            ServerHttpRequest.Builder builder = request.mutate();
            if (claims.getSubject() != null) {
                builder.header("X-User-Id", claims.getSubject());
            }
            // username 随 JWT 签发时写入 claim，此处注入可信值供下游记录操作人
            String username = claims.get("username", String.class);
            if (username != null && !username.isBlank()) {
                builder.header("X-User-Name", username);
            }
            String roleKey = claims.get("roleKey", String.class);
            if (roleKey != null && !roleKey.isBlank()) {
                builder.header("X-Role-Key", roleKey);
            }
            exchange = exchange.mutate().request(builder.build()).build();
        }

        if (decision.ordinal() <= Decision.ALLOW_JWT.ordinal()) {
            return chain.filter(exchange);
        }
        return writeDenied(exchange, decision == Decision.FORBIDDEN ? 403 : 401,
                decision == Decision.FORBIDDEN
                        ? "内部接口需要有效的 X-Internal-Secret 或登录态"
                        : "未登录或登录已过期");
    }

    private Mono<Void> writeDenied(ServerWebExchange exchange, int code, String message) {
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("code", code);
            body.put("message", message);
            body.put("msg", message);
            body.put("data", null);
            byte[] bytes = MAPPER.writeValueAsBytes(body);
            exchange.getResponse().setStatusCode(code == 403
                    ? org.springframework.http.HttpStatus.FORBIDDEN
                    : org.springframework.http.HttpStatus.UNAUTHORIZED);
            exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
            DataBuffer buffer = exchange.getResponse().bufferFactory().wrap(bytes);
            return exchange.getResponse().writeWith(Mono.just(buffer));
        } catch (Exception e) {
            return Mono.error(e);
        }
    }

    /** 早于 InternalAuthGatewayFilter(HIGHEST_PRECEDENCE + 10)。 */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 5;
    }
}
