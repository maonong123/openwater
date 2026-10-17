package org.openwater.cache.lock;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.concurrent.TimeUnit;

/**
 * Redis 分布式锁注解 - 基于 Redisson 实现
 * <pre>
 * 使用示例：
 * {@code
 * @RedisLock(key = "#cardNo", prefix = "iccard:consume", leaseTime = 5)
 * public IcCard consume(String cardNo, BigDecimal amount) { ... }
 * }
 * </pre>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RedisLock {

    /** SpEL 表达式，用于从方法参数中提取锁 key（如 "#cardNo"） */
    String key();

    /** 锁前缀（默认方法名首词） */
    String prefix() default "";

    /** 锁等待时间（默认 0，即不等待直接抢锁） */
    int waitTime() default 0;

    /**
     * 锁自动释放时间（默认 5 秒）。
     * 注意：显式指定 leaseTime 后 Redisson 看门狗不会自动续期，
     * 方法执行超过 leaseTime 锁将提前失效。涉及资金等长事务操作建议传 -1 启用看门狗自动续期。
     */
    int leaseTime() default 5;

    /** 时间单位（默认秒） */
    TimeUnit timeUnit() default TimeUnit.SECONDS;
}
