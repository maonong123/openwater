package org.openwater.payment.controller;

import lombok.RequiredArgsConstructor;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.Result;
import org.openwater.payment.entity.ReconcileRecord;
import org.openwater.payment.service.ReconcileService;
import org.openwater.system.log.OperLog;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 对账管理端点（2 端点=spec §5 矩阵 #12~#13；D-P3 旧 @InternalApi run 收编权限码）。
 */
@RestController
@RequestMapping("/api/payment/reconcile")
@RequiredArgsConstructor
public class ReconcileController {

    private final ReconcileService reconcileService;

    @PreAuthorize("@ss.hasPermi('reconcile:run:execute')")
    @OperLog(module = "payment", action = "reconcile-run")
    @PostMapping("/run")
    public Result<List<ReconcileRecord>> run(@RequestBody List<ReconcileRecord> records) {
        return Result.success(reconcileService.reconcileBatch(records));
    }

    @PreAuthorize("@ss.hasPermi('reconcile:record:query')")
    @GetMapping("/page")
    public Result<PageResult<ReconcileRecord>> page(@RequestParam(name = "current", defaultValue = "1") long current,
                                                    @RequestParam(name = "size", defaultValue = "10") long size,
                                                    @RequestParam(name = "status", required = false) Integer status) {
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<ReconcileRecord> p = reconcileService.lambdaQuery()
                .eq(status != null, ReconcileRecord::getStatus, status)
                .orderByDesc(ReconcileRecord::getCreateTime)
                .page(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(current, size));
        return Result.success(PageResult.of(p.getTotal(), current, size, p.getRecords()));
    }
}
