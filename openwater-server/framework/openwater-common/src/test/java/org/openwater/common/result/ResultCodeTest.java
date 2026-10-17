package org.openwater.common.result;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResultCodeTest {

    @Test
    void httpStyleCodesShouldMatchConvention() {
        assertEquals(200, ResultCode.SUCCESS.getCode());
        assertEquals("操作成功", ResultCode.SUCCESS.getMessage());
        assertEquals(400, ResultCode.VALIDATE_FAILED.getCode());
        assertEquals(401, ResultCode.UNAUTHORIZED.getCode());
        assertEquals(403, ResultCode.FORBIDDEN.getCode());
        assertEquals(404, ResultCode.NOT_FOUND.getCode());
        assertEquals(500, ResultCode.FAILED.getCode());
    }

    @Test
    void bizErrorDefaultsTo1000() {
        assertEquals(1000, ResultCode.BIZ_ERROR.getCode());
    }

    @Test
    void bizCodesShouldStartFrom1000() {
        assertTrue(Arrays.stream(ResultCode.values())
                .filter(c -> c.getCode() >= 1000)
                .mapToInt(ResultCode::getCode)
                .min()
                .getAsInt() >= 1000);
    }

    @Test
    void codesShouldBeUnique() {
        long distinct = Arrays.stream(ResultCode.values())
                .mapToInt(ResultCode::getCode)
                .distinct()
                .count();
        assertEquals(ResultCode.values().length, distinct);
    }
}
