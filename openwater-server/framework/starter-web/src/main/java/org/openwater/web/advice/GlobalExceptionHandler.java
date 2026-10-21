package org.openwater.web.advice;

import lombok.extern.slf4j.Slf4j;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.Result;
import org.openwater.common.result.ResultCode;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 全局异常处理器（Phase ② Step 0 统一 HTTP 分型，裁定 D-S0-1）：
 * <ul>
 *   <li>{@code BusinessException}：协议级错误码（VALIDATE_FAILED=400 / UNAUTHORIZED=401 /
 *       FORBIDDEN=403 / NOT_FOUND=404 / DATA_ALREADY_EXISTS=409 / TOO_MANY_REQUESTS=429）
 *       同码映射 HTTP 状态；业务级错误码（FAILED=500、BIZ_ERROR 与 1xxx）维持
 *       <b>HTTP 200 + body code</b>（旧系统前后端口径，Task 15/17 实录继承）。</li>
 *   <li>校验失败 → HTTP 400；请求方式不支持 → HTTP 405（body code 同 405）；
 *       非 BusinessException 的未知异常 → HTTP 500（真系统错误信号）。</li>
 *   <li>B1-6 关停形态收口（D-O8 偏离 500→404）：模块经 @ConditionalOnProperty
 *       （openwater.modules.{ops,report}.enabled）关停后端点无 handler，请求落静态
 *       资源兜底抛 NoResourceFoundException——原先被下方 {@code Exception} 兜底吞成
 *       HTTP 500 信封（Step 5 Gate 备案），现显式映射 NOT_FOUND（404 协议级，现行
 *       枚举未新增）：关停模块端点对客户端呈现标准 404。</li>
 *   <li>无 token / 无权限的 401/403 JSON 出口在 starter-security
 *       （AuthenticationEntryPoint / AccessDeniedHandler），不经过本处理器。</li>
 * </ul>
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Result<Void>> handleBusinessException(BusinessException e) {
        int httpStatus = httpStatusOf(e.getCode());
        log.warn("业务异常: code={}, msg={}, http={}", e.getCode(), e.getMessage(), httpStatus);
        return ResponseEntity.status(HttpStatus.valueOf(httpStatus))
                .body(Result.failed(e.getCode(), e.getMessage()));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class})
    public ResponseEntity<Result<Void>> handleValidException(BindException e) {
        FieldError fieldError = e.getBindingResult().getFieldError();
        String msg = fieldError == null ? ResultCode.VALIDATE_FAILED.getMessage() : fieldError.getDefaultMessage();
        return ResponseEntity.badRequest().body(Result.failed(ResultCode.VALIDATE_FAILED, msg));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Result<Void>> handleIllegalArgument(IllegalArgumentException e) {
        log.warn("参数异常: {}", e.getMessage());
        return ResponseEntity.badRequest().body(Result.failed(ResultCode.VALIDATE_FAILED, e.getMessage()));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Result<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        log.warn("请求方式不支持: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(Result.failed(HttpStatus.METHOD_NOT_ALLOWED.value(), "请求方式不支持"));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public void rethrowAccessDenied(AccessDeniedException e) throws AccessDeniedException {
        // Task 2 quality M2：@ss.hasPermi / @PreAuthorize 拒绝抛出的 AccessDeniedException
        // 发生在方法拦截器（DispatcherServlet 内部），不走 Security 过滤链
        // ExceptionTranslationFilter——原样 rethrow 交还过滤器链 → JsonAccessDeniedHandler
        // （403 JSON）。resolver 不消费该异常（方法自身抛出）即向上传播。
        throw e;
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Result<Void>> handleNoResourceFound(NoResourceFoundException e) {
        // B1-6 关停形态收口（D-O8 偏离 500→404）：模块关停（openwater.modules.{ops,report}.enabled=false）
        // 后控制器未装配，端点请求无 handler → 静态资源兜底抛 NoResourceFoundException，
        // 原被 Exception 兜底吞成 HTTP 500 信封（Step 5 Gate 备案）；现映射
        // ResultCode.NOT_FOUND（404 协议级，现行枚举未新增），信封 body code=404。
        log.warn("资源不存在: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Result.failed(ResultCode.NOT_FOUND));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleException(Exception e) {
        log.error("系统异常", e);
        return ResponseEntity.internalServerError()
                .body(Result.failed(ResultCode.FAILED, "系统繁忙，请稍后重试"));
    }

    /**
     * 协议级错误码 → HTTP 同码；其余（FAILED=500 / BIZ_ERROR=1000 / 业务 1xxx）→ HTTP 200。
     * case 字面量来源即 ResultCode 枚举（int case 需编译期常量，方法调用不可用）。
     * 包级可见=测试守卫直测。
     */
    static int httpStatusOf(int code) {
        return switch (code) {
            // VALIDATE_FAILED, UNAUTHORIZED, FORBIDDEN, NOT_FOUND, DATA_ALREADY_EXISTS, TOO_MANY_REQUESTS
            case 400, 401, 403, 404, 409, 429 -> code;
            default -> 200;
        };
    }
}
