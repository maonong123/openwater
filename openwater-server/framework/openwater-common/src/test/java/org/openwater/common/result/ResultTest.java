package org.openwater.common.result;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResultTest {

    @Test
    void successShouldCarryDefaultSuccessCodeAndMessage() {
        Result<Void> result = Result.success();
        assertEquals(ResultCode.SUCCESS.getCode(), result.getCode());
        assertEquals(ResultCode.SUCCESS.getMessage(), result.getMessage());
        assertNull(result.getData());
        assertTrue(result.getTimestamp() > 0);
    }

    @Test
    void successWithDataShouldCarryPayload() {
        Result<String> result = Result.success("hello");
        assertEquals(200, result.getCode());
        assertEquals("hello", result.getData());
    }

    @Test
    void successWithCustomMessageShouldKeepSuccessCode() {
        Result<String> result = Result.success("自定义", "data");
        assertEquals(200, result.getCode());
        assertEquals("自定义", result.getMessage());
        assertEquals("data", result.getData());
    }

    @Test
    void failedShouldCarryDefaultFailedCodeAndMessage() {
        Result<Void> result = Result.failed();
        assertEquals(ResultCode.FAILED.getCode(), result.getCode());
        assertEquals(ResultCode.FAILED.getMessage(), result.getMessage());
        assertNull(result.getData());
    }

    @Test
    void failedWithMessageShouldKeepFailedCode() {
        Result<Void> result = Result.failed("boom");
        assertEquals(500, result.getCode());
        assertEquals("boom", result.getMessage());
    }

    @Test
    void failedWithResultCodeShouldMapCodeAndMessage() {
        Result<Void> result = Result.failed(ResultCode.UNAUTHORIZED);
        assertEquals(ResultCode.UNAUTHORIZED.getCode(), result.getCode());
        assertEquals(ResultCode.UNAUTHORIZED.getMessage(), result.getMessage());
    }

    @Test
    void failedWithResultCodeAndCustomMessageShouldOverrideMessage() {
        Result<Void> result = Result.failed(ResultCode.FORBIDDEN, "自定义拒绝");
        assertEquals(ResultCode.FORBIDDEN.getCode(), result.getCode());
        assertEquals("自定义拒绝", result.getMessage());
    }

    @Test
    void failedWithRawCodeAndMessageShouldUseRawValues() {
        Result<Void> result = Result.failed(418, "teapot");
        assertEquals(418, result.getCode());
        assertEquals("teapot", result.getMessage());
    }

    @Test
    void lombokAccessorsShouldWorkOnFullConstructor() {
        Result<String> result = new Result<>(1, "m", "d");
        assertEquals(1, result.getCode());
        assertEquals("m", result.getMessage());
        assertEquals("d", result.getData());
    }
}
