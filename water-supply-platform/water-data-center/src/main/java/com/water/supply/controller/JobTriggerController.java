package com.water.supply.controller;

import com.water.supply.annotation.SysLog;
import com.water.supply.result.Result;
import com.water.supply.service.BillOverdueService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 任务手动触发接口（便于验证，正式调度走 xxl-job）
 */
@Slf4j
@RestController
@RequestMapping("/job")
@RequiredArgsConstructor
public class JobTriggerController {

    private final BillOverdueService billOverdueService;

    @SysLog(module = "账单管理", operation = "触发逾期标记")
    @Operation(summary = "手动触发账单逾期标记")
    @PostMapping("/bill-overdue")
    public Result<String> billOverdue() {
        int count = billOverdueService.markOverdue();
        return Result.success("标记逾期账单数：" + count);
    }
}
