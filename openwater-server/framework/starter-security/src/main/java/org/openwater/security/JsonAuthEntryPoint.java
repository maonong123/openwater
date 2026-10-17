package org.openwater.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.openwater.common.result.Result;
import org.openwater.common.result.ResultCode;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import java.io.IOException;

/**
 * 401 JSON 出口（Step 0，Task 17 smoke 登记项兑现）：匿名请求命中授权规则时
 * 替代 Security 6 默认 Http403ForbiddenEntryPoint 空体，返回 Result JSON
 * （code/message 单源 ResultCode.UNAUTHORIZED；HTTP 面 401 语义非 403）。
 */
public class JsonAuthEntryPoint implements AuthenticationEntryPoint {

    @Override
    public void commence(HttpServletRequest req, HttpServletResponse resp, AuthenticationException ex)
            throws IOException {
        SecurityJson.write(resp, 401, Result.failed(ResultCode.UNAUTHORIZED));
    }
}
