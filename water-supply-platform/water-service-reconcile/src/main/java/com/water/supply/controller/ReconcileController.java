package com.water.supply.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.water.supply.annotation.SysLog;
import com.water.supply.entity.ReconcileRecord;
import com.water.supply.result.Result;
import com.water.supply.security.InternalApi;
import com.water.supply.service.ReconcileService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 对账业务接口
 */
@RestController
@RequestMapping("/reconcile")
@RequiredArgsConstructor
public class ReconcileController {

    private final ReconcileService reconcileService;

    @SysLog(module = "对账管理", operation = "执行对账")
    @Operation(summary = "执行对账")
    @PostMapping("/run")
    @InternalApi
    public Result<List<ReconcileRecord>> run(@RequestBody List<ReconcileRecord> records) {
        return Result.success(reconcileService.reconcileBatch(records));
    }

    @SysLog(module = "对账管理", operation = "查询对账")
    @Operation(summary = "分页查询对账记录")
    @GetMapping("/page")
    public Result<Page<ReconcileRecord>> page(@RequestParam(name = "current", defaultValue = "1") long current,
                                              @RequestParam(name = "size", defaultValue = "10") long size,
                                              @RequestParam(name = "status", required = false) Integer status) {
        return Result.success(reconcileService.lambdaQuery()
                .eq(status != null, ReconcileRecord::getStatus, status)
                .orderByDesc(ReconcileRecord::getCreateTime)
                .page(new Page<>(current, size)));
    }
}
