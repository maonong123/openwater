package org.openwater.system.controller;

import lombok.RequiredArgsConstructor;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.Result;
import org.openwater.system.dto.PasswordResetRequest;
import org.openwater.system.dto.UserSaveRequest;
import org.openwater.system.dto.UserUpdateRequest;
import org.openwater.system.log.OperLog;
import org.openwater.system.service.UserService;
import org.openwater.system.vo.UserVO;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户管理端点（plan §Task 7 端点表；权限码以 V2__seed t_sys_menu.perm 为唯一事实源）。
 *
 * <p>鉴权：方法级 {@code @PreAuthorize("@ss.hasPermi(...)")}（PermissionService bean "ss"；
 * admin 直通、他人按 PermsLoader 权限码）。写端点 {@code @OperLog(module="system")} 过
 * OperLogAspect 落 t_sys_oper_log。
 */
@RestController
@RequestMapping("/api/system/user")
@RequiredArgsConstructor
public class UserAdminController {

    private final UserService userService;

    @PreAuthorize("@ss.hasPermi('system:user:list')")
    @GetMapping("/page")
    public Result<PageResult<UserVO>> page(@RequestParam(name = "current", defaultValue = "1") long current,
                                           @RequestParam(name = "size", defaultValue = "10") long size,
                                           @RequestParam(name = "username", required = false) String username) {
        return Result.success(userService.page(current, size, username));
    }

    @PreAuthorize("@ss.hasPermi('system:user:create')")
    @OperLog(module = "system", action = "create-user")
    @PostMapping
    public Result<Void> create(@RequestBody UserSaveRequest req) {
        userService.create(req);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('system:user:update')")
    @OperLog(module = "system", action = "update-user")
    @PutMapping
    public Result<Void> update(@RequestBody UserUpdateRequest req) {
        userService.update(req, currentUserId());
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('system:user:delete')")
    @OperLog(module = "system", action = "delete-user")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        userService.delete(id, currentUserId());
        return Result.success();
    }

    /** 管理员重置密码（接 newPassword，R35；旧管理员流程固定值重置的 oldPassword 前置不存在）。 */
    @PreAuthorize("@ss.hasPermi('system:user:resetPassword')")
    @OperLog(module = "system", action = "reset-password")
    @PutMapping("/{id}/password")
    public Result<Void> resetPassword(@PathVariable Long id, @RequestBody PasswordResetRequest req) {
        userService.resetPassword(id, req.newPassword());
        return Result.success();
    }

    /** 读取当前登录用户 id（AuthController.profile 同款 SecurityContext 读法；JwtAuthenticationFilter 契约 principal=Long）。 */
    private static Long currentUserId() {
        return (Long) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }
}
