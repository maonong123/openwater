package org.openwater.cache.lock;

import org.openwater.common.constant.RedisKeyConstants;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

/**
 * @RedisLock 注解的 AOP 切面 - 使用 Redisson 实现
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class RedisLockAspect {

    private final RedissonClient redissonClient;

    private final ExpressionParser parser = new SpelExpressionParser();
    private final DefaultParameterNameDiscoverer discoverer = new DefaultParameterNameDiscoverer();

    @Around("@annotation(redisLock)")
    public Object around(ProceedingJoinPoint pjp, RedisLock redisLock) throws Throwable {
        MethodSignature signature = (MethodSignature) pjp.getSignature();
        Method method = signature.getMethod();

        // SpEL 解析 key
        Object[] args = pjp.getArgs();
        EvaluationContext context = new StandardEvaluationContext();
        String[] paramNames = discoverer.getParameterNames(method);
        if (paramNames != null) {
            for (int i = 0; i < paramNames.length; i++) {
                context.setVariable(paramNames[i], args[i]);
            }
        }
        Expression expression = parser.parseExpression(redisLock.key());
        Object keyValue = expression.getValue(context);
        if (keyValue == null) {
            throw new BusinessException(ResultCode.FAILED, "RedisLock key 解析为 null，请检查 SpEL 表达式");
        }

        // 拼装最终锁 key
        String prefix = redisLock.prefix().isEmpty() ? method.getName() : redisLock.prefix();
        String fullKey = RedisKeyConstants.LOCK_PREFIX + prefix + ":" + keyValue;

        RLock lock = redissonClient.getLock(fullKey);
        boolean acquired;
        try {
            acquired = lock.tryLock(
                    redisLock.waitTime(),
                    redisLock.leaseTime(),
                    redisLock.timeUnit());
            if (!acquired) {
                log.warn("获取分布式锁失败: key={}, method={}", fullKey, method.getName());
                throw new BusinessException(ResultCode.TOO_MANY_REQUESTS,
                        "系统繁忙，请稍后再试（操作过于频繁）");
            }
            log.debug("获取分布式锁成功: key={}", fullKey);
            return pjp.proceed();
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
                log.debug("释放分布式锁: key={}", fullKey);
            }
        }
    }
}
