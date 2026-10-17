package org.openwater.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 安全出口 JSON 写出（Step 0）：401/403 处理器共用；Result JSON 形（code/message/data/timestamp）
 * 与 starter-web 响应体完全同构，message 单源来自 openwater-common ResultCode。
 */
final class SecurityJson {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private SecurityJson() {
    }

    static void write(HttpServletResponse resp, int httpStatus, Object body) throws IOException {
        resp.setStatus(httpStatus);
        resp.setContentType(MediaType.APPLICATION_JSON_VALUE);
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resp.getWriter().write(MAPPER.writeValueAsString(body));
    }
}
