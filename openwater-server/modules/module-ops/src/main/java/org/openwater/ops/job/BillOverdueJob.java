package org.openwater.ops.job;

import org.openwater.ops.service.BillOverdueService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 账单逾期标记任务：每天凌晨 1 点执行（旧 xxl-job 调度改为 @Scheduled，cron 与旧约定一致）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BillOverdueJob {

    private final BillOverdueService billOverdueService;

    // B1-5 周期可配：cron 由 openwater.jobs.bill-overdue 注入
    // （默认 0 0 1 * * ?=原硬编码，与旧 xxl-job 约定一致；环境变量 OPENWATER_JOBS_BILL_OVERDUE 覆盖）
    @Scheduled(cron = "${openwater.jobs.bill-overdue:0 0 1 * * ?}")
    public void execute() {
        log.info("开始执行账单逾期标记任务");
        try {
            int count = billOverdueService.markOverdue();
            log.info("账单逾期标记任务完成, 本次标记逾期账单数: {}", count);
        } catch (Exception e) {
            log.error("账单逾期标记任务执行失败", e);
        }
    }
}
