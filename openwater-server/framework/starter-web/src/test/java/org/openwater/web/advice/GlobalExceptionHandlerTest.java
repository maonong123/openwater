package org.openwater.web.advice;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.Result;
import org.openwater.common.result.ResultCode;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
        assertEquals(429, handler.handleBusinessException(
                new BusinessException(ResultCode.TOO_MANY_REQUESTS, "锁定")).getStatusCode().value());
        assertEquals(401, handler.handleBusinessException(
                new BusinessException(ResultCode.UNAUTHORIZED)).getStatusCode().value());
        assertEquals(403, handler.handleBusinessException(
                new BusinessException(ResultCode.FORBIDDEN)).getStatusCode().value());
        assertEquals(400, handler.handleBusinessException(
                new BusinessException(ResultCode.VALIDATE_FAILED, "x")).getStatusCode().value());
        assertEquals(404, handler.handleBusinessException(
                new BusinessException(ResultCode.NOT_FOUND, "x")).getStatusCode().value());
        assertEquals(409, handler.handleBusinessException(
                new BusinessException(ResultCode.DATA_ALREADY_EXISTS, "x")).getStatusCode().value());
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
}
