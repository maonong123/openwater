package org.openwater.system.log;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openwater.mq.EventPublisher;
import org.openwater.system.entity.SysOperLog;
import org.openwater.system.log.event.OperLogEvent;
import org.openwater.system.mapper.SysOperLogMapper;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * OperLogAspect 全链路单测（B1-2 oper_log best-effort 降级，I-2 债务）。
 *
 * <p>盘面口径备案：aspect 不直插 mapper（publish {@link OperLogEvent} → OperLogListener
 * @EventListener 同步 insert，plan §Task 1 块式样「sysOperLogMapper.insert」适配此结构）——
 * 测试以同步内联 {@link EventPublisher} 桥接真实 Listener + mock mapper，
 * 覆盖完整链路 aspect.around → publish → listener → insert：
 * ①mapper 成功 → verify insert 行字段；②mapper 抛 RuntimeException → 业务返回值保真、
 * 异常不传播（降级只告警）。
 *
 * <p>MP 陷阱预防（spec §9）：mapper 为 Mockito mock，insert 不触达 MP 内部——
 * 无需 TableInfoHelper.initTableInfo 纯内存先例（MeterInfoServiceImplTest 同款仅真实
 * insert 场景需要；本测试构造 SysOperLog 实体为纯 POJO 赋值）。
 */
class OperLogAspectTest {

    private final SysOperLogMapper mapper = mock(SysOperLogMapper.class);

    /** 同步事件总线替身：publish 即刻直调真实 Listener（对齐 SpringEventPublisher 同线程语义）。 */
    private final OperLogAspect aspect = new OperLogAspect(
        event -> new OperLogListener(mapper).onOperLog((OperLogEvent) event));

    @AfterEach
    void clearContext() { SecurityContextHolder.clearContext(); }

    /** 注解实例经反射取得（aspect @annotation 绑字运行时同源形态）。 */
    private static OperLog operLog() throws Exception {
        return Annotated.class.getDeclaredMethod("m", Long.class).getAnnotation(OperLog.class);
    }

    private static ProceedingJoinPoint joinPointReturning(Object result) throws Throwable {
        Method method = Annotated.class.getDeclaredMethod("m", Long.class);
        MethodSignature signature = mock(MethodSignature.class);
        when(signature.getMethod()).thenReturn(method);
        ProceedingJoinPoint pjp = mock(ProceedingJoinPoint.class);
        when(pjp.getSignature()).thenReturn(signature);
        when(pjp.getArgs()).thenReturn(new Object[]{42L}); // target 回退：首个 Long 入参
        when(pjp.proceed()).thenReturn(result);
        return pjp;
    }

    @Test
    @DisplayName("mapper 成功：verify insert 行字段（module/action/target/userId/username/success）")
    void insertSuccessVerifiesRow() throws Throwable {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(7L, "admin", null));
        when(mapper.insert(any(SysOperLog.class))).thenReturn(1);

        Object result = aspect.around(joinPointReturning("ok"), operLog());

        assertEquals("ok", result); // 业务返回值保真
        ArgumentCaptor<SysOperLog> captor = ArgumentCaptor.forClass(SysOperLog.class);
        verify(mapper).insert(captor.capture());
        SysOperLog row = captor.getValue();
        assertEquals("t", row.getModule());
        assertEquals("a", row.getAction());
        assertEquals("42", row.getTarget()); // 注解 target 空字面量 → 首个 Long 入参序列化
        assertEquals(7L, row.getUserId());
        assertEquals("admin", row.getUsername());
        assertEquals(1, row.getSuccess());
        assertNotNull(row.getCostMs());
        assertTrue(row.getCostMs() >= 0);
        assertNull(row.getIp()); // 无请求上下文（测试态）→ null
    }

    @Test
    @DisplayName("mapper 抛 RuntimeException：降级不传播，业务返回值不受污染")
    void insertFailureSwallowedNotPropagated() throws Throwable {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(7L, "admin", null));
        when(mapper.insert(any(SysOperLog.class))).thenThrow(new RuntimeException("db down"));

        Object result = aspect.around(joinPointReturning("ok"), operLog());

        assertEquals("ok", result); // 业务结果不受日志故障污染（joinPoint.proceed 不传播异常）
        verify(mapper).insert(any(SysOperLog.class)); // warn 路径无异常抛出（到达即吞）
    }

    /** 测试用被代理方法载体（@OperLog 注解实例挂载点）。 */
    static class Annotated {
        @OperLog(module = "t", action = "a")
        void m(Long id) { }
    }
}
