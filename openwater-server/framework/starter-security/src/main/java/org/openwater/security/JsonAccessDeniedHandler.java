package org.openwater.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.openwater.common.result.Result;
import org.openwater.common.result.ResultCode;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.io.IOException;

/**
 * 403 JSON 出口（Step 0）：@EnableMethodSecurity 授权拒绝（含 @PreAuthorize/@ss.hasPermi
 * 与 anyRequest 规则中的已认证 denial）统一返回 Result JSON。
 */
public class JsonAccessDeniedHandler implements AccessDeniedHandler {

    @Override
    public void handle(HttpServletRequest req, HttpServletResponse resp, AccessDeniedException ex)
            throws IOException {
        SecurityJson.write(resp, 403, Result.failed(ResultCode.FORBIDDEN));
    }
}
