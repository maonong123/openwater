package org.openwater.common.result;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResultJsonTest {

    @Test
    void isSuccessShouldRecognizeSuccessCode() {
        assertTrue(ResultJson.isSuccess("{\"code\":200,\"message\":\"ok\"}"));
        assertFalse(ResultJson.isSuccess("{\"code\":500,\"message\":\"err\"}"));
    }

    @Test
    void isSuccessShouldReturnFalseForBlankOrBrokenBody() {
        assertFalse(ResultJson.isSuccess(null));
        assertFalse(ResultJson.isSuccess("   "));
        assertFalse(ResultJson.isSuccess("not-json"));
        assertFalse(ResultJson.isSuccess("{}"));
    }

    @Test
    void messageShouldReadMessageField() {
        assertEquals("ok", ResultJson.message("{\"code\":200,\"message\":\"ok\"}"));
    }

    @Test
    void messageShouldFallbackToMsgField() {
        assertEquals("备用", ResultJson.message("{\"code\":500,\"msg\":\"备用\"}"));
    }

    @Test
    void messageShouldReturnBlankResponseHintForNullBody() {
        assertEquals("空响应", ResultJson.message(null));
        assertEquals("空响应", ResultJson.message("  "));
    }

    @Test
    void messageShouldReturnRawBodyWhenNoMessageField() {
        String body = "{\"foo\":\"bar\"}";
        assertEquals(body, ResultJson.message(body));
    }

    @Test
    void messageShouldTruncateLongPlainBody() {
        String body = "x".repeat(300);
        String out = ResultJson.message(body);
        assertEquals(200, out.length());
        assertEquals("x".repeat(200), out);
    }

    @Test
    void messageShouldTruncateLongJsonWithoutMessage() {
        String body = "{\"pad\":\"" + "y".repeat(250) + "\"}";
        assertEquals(200, ResultJson.message(body).length());
    }
}
