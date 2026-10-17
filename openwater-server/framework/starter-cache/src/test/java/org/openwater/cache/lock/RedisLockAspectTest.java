package org.openwater.cache.lock;

import org.junit.jupiter.api.Test;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * @RedisLock 切面护栏测试：不依赖真实 Redis（mock RedissonClient/RLock），经 AspectJProxyFactory 走真实代理调用。
 * SpEL key 用常量表达式，避免依赖 -parameters 编译参数（Spring 6.1 已移除字节码局变量表发现器，父 POM 未开 -parameters）。
 */
class RedisLockAspectTest {

    static class Target {
        boolean invoked = false;

        @RedisLock(key = "'abc'", prefix = "demo")
        String trade() {
            invoked = true;
            return "ok";
        }

        @RedisLock(key = "'abc'", prefix = "demo", waitTime = 2, leaseTime = 10, timeUnit = TimeUnit.MILLISECONDS)
        String tuned() {
            return "ok";
        }

        @RedisLock(key = "'x'")
        String defaultLock() {
            return "ok";
        }
    }

    static class NullKeyTarget {
        @RedisLock(key = "null")
        String trade() {
            return "ok";
        }
    }

    @Test
    void annotationDefaults() throws Exception {
        RedisLock lock = Target.class.getDeclaredMethod("defaultLock").getAnnotation(RedisLock.class);
        assertEquals("", lock.prefix());
        assertEquals(0, lock.waitTime());
        assertEquals(5, lock.leaseTime());
        assertEquals(TimeUnit.SECONDS, lock.timeUnit());
    }

    @Test
    void acquiresLockProceedsAndUnlocks() throws Exception {
        Target target = new Target();
        RLock rLock = mock(RLock.class);
        when(rLock.tryLock(anyLong(), anyLong(), eq(TimeUnit.SECONDS))).thenReturn(true);
        when(rLock.isHeldByCurrentThread()).thenReturn(true);
        RedissonClient client = mock(RedissonClient.class);
        when(client.getLock("water:lock:demo:abc")).thenReturn(rLock);

        AspectJProxyFactory factory = new AspectJProxyFactory(target);
        factory.addAspect(new RedisLockAspect(client));
        Target proxy = factory.getProxy();
        assertEquals("ok", proxy.trade(), "目标方法应正常执行并返回");

        assertTrue(target.invoked, "抢锁成功后目标方法应被执行");
        verify(client).getLock("water:lock:demo:abc");
        verify(rLock).tryLock(0L, 5L, TimeUnit.SECONDS);
        verify(rLock).unlock();
    }

    @Test
    void tunableTimesArePassedThrough() throws Exception {
        RLock rLock = mock(RLock.class);
        when(rLock.tryLock(anyLong(), anyLong(), any(TimeUnit.class))).thenReturn(true);
        when(rLock.isHeldByCurrentThread()).thenReturn(true);
        RedissonClient client = mock(RedissonClient.class);
        when(client.getLock("water:lock:demo:abc")).thenReturn(rLock);

        AspectJProxyFactory factory = new AspectJProxyFactory(new Target());
        factory.addAspect(new RedisLockAspect(client));
        Target tunedProxy = factory.getProxy();
        assertEquals("ok", tunedProxy.tuned());

        verify(rLock).tryLock(2L, 10L, TimeUnit.MILLISECONDS);
        verify(rLock).unlock();
    }

    @Test
    void lockNotAcquiredThrowsTooManyRequestsAndSkipsTarget() throws Exception {
        RLock rLock = mock(RLock.class);
        when(rLock.tryLock(anyLong(), anyLong(), eq(TimeUnit.SECONDS))).thenReturn(false);
        when(rLock.isHeldByCurrentThread()).thenReturn(false);
        RedissonClient client = mock(RedissonClient.class);
        when(client.getLock("water:lock:demo:abc")).thenReturn(rLock);

        Target target = new Target();
        AspectJProxyFactory factory = new AspectJProxyFactory(target);
        factory.addAspect(new RedisLockAspect(client));

        Target proxy = factory.getProxy();
        BusinessException ex = assertThrows(BusinessException.class, proxy::trade);
        assertEquals(ResultCode.TOO_MANY_REQUESTS.getCode(), ex.getCode());
        assertTrue(!target.invoked, "抢锁失败时目标方法不应执行");
        verify(rLock, never()).unlock();
    }

    @Test
    void nullSpelKeyThrowsFailedBeforeTryLock() throws Exception {
        RLock rLock = mock(RLock.class);
        when(rLock.isHeldByCurrentThread()).thenReturn(false);
        RedissonClient client = mock(RedissonClient.class);
        when(client.getLock("water:lock:trade:null")).thenReturn(rLock);

        AspectJProxyFactory factory = new AspectJProxyFactory(new NullKeyTarget());
        factory.addAspect(new RedisLockAspect(client));

        NullKeyTarget proxy = factory.getProxy();
        BusinessException ex = assertThrows(BusinessException.class, proxy::trade);
        assertEquals(ResultCode.FAILED.getCode(), ex.getCode());
        verify(rLock, never()).tryLock(anyLong(), anyLong(), any(TimeUnit.class));
    }
}
