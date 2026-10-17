package org.openwater.cache.config;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.mock;

/**
 * RedisTemplate 序列化配置护栏测试：String key + Jackson JSON value（mock ConnectionFactory，不连接 Redis）。
 */
class RedisConfigTest {

    @Test
    void redisTemplateUsesStringKeyAndJsonValueSerializers() {
        RedisTemplate<String, Object> template = new RedisConfig().redisTemplate(mock(RedisConnectionFactory.class));

        assertInstanceOf(StringRedisSerializer.class, template.getKeySerializer());
        assertInstanceOf(StringRedisSerializer.class, template.getHashKeySerializer());
        assertInstanceOf(Jackson2JsonRedisSerializer.class, template.getValueSerializer());
        assertInstanceOf(Jackson2JsonRedisSerializer.class, template.getHashValueSerializer());
    }
}
