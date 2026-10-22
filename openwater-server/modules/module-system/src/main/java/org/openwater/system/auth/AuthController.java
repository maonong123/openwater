package org.openwater.system.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.openwater.common.result.Result;
import org.openwater.security.JwtAuthenticationFilter;
import org.openwater.system.auth.dto.ChangePasswordRequest;
import org.openwater.system.auth.dto.LoginRequest;
import org.openwater.system.auth.dto.LoginResponse;
import org.openwater.system.log.OperLog;
import org.openwater.system.menu.MenuTreeVO;
import org.openwater.system.service.PermsLoader;
import org.openwater.web.context.CurrentUser;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 认证端点（plan §Task 6）：
 * <ul>
 *   <li>POST /api/system/auth/login —— 匿名可达（SecurityConfig 内置白名单，免得散在 yml）；</li>
 *   <li>profile/routes/perms/logout —— 均需已认证（不加入匿名白名单）；</li>
 *   <li>PUT /password —— 自助改密（Phase ④ Task 1 / P4-A1），任何认证用户改自己，
 *       不挂 @PreAuthorize（无权限码面）；写端 @OperLog(module="system") 过
 *       OperLogAspect 落 t_sys_oper_log（UserAdminController 同款纪律）。</li>
 * </ul>
 *
 * <p>响应统一 {@link Result#success}（plan 骨架写作 Result.ok，codebase 现行 API 为 success，
 * 机械对齐既有模块，Task 6 申报点）。
 */
@RestController
@RequestMapping("/api/system/auth")
@RequiredArgsConstructor
public class AuthController {

    private final LoginService loginService;
    private final PermsLoader permsLoader;

    @PostMapping("/login")
    public Result<LoginResponse> login(@RequestBody LoginRequest req, HttpServletRequest http) {
        return Result.success(loginService.login(req, http.getRemoteAddr()));
    }

    @GetMapping("/profile")
    public Result<Map<String, Object>> profile() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        Long userId = (Long) auth.getPrincipal();
        Map<String, Object> m = new HashMap<>();
        m.put("userId", userId);
        // B1-1 收敛 CurrentUser 单源（credentials "null" 字面量→「系统」为有意修正备案）
        m.put("username", CurrentUser.usernameOr("系统"));
        // authorities 为 ROLE_xxx（filter 组装），剥 ROLE_ 前缀还原角色编码（前缀常量与 filter 同源）
        m.put("roles", auth.getAuthorities().stream()
                .map(a -> a.getAuthority().substring(JwtAuthenticationFilter.ROLE_PREFIX.length())).toList());
        return Result.success(m);
    }

    @GetMapping("/routes")
    public Result<List<MenuTreeVO>> routes() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return Result.success(permsLoader.routeTreeOf((Long) auth.getPrincipal()));
    }

    @GetMapping("/perms")
    public Result<List<String>> perms() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return Result.success(permsLoader.permsOf((Long) auth.getPrincipal()));
    }

    @PostMapping("/logout")
    public Result<Void> logout(HttpServletRequest http) {
        String auth = http.getHeader("Authorization");
        if (auth != null && auth.startsWith(JwtAuthenticationFilter.BEARER)) {
            loginService.logout(auth.substring(JwtAuthenticationFilter.BEARER.length()));
        }
        SecurityContextHolder.clearContext();
        return Result.success(null);
    }

    /**
     * 自助改密（Phase ④ Task 1 / P4-A1，plan 块逐字）：任何认证用户改自己——不挂
     * @PreAuthorize（无权限码面）；userId 取 JWT principal（JwtAuthenticationFilter 组装）。
     */
    @PutMapping("/password")
    @OperLog(module = "system", action = "change-password")
    public Result<Void> changePassword(@Valid @RequestBody ChangePasswordRequest req) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        loginService.changePassword((Long) auth.getPrincipal(), req.oldPassword(), req.newPassword());
        return Result.success(null);
    }
}
