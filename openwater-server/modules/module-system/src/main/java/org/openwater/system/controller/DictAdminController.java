package org.openwater.system.controller;

import lombok.RequiredArgsConstructor;
import org.openwater.common.result.Result;
import org.openwater.system.dto.DictSaveRequest;
import org.openwater.system.log.OperLog;
import org.openwater.system.service.DictService;
import org.openwater.system.vo.DictVO;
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
 * 字典管理端点（plan §Task 7 端点表；权限码以 V2__seed 为准）。
 */
@RestController
@RequestMapping("/api/system/dict")
@RequiredArgsConstructor
public class DictAdminController {

    private final DictService dictService;

    @PreAuthorize("@ss.hasPermi('system:dict:list')")
    @GetMapping("/by-type/{type}")
    public Result<List<DictVO>> listByType(@PathVariable String type) {
        return Result.success(dictService.listByType(type));
    }

    @PreAuthorize("@ss.hasPermi('system:dict:create')")
    @OperLog(module = "system", action = "create-dict")
    @PostMapping
    public Result<Void> create(@RequestBody DictSaveRequest req) {
        dictService.create(req);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('system:dict:update')")
    @OperLog(module = "system", action = "update-dict")
    @PutMapping
    public Result<Void> update(@RequestBody DictSaveRequest req) {
        dictService.update(req);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('system:dict:delete')")
    @OperLog(module = "system", action = "delete-dict")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        dictService.delete(id);
        return Result.success();
    }
}
