package com.water.supply.config;

import lombok.extern.slf4j.Slf4j;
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
 *   <li>记录带内部密钥头的请求日志（审计用，仅记录是否存在，不记录值）</li>
 * </ul>
 *
 * <p>注意：内部服务间调用多走直连端口（8082/8086），不经过网关；
 * 此过滤器主要覆盖「经网关路由的内部调用」场景。</p>
 *
 * <p>安全说明：{@code X-Internal-Secret} 是服务端凭据，绝不能在 CORS 响应头中暴露给浏览器。</p>
 */
@Slf4j
@Component
public class InternalAuthGatewayFilter implements GlobalFilter, Ordered {

    public static final String INTERNAL_SECRET_HEADER = "X-Internal-Secret";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String secret = request.getHeaders().getFirst(INTERNAL_SECRET_HEADER);

        // 记录带内部密钥的请求（审计日志）：只记录存在性，不回显密钥值
        if (secret != null && !secret.isBlank()) {
            log.info("[Gateway-Internal] internal call: method={}, uri={}",
                    request.getMethod(), request.getURI().getPath());
        }

        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        // 在路由之前执行，早于大部分过滤器
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }
}
