package com.water.supply.aspect;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import com.water.supply.entity.SysLog;
import com.water.supply.mapper.SysLogMapper;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 操作日志切面。
 * 通过 @SysLog 注解标注需要记录的操作，从 JWT Token 中解析当前登录用户信息。
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class SysLogAspect {

    private final SysLogMapper sysLogMapper;

    /** 敏感字段脱敏正则：匹配 "password":"xxx" 形式，保留键名与引号，值替换为 *** */
    private static final Pattern SENSITIVE_FIELD_PATTERN = Pattern.compile(
            "(\"(?:password|pwd|oldPassword|newPassword|secret|token|accessToken|refreshToken)\"\\s*:\\s*\")(?:[^\"]*)",
            Pattern.CASE_INSENSITIVE);

    @Pointcut("@annotation(com.water.supply.annotation.SysLog)")
    public void sysLogPointcut() {}

    @Around("sysLogPointcut()")
    public Object around(ProceedingJoinPoint pjp) throws Throwable {
        long start = System.currentTimeMillis();
        Object result = null;
        Throwable throwable = null;
        try {
            result = pjp.proceed();
            return result;
        } catch (Throwable t) {
            throwable = t;
            throw t;
        } finally {
            try {
                saveLog(pjp, throwable, System.currentTimeMillis() - start, result);
            } catch (Exception e) {
                log.error("记录操作日志失败", e);
            }
        }
    }

    private void saveLog(ProceedingJoinPoint pjp, Throwable throwable, long costTime, Object result) {
        MethodSignature signature = (MethodSignature) pjp.getSignature();
        Method method = signature.getMethod();
        com.water.supply.annotation.SysLog sysLogAnno = method.getAnnotation(com.water.supply.annotation.SysLog.class);
        if (sysLogAnno == null) return;

        SysLog sysLog = new SysLog();
        sysLog.setModule(sysLogAnno.module());
        sysLog.setOperation(sysLogAnno.operation());
        sysLog.setMethod(method.getDeclaringClass().getName() + "." + method.getName());
        sysLog.setRequestMethod(getRequestMethod());
        sysLog.setRequestUrl(getRequestUrl());
        sysLog.setRequestParams(serializeArgs(pjp.getArgs()));
        sysLog.setResponseData(serializeResult(result));
        sysLog.setIp(getIp());
        sysLog.setCostTime(costTime);
        sysLog.setStatus(throwable == null ? 1 : 0);
        if (throwable != null) {
            sysLog.setErrorMsg(StrUtil.sub(throwable.getMessage(), 0, 1000));
        }
        sysLog.setCreateTime(java.time.LocalDateTime.now());
        // 从 JWT Token 解析当前登录用户
        OperatorInfo op = extractOperatorFromJwt();
        sysLog.setOperatorId(op.userId);
        sysLog.setOperatorName(op.userName);
        sysLogMapper.insert(sysLog);
    }

    /**
     * 从 Authorization: Bearer <token> 中解析 JWT payload，
     * 提取 sub（用户ID）和 username。
     */
    private OperatorInfo extractOperatorFromJwt() {
        try {
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs == null) return OperatorInfo.anonymous();
            HttpServletRequest request = attrs.getRequest();
            String auth = request.getHeader("Authorization");
            if (StrUtil.isBlank(auth) || !auth.startsWith("Bearer ")) {
                return OperatorInfo.anonymous();
            }
            String token = auth.substring(7).trim();
            // JWT = header.payload.signature，取 payload 段解码
            String[] parts = token.split("\\.");
            if (parts.length < 2) return OperatorInfo.anonymous();
            String payload = new String(Base64.getUrlDecoder().decode(padBase64(parts[1])), StandardCharsets.UTF_8);
            // payload 是 JSON，可直接用 hutool 解析
            cn.hutool.json.JSONObject jo = JSONUtil.parseObj(payload);
            String sub = jo.getStr("sub");
            String username = jo.getStr("username");
            Long userId = null;
            if (StrUtil.isNotBlank(sub)) {
                try { userId = Long.valueOf(sub); } catch (NumberFormatException ignored) {}
            }
            if (StrUtil.isNotBlank(username)) {
                return new OperatorInfo(userId, username);
            }
            return new OperatorInfo(userId, userId != null ? "用户#" + userId : "系统");
        } catch (Exception e) {
            log.debug("解析 JWT 失败: {}", e.getMessage());
            return OperatorInfo.anonymous();
        }
    }

    private record OperatorInfo(Long userId, String userName) {
        static OperatorInfo anonymous() {
            return new OperatorInfo(null, "系统");
        }
    }

    /**
     * Base64 URL 字符串补齐 padding（"="），否则 Java 的 UrlDecoder 在无 padding 时会抛 IllegalArgumentException
     */
    private static String padBase64(String s) {
        int rem = s.length() % 4;
        if (rem == 0) return s;
        if (rem == 1) throw new IllegalArgumentException("Invalid Base64 length");
        return s + "====".substring(0, 4 - rem);
    }

    private String serializeArgs(Object[] args) {
        if (args == null || args.length == 0) return "";
        try {
            String json = JSONUtil.toJsonStr(args);
            // 脱敏密码/密钥/令牌等敏感字段，避免明文入库 t_sys_log
            return SENSITIVE_FIELD_PATTERN.matcher(json).replaceAll("$1***$2");
        } catch (Exception e) {
            return "序列化失败: " + e.getMessage();
        }
    }

    private String serializeResult(Object result) {
        if (result == null) return "";
        try {
            return JSONUtil.toJsonStr(result);
        } catch (Exception e) {
            return "";
        }
    }

    private String getRequestMethod() {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attrs != null ? attrs.getRequest().getMethod() : "";
    }

    private String getRequestUrl() {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attrs != null ? attrs.getRequest().getRequestURI() : "";
    }

    private String getIp() {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) return "";
        HttpServletRequest request = attrs.getRequest();
        String ip = request.getHeader("X-Forwarded-For");
        if (StrUtil.isBlank(ip) || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }
        return ip;
    }
}
