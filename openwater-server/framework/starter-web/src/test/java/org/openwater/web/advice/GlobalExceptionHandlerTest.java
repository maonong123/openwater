package org.openwater.web.advice;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.Result;
import org.openwater.common.result.ResultCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.http.HttpMethod;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * HTTP 分型出口单测（Step 0 裁定 D-S0-1）：
 * 协议级错误码（400/401/403/404/409/429）→ HTTP 同码；业务级（500/1xxx）→ HTTP 200 + body code
 * （旧系统前后端口径，前端只看 body code 判业务失败）；405/校验 400/未知 500 为协议面信号。
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    @DisplayName("协议级错误码 400/401/403/404/409/429 -> HTTP 同码")
    void protocolLevelCodesMapToSameHttpStatus() {
        ResponseEntity<Result<Void>> tooMany = handler.handleBusinessException(
                new BusinessException(ResultCode.TOO_MANY_REQUESTS, "锁定"));
        assertEquals(429, tooMany.getStatusCode().value());
        assertEquals(ResultCode.TOO_MANY_REQUESTS.getCode(), tooMany.getBody().getCode());

        ResponseEntity<Result<Void>> unauthorized = handler.handleBusinessException(
                new BusinessException(ResultCode.UNAUTHORIZED));
        assertEquals(401, unauthorized.getStatusCode().value());
        assertEquals(ResultCode.UNAUTHORIZED.getCode(), unauthorized.getBody().getCode());

        ResponseEntity<Result<Void>> forbidden = handler.handleBusinessException(
                new BusinessException(ResultCode.FORBIDDEN));
        assertEquals(403, forbidden.getStatusCode().value());
        assertEquals(ResultCode.FORBIDDEN.getCode(), forbidden.getBody().getCode());

        ResponseEntity<Result<Void>> validateFailed = handler.handleBusinessException(
                new BusinessException(ResultCode.VALIDATE_FAILED, "x"));
        assertEquals(400, validateFailed.getStatusCode().value());
        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), validateFailed.getBody().getCode());

        ResponseEntity<Result<Void>> notFound = handler.handleBusinessException(
                new BusinessException(ResultCode.NOT_FOUND, "x"));
        assertEquals(404, notFound.getStatusCode().value());
        assertEquals(ResultCode.NOT_FOUND.getCode(), notFound.getBody().getCode());

        ResponseEntity<Result<Void>> alreadyExists = handler.handleBusinessException(
                new BusinessException(ResultCode.DATA_ALREADY_EXISTS, "x"));
        assertEquals(409, alreadyExists.getStatusCode().value());
        assertEquals(ResultCode.DATA_ALREADY_EXISTS.getCode(), alreadyExists.getBody().getCode());
    }

    @Test
    @DisplayName("业务级错误码(500/1xxx) -> HTTP 200 + body code 表达失败（错密统一文案仍 200）")
    void businessLevelCodesKeepHttp200() {
        ResponseEntity<Result<Void>> resp = handler.handleBusinessException(
                new BusinessException(ResultCode.FAILED, "用户名或密码错误"));
        assertEquals(200, resp.getStatusCode().value());
        assertEquals(ResultCode.FAILED.getCode(), resp.getBody().getCode());

        ResponseEntity<Result<Void>> biz = handler.handleBusinessException(new BusinessException("业务失败"));
        assertEquals(200, biz.getStatusCode().value());
        assertEquals(ResultCode.BIZ_ERROR.getCode(), biz.getBody().getCode());
    }

    @Test
    @DisplayName("请求方式不支持 -> HTTP 405，body code=405")
    void methodNotSupportedMapsTo405() {
        ResponseEntity<Result<Void>> resp = handler.handleMethodNotSupported(
                new HttpRequestMethodNotSupportedException("DELETE"));
        assertEquals(405, resp.getStatusCode().value());
        assertEquals(405, resp.getBody().getCode());
        assertEquals("请求方式不支持", resp.getBody().getMessage());
    }

    @Test
    @DisplayName("参数校验失败 -> HTTP 400 + message 取字段错误")
    void validationMapsTo400() {
        BeanPropertyBindingResult br = new BeanPropertyBindingResult(new Object(), "loginRequest");
        br.addError(new FieldError("loginRequest", "username", "用户名不能为空"));
        ResponseEntity<Result<Void>> resp = handler.handleValidException(new BindException(br));
        assertEquals(400, resp.getStatusCode().value());
        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), resp.getBody().getCode());
        assertEquals("用户名不能为空", resp.getBody().getMessage());
    }

    @Test
    @DisplayName("未知异常 -> HTTP 500 + 统一吞错文案")
    void unexpectedExceptionMapsTo500() {
        ResponseEntity<Result<Void>> resp = handler.handleException(new IllegalStateException("boom"));
        assertEquals(500, resp.getStatusCode().value());
        assertEquals(ResultCode.FAILED.getCode(), resp.getBody().getCode());
        assertEquals("系统繁忙，请稍后重试", resp.getBody().getMessage());
    }

    @Test
    @DisplayName("NoResourceFoundException -> HTTP 404 + body code=404（B1-6 关停形态收口：D-O8 偏离 500→404）")
    void noResourceFoundMapsTo404() {
        // 备案（B1-6）：模块关停（openwater.modules.{ops,report}.enabled=false）后端点无 handler
        // 落静态资源兜底抛 NoResourceFoundException——原被 Exception 兜底吞成 HTTP 500 信封
        // （Step 5 Gate 备案）；现映射现行 NOT_FOUND（404 协议级，未新增枚举），
        // status 与 body code 双证，关停模块端点对客户端呈现标准 404
        ResponseEntity<Result<Void>> resp = handler.handleNoResourceFound(
                new NoResourceFoundException(HttpMethod.GET, "/api/ops/notice/latest"));
        assertEquals(404, resp.getStatusCode().value());
        assertEquals(ResultCode.NOT_FOUND.getCode(), resp.getBody().getCode());
        assertEquals(ResultCode.NOT_FOUND.getMessage(), resp.getBody().getMessage());
    }

    @Test
    @DisplayName("IllegalArgumentException -> HTTP 400 + code=400（M3 收口）")
    void illegalArgumentMapsTo400() {
        ResponseEntity<Result<Void>> resp =
                handler.handleIllegalArgument(new IllegalArgumentException("非法参数"));
        assertEquals(400, resp.getStatusCode().value());
        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), resp.getBody().getCode());
        assertEquals("非法参数", resp.getBody().getMessage());
    }

    @Test
    @DisplayName("AccessDeniedException 经 advice 原样上抛（M2：交还 security 链裁 403 JSON；同一实例直证未修改）")
    void accessDeniedRethrownUnmodified() {
        AccessDeniedException denied = new AccessDeniedException("no");
        AccessDeniedException thrown = assertThrows(AccessDeniedException.class,
                () -> handler.rethrowAccessDenied(denied));
        assertSame(denied, thrown);
    }

    @Test
    @DisplayName("校验失败无 fieldError -> 兜底 VALIDATE_FAILED 默认文案（M4）")
    void validationWithoutFieldErrorFallsBackToDefaultMessage() {
        BeanPropertyBindingResult br = new BeanPropertyBindingResult(new Object(), "req");
        ResponseEntity<Result<Void>> resp = handler.handleValidException(new BindException(br));
        assertEquals(400, resp.getStatusCode().value());
        assertEquals(ResultCode.VALIDATE_FAILED.getMessage(), resp.getBody().getMessage());
    }

    @Test
    @DisplayName("守卫（S1，升级为真守卫）：任意 ResultCode —— 4xx 协议级恒同码 / 其余恒 200，防新增枚举静默漂移")
    void protocolLevelGuardNeverDrifts() {
        for (ResultCode rc : ResultCode.values()) {
            int code = rc.getCode();
            if (code >= 400 && code < 500) {
                assertEquals(code, handler.httpStatusOf(code), rc.name() + " 应同码映射");
            } else {
                // 200/500/1xxx 业务级：HTTP 200 + body code 表达失败（D-S0-1 口径）
                assertEquals(200, handler.httpStatusOf(code), rc.name() + " 应保持 HTTP 200");
            }
        }
    }
}
