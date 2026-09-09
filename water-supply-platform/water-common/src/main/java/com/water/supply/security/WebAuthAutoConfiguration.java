package com.water.supply.security;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 鉴权拦截器自动装配：
 * 各业务服务（meter/billing/payment/iccard/reconcile/data-center）依赖 water-common 后
 * 自动注册 {@link AuthInterceptor} 到所有 {@code /} 路径，覆盖除白名单外的所有业务接口。
 * <p>
 * user 服务独立处理（使用 SaTokenConfig + SecurityConfig），已通过 {@code @ConditionalOnMissingBean}
 * 兼容机制避免冲突。
 */
@Configuration
@RequiredArgsConstructor
public class WebAuthAutoConfiguration implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        InterceptorRegistration reg = registry.addInterceptor(authInterceptor);
        reg.addPathPatterns("/**");
        // 拦截范围：所有路径，白名单由 AuthInterceptor 内部判断
    }
}
