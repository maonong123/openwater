package org.openwater.system.controller;

import lombok.RequiredArgsConstructor;
import org.openwater.common.result.Result;
import org.openwater.system.dto.DeptSaveRequest;
import org.openwater.system.log.OperLog;
import org.openwater.system.service.DeptService;
import org.openwater.system.vo.DeptTreeVO;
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
 * 部门管理端点（plan §Task 7 端点表；权限码以 V2__seed 为准）。
 */
@RestController
@RequestMapping("/api/system/dept")
@RequiredArgsConstructor
public class DeptAdminController {

    private final DeptService deptService;

    @PreAuthorize("@ss.hasPermi('system:dept:list')")
    @GetMapping("/tree")
    public Result<List<DeptTreeVO>> tree() {
        return Result.success(deptService.tree());
    }

    @PreAuthorize("@ss.hasPermi('system:dept:create')")
    @OperLog(module = "system", action = "create-dept")
    @PostMapping
    public Result<Void> create(@RequestBody DeptSaveRequest req) {
        deptService.create(req);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('system:dept:update')")
    @OperLog(module = "system", action = "update-dept")
    @PutMapping
    public Result<Void> update(@RequestBody DeptSaveRequest req) {
        deptService.update(req);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('system:dept:delete')")
    @OperLog(module = "system", action = "delete-dept")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        deptService.delete(id);
        return Result.success();
    }
}
