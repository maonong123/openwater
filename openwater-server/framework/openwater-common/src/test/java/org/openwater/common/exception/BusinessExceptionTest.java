package org.openwater.common.exception;

import org.junit.jupiter.api.Test;
import org.openwater.common.result.ResultCode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BusinessExceptionTest {

    @Test
    void messageOnlyShouldDefaultToBizErrorCode() {
        BusinessException ex = new BusinessException("业务出错");
        assertEquals(ResultCode.BIZ_ERROR.getCode(), ex.getCode());
        assertEquals("业务出错", ex.getMessage());
    }

    @Test
    void resultCodeShouldCarryCodeAndMessage() {
        BusinessException ex = new BusinessException(ResultCode.PAYMENT_FAILED);
        assertEquals(ResultCode.PAYMENT_FAILED.getCode(), ex.getCode());
        assertEquals(ResultCode.PAYMENT_FAILED.getMessage(), ex.getMessage());
    }

    @Test
    void resultCodeWithCustomMessageShouldOverrideMessage() {
        BusinessException ex = new BusinessException(ResultCode.UNAUTHORIZED, "自定义未登录");
        assertEquals(ResultCode.UNAUTHORIZED.getCode(), ex.getCode());
        assertEquals("自定义未登录", ex.getMessage());
    }

    @Test
    void rawCodeAndMessageShouldUseRawValues() {
        BusinessException ex = new BusinessException(7001, "自定义错误");
        assertEquals(7001, ex.getCode());
        assertEquals("自定义错误", ex.getMessage());
    }

    @Test
    void shouldBeRuntimeExceptionAndThrowableWhenThrown() {
        assertTrue(RuntimeException.class.isAssignableFrom(BusinessException.class));
        BusinessException ex = assertThrows(BusinessException.class,
                () -> {
                    throw new BusinessException(ResultCode.METER_READ_FAILED);
                });
        assertEquals(ResultCode.METER_READ_FAILED.getCode(), ex.getCode());
    }
}
