package org.openwater.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonAuthEntryPointTest {

    @Test
    @DisplayName("匿名请求 -> HTTP 401 + Result JSON(code=401, message=暂未登录或token已过期)")
    void commenceWrites401ResultJson() throws Exception {
        MockHttpServletResponse resp = new MockHttpServletResponse();

        new JsonAuthEntryPoint().commence(new MockHttpServletRequest(), resp,
                new AuthenticationCredentialsNotFoundException("anonymous"));

        assertEquals(401, resp.getStatus());
        // Spring 6.1（Servlet 6.0 baseline）下 setCharacterEncoding 会把 charset 附加进 Content-Type
        // （真容器响应头同为 application/json;charset=UTF-8），此处断言 media-type 前缀即 JSON 出口语义。
        assertTrue(resp.getContentType().startsWith(MediaType.APPLICATION_JSON_VALUE));
        JsonNode node = new ObjectMapper().readTree(resp.getContentAsString(StandardCharsets.UTF_8));
        assertEquals(401, node.get("code").asInt());
        assertEquals("暂未登录或token已过期", node.get("message").asText());
    }
}
