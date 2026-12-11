package com.water.supply.feign;

import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;

/**
 * Feign 内部调用鉴权配置。
 *
 * <p>该拦截器只作用于 Feign 发出的服务间请求，不会把密钥写入浏览器响应或前端请求。
 * {@code water.internal.secret} 必须经 {@link com.water.supply.security.SecretValidator} 启动校验，
 * 禁止缺失、空值、过短或沿用仓库中已公开的默认密钥。</p>
 */
public class FeignInternalSecretConfig {

    @Bean
    public RequestInterceptor internalSecretInterceptor(
            @Value("${water.internal.secret}") String internalSecret) {
        return requestTemplate -> requestTemplate.header("X-Internal-Secret", internalSecret);
    }
}
