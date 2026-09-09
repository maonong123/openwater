package com.water.supply.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Sa-Token 配置（已通过 sa-token-spring-boot3-starter 自动配置 Redis 存储）
 * 此处保留扩展点：可在此注册 SaInterceptor / SaTokenFilter 等全局过滤器
 */
@Configuration
@EnableScheduling
public class SaTokenConfig {

    // Sa-Token 默认从 yml 中读取 sa.token.* 配置
    // Token 存储自动使用 sa-token-redis-jackson 中的 Redis 存储实现
}