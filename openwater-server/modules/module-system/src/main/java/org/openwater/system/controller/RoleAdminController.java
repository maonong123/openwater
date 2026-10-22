package org.openwater.system.controller;

import lombok.RequiredArgsConstructor;
import org.openwater.common.result.Result;
import org.openwater.system.dto.RoleMenusRequest;
import org.openwater.system.dto.RoleSaveRequest;
import org.openwater.system.log.OperLog;
import org.openwater.system.service.RoleService;
import org.openwater.system.vo.RoleVO;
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
 * 角色管理端点（plan §Task 7 端点表；角色域为 new-open，权限码以 V2__seed 为准）。
 *
 * <p>申报点：PUT /role/{id}/menus 绑 system:role:update——seed 无「assign」独立 perm；
 * 授权写面语义上是角色编辑的一部分（同 UpdateRole 同权限位）。
 */
@RestController
@RequestMapping("/api/system/role")
@RequiredArgsConstructor
public class RoleAdminController {

    private final RoleService roleService;

    @PreAuthorize("@ss.hasPermi('system:role:list')")
    @GetMapping("/list")
    public Result<List<RoleVO>> list() {
        return Result.success(roleService.list());
    }

    @PreAuthorize("@ss.hasPermi('system:role:create')")
    @OperLog(module = "system", action = "create-role")
    @PostMapping
    public Result<Void> create(@RequestBody RoleSaveRequest req) {
        roleService.create(req);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('system:role:update')")
    @OperLog(module = "system", action = "update-role")
    @PutMapping
    public Result<Void> update(@RequestBody RoleSaveRequest req) {
        roleService.update(req);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('system:role:delete')")
    @OperLog(module = "system", action = "delete-role")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        roleService.delete(id);
        return Result.success();
    }

    /** 角色授权菜单（menuIds；@Transactional 两步事务在 RoleServiceImpl.assignMenus）。 */
    @PreAuthorize("@ss.hasPermi('system:role:update')")
    @OperLog(module = "system", action = "assign-menus")
    @PutMapping("/{id}/menus")
    public Result<Void> assignMenus(@PathVariable Long id, @RequestBody RoleMenusRequest req) {
        roleService.assignMenus(id, req.menuIds());
        return Result.success();
    }

    /** 角色授权回显（P4-A4：弹窗打开时回显勾选；与写端同码 system:role:update）。 */
    @PreAuthorize("@ss.hasPermi('system:role:update')")
    @GetMapping("/{id}/menus")
    public Result<List<Long>> menuIds(@PathVariable Long id) {
        return Result.success(roleService.menuIdsOf(id));
    }
}
