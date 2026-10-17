package org.openwater.system.controller;

import lombok.RequiredArgsConstructor;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.Result;
import org.openwater.system.entity.SysLoginLog;
import org.openwater.system.entity.SysOperLog;
import org.openwater.system.service.LogQueryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 日志查询端点（plan §Task 7 端点表：/log/oper-page /log/login-page；
 * 权限 system:log:list——V2 seed 仅此一个日志 perm）。读端点不加 @OperLog
 * （plan：操作日志标注写操作端点）。
 */
@RestController
@RequestMapping("/api/system/log")
@RequiredArgsConstructor
public class LogQueryController {

    private final LogQueryService logQueryService;

    @PreAuthorize("@ss.hasPermi('system:log:list')")
    @GetMapping("/oper-page")
    public Result<PageResult<SysOperLog>> operPage(
            @RequestParam(name = "current", defaultValue = "1") long current,
            @RequestParam(name = "size", defaultValue = "10") long size,
            @RequestParam(name = "module", required = false) String module,
            @RequestParam(name = "username", required = false) String username,
            @RequestParam(name = "success", required = false) Integer success) {
        return Result.success(logQueryService.operPage(current, size, module, username, success));
    }

    @PreAuthorize("@ss.hasPermi('system:log:list')")
    @GetMapping("/login-page")
    public Result<PageResult<SysLoginLog>> loginPage(
            @RequestParam(name = "current", defaultValue = "1") long current,
            @RequestParam(name = "size", defaultValue = "10") long size,
            @RequestParam(name = "username", required = false) String username,
            @RequestParam(name = "success", required = false) Integer success) {
        return Result.success(logQueryService.loginPage(current, size, username, success));
    }
}
