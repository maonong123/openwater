package org.openwater.ops.job;

import org.openwater.ops.service.AlarmService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 报警定时扫描：每5分钟扫描一次四类业务域（手动扫描走 /api/ops/alarm/scan）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AlarmScanJob {

    private final AlarmService alarmService;

    // B1-5 周期可配：fixedDelay/initialDelay 由 openwater.jobs.alarm-scan 注入
    // （毫秒，默认 300000=原硬编码 5*60*1000；环境变量 OPENWATER_JOBS_ALARM_SCAN relaxed binding 覆盖）
    @Scheduled(fixedDelayString = "${openwater.jobs.alarm-scan:300000}", initialDelay = 60 * 1000)
    public void scan() {
        try {
            alarmService.scan();
        } catch (Exception e) {
            log.error("报警定时扫描失败", e);
        }
    }
}
