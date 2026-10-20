package org.openwater.ops.job;

import org.openwater.payment.service.ReconcileService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 每日对账任务：每天凌晨 2:00 执行（旧 RestTemplate HTTP 调用改为进程内直调；
 * reconcileBatch(null) 触发 autoReconcile 自动对账，与旧 POST /reconcile/run "[]" 语义等价）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DailyReconcileJob {

    private final ReconcileService reconcileService;

    @Scheduled(cron = "0 0 2 * * ?")
    public void execute() {
        log.info("开始执行每日对账任务");
        try {
            reconcileService.reconcileBatch(null);
            log.info("每日对账任务完成");
        } catch (Exception e) {
            log.error("对账任务执行失败", e);
        }
    }
}
