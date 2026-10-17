package org.openwater.system.log;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.openwater.mq.EventPublisher;
import org.openwater.security.JwtAuthenticationFilter;
import org.openwater.system.log.event.OperLogEvent;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;

/**
 * 操作日志切面（port 自 water-supply-platform/water-common SysLogAspect 的骨架行为，
 * 落库列以新 t_sys_oper_log DDL 为准 —— 旧 method/requestMethod/requestUrl/params/
 * responseData/errorMsg 列不存在，不保留对应采集点）。
 *
 * <p>旧 port 行为保真口径（控制者裁定 R34 申报）：
 * <ul>
 *   <li>计时器 = System.currentTimeMillis 差值毫秒（旧同款；非 nanoTime）；</li>
 *   <li>success 判定 = throwable == null ? 1 : 0（旧 setStatus 语义：
 *       <b>业务异常（BusinessException）亦计失败</b>）；</li>
 *   <li>aspect 异常策略与旧一致：业务异常原样上抛；<b>日志发布环节吞异常</b>（finally 内
 *       try/catch + error 日志，避免日志故障拖垮业务响应）；</li>
 *   <li>当前用户 = SecurityContext（principal=Long userId / credentials=username，
 *       JwtAuthenticationFilter 契约）；旧 port 的手解 JWT Bearer 通道弃用。
 *       匿名兜底 = userId null + username "系统"（旧 OperatorInfo.anonymous 同款）。</li>
 * </ul>
 *
 * <p>ip = request.getRemoteAddr()（裁 R34：Phase 1 直连部署，无网关，不解析 XFF——
 * 旧 getIp 的 X-Forwarded-For 分支不 port，防伪造头）。
 *
 * <p>发布走 {@link EventPublisher}（Spring ApplicationEvent 同线程），
 * 由 {@link OperLogListener#onOperLog(OperLogEvent)} @EventListener 同步 insert
 * t_sys_oper_log。
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class OperLogAspect {

    /** 匿名操作兜底用户名（旧 port OperatorInfo.anonymous 语义） */
    static final String ANONYMOUS_USERNAME = "系统";

    private final EventPublisher eventPublisher;

    /** 切点经注解绑字（@annotation(operLog)），确定的注解实例直接可得（旧 getAnnotation 反射通道等价）。 */
    @Around("@annotation(operLog)")
    public Object around(ProceedingJoinPoint pjp, OperLog operLog) throws Throwable {
        long start = System.currentTimeMillis();
        Throwable thrown = null;
        try {
            return pjp.proceed();
        } catch (Throwable t) {
            thrown = t;
            throw t;
        } finally {
            try {
                publish(pjp, operLog, thrown, System.currentTimeMillis() - start);
            } catch (Exception e) {
                // 旧 port 语义：日志故障不拖垮业务响应；吞掉但保留可见性
                log.error("记录操作日志失败", e);
            }
        }
    }

    private void publish(ProceedingJoinPoint pjp, OperLog operLog,
                         Throwable thrown, long costMs) {
        if (operLog == null) return; // 与旧 saveLog 的 null 防御同构（绑字失效兜底）
        Method method = ((MethodSignature) pjp.getSignature()).getMethod();

        Long userId = null;
        String username = ANONYMOUS_USERNAME;
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Long id) {
            userId = id;
            Object credentials = auth.getCredentials();
            if (credentials != null) {
                username = credentials.toString();
            }
        }

        eventPublisher.publish(new OperLogEvent(
                operLog.module(),
                operLog.action(),
                resolveTarget(operLog.target(), pjp.getArgs()),
                userId,
                username,
                currentIp(),
                toCostMs(costMs),
                thrown == null ? 1 : 0));
    }

    /**
     * target 取值：注解字面量优先（R34）；字面量为空时回退「资源 id 或参数摘要」——
     * 取方法入参首个 Long（REST 路径 scene 即资源 id）序列化为字符串，无则 null。
     * 不做任意对象 JSON 序列化（协 t_sys_oper_log.target 列 VARCHAR(255) 注释口径）。
     */
    private String resolveTarget(String literal, Object[] args) {
        if (StringUtils.hasText(literal)) {
            return literal;
        }
        if (args != null) {
            for (Object arg : args) {
                if (arg instanceof Long id) {
                    return String.valueOf(id);
                }
            }
        }
        return null;
    }

    /**
     * 毫秒收窄 int（t_sys_oper_log.cost_ms INT）：long→int 溢出用 MAX_VALUE 兜底
     * （现实毫秒级耗时不会触达；防御性收口避免静默负值落库）。
     */
    private int toCostMs(long costMs) {
        return costMs > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) costMs;
    }

    /** 直连口径（R34）：getRemoteAddr，不解析 XFF；无请求上下文（异步/测试）返回 null。 */
    private String currentIp() {
        HttpServletRequest request = currentRequest();
        return request == null ? null : request.getRemoteAddr();
    }

    private HttpServletRequest currentRequest() {
        var attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attrs == null ? null : attrs.getRequest();
    }
}
