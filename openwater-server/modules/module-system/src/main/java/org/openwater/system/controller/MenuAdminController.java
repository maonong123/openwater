package org.openwater.system.controller;

import lombok.RequiredArgsConstructor;
import org.openwater.common.result.Result;
import org.openwater.system.dto.MenuSaveRequest;
import org.openwater.system.log.OperLog;
import org.openwater.system.service.MenuService;
import org.openwater.system.vo.AdminMenuTreeVO;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 菜单管理端点（plan §Task 7 端点表；树/CRUD 权限码以 V2__seed 为准）。
 * 管理树含 BUTTON（区别于 /auth/routes 前端路由树），环拒绝在 service CRUD 校验期。
 */
@RestController
@RequestMapping("/api/system/menu")
@RequiredArgsConstructor
public class MenuAdminController {

    private final MenuService menuService;

    @PreAuthorize("@ss.hasPermi('system:menu:list')")
    @GetMapping("/tree")
    public Result<List<AdminMenuTreeVO>> tree() {
        return Result.success(menuService.adminTree());
    }

    @PreAuthorize("@ss.hasPermi('system:menu:create')")
    @OperLog(module = "system", action = "create-menu")
    @PostMapping
    public Result<Void> create(@RequestBody MenuSaveRequest req) {
        menuService.create(req);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('system:menu:update')")
    @OperLog(module = "system", action = "update-menu")
    @PutMapping
    public Result<Void> update(@RequestBody MenuSaveRequest req) {
        menuService.update(req);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('system:menu:delete')")
    @OperLog(module = "system", action = "delete-menu")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        menuService.delete(id);
        return Result.success();
    }
}
