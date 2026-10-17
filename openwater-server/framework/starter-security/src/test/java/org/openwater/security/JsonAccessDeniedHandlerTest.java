package org.openwater.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonAccessDeniedHandlerTest {

    @Test
    @DisplayName("无权限(@PreAuthorize 拒绝) -> HTTP 403 + Result JSON(code=403, message=没有相关权限)")
    void handleWrites403ResultJson() throws Exception {
        MockHttpServletResponse resp = new MockHttpServletResponse();

        new JsonAccessDeniedHandler().handle(new MockHttpServletRequest(), resp,
                new AccessDeniedException("denied"));

        assertEquals(403, resp.getStatus());
        // Spring 6.1（Servlet 6.0 baseline）下 setCharacterEncoding 会把 charset 附加进 Content-Type
        // （真容器响应头同为 application/json;charset=UTF-8），此处断言 media-type 前缀即 JSON 出口语义。
        assertTrue(resp.getContentType().startsWith(MediaType.APPLICATION_JSON_VALUE));
        JsonNode node = new ObjectMapper().readTree(resp.getContentAsString(StandardCharsets.UTF_8));
        assertEquals(403, node.get("code").asInt());
        assertEquals("没有相关权限", node.get("message").asText());
    }
}
