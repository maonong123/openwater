package com.water.supply.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Gateway 全局过滤器：
 * <ul>
 *   <li>将 {@code X-Internal-Secret} 从请求头透传到下游服务（内部调用走网关时的 Forward 场景）</li>
 *   <li>在 OPTIONS 预检响应中暴露该头，供跨域内部服务调用使用</li>
 *   <li>记录带内部密钥头的请求日志（审计用）</li>
 * </ul>
 *
 * 注意：内部服务间调用多走直连端口（8082/8086），不经过网关；
 * 此过滤器主要覆盖「经网关路由的内部调用」场景，以及提供统一的跨域头暴露。
 */
@Slf4j
@Component
public class InternalAuthGatewayFilter implements GlobalFilter, Ordered {

    public static final String INTERNAL_SECRET_HEADER = "X-Internal-Secret";

    @Value("${water.internal.secret:water-internal-secret-2026}")
    private String expectedSecret;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String secret = request.getHeaders().getFirst(INTERNAL_SECRET_HEADER);

        // 记录带内部密钥的请求（审计日志）
        if (secret != null && !secret.isBlank()) {
            log.info("[Gateway-Internal] internal call: method={}, uri={}",
                    request.getMethod(), request.getURI().getPath());
        }

        // 在 CORS 响应中暴露 X-Internal-Secret 头（内部跨域调用需要）
        if ("OPTIONS".equalsIgnoreCase(request.getMethod().name())) {
            HttpHeaders headers = exchange.getResponse().getHeaders();
            headers.add(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, INTERNAL_SECRET_HEADER);
        }

        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        // 在路由之前执行，早于大部分过滤器
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }
}
