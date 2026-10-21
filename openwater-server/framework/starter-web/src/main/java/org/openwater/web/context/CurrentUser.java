package org.openwater.web.context;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * SecurityContext 取值单源 util（Phase ③ B1-1）。
 *
 * <p>契约（JwtAuthenticationFilter 组装口径同源）：principal=Long userId、credentials=username。
 * 替代 asset/ops 等模块的三处复制取值；"null" 字面量与空白凭据统一回退默认（旧源 currentUsername
 * "null" 边缘已知限制，此处收口）。
 */
public final class CurrentUser {

    /** credentials "null" 字面量与空白均视为匿名（收口旧源边缘）。 */
    public static Long userId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? null : (Long) auth.getPrincipal();
    }

    public static String usernameOr(String fallback) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return fallback;
        Object cred = auth.getCredentials();
        String name = cred == null ? null : String.valueOf(cred);
        if (name == null || name.isBlank() || "null".equals(name)) return fallback;
        return name;
    }

    private CurrentUser() { }
}
