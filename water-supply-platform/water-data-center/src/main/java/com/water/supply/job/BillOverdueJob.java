package com.water.supply.job;

import com.water.supply.service.BillOverdueService;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 账单逾期标记任务。
 * 调度配置：在 xxl-job-admin 中新增任务，JobHandler 选择 billOverdueJobHandler，
 * Cron 表达式配置为每天凌晨 1 点执行（0 0 1 * * ?），代码中无需配置 cron。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BillOverdueJob {

    private final BillOverdueService billOverdueService;

    @XxlJob("billOverdueJobHandler")
    public void execute() {
        XxlJobHelper.log("开始执行账单逾期标记任务, 参数: {}", XxlJobHelper.getJobParam());
        try {
            int count = billOverdueService.markOverdue();
            XxlJobHelper.log("账单逾期标记任务完成, 本次标记逾期账单数: {}", count);
            XxlJobHelper.handleSuccess();
        } catch (Exception e) {
            log.error("账单逾期标记任务执行失败", e);
            XxlJobHelper.handleFail("逾期标记失败: " + e.getMessage());
        }
    }
}
