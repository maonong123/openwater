package org.openwater.system.log;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.openwater.system.entity.SysOperLog;
import org.openwater.system.log.event.OperLogEvent;
import org.openwater.system.mapper.SysOperLogMapper;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 操作日志监听器（plan §Task 7）：EventPublisher（SpringEventPublisher 同线程语义）
 * publish 出的 {@link OperLogEvent} 在此 @EventListener 中<b>同步</b>落 t_sys_oper_log
 * —— insert 在业务响应返回之前完成，Phase 1 无 MQ 基建也成立。
 *
 * <p>create_time 由实体 {@code @TableField(fill = FieldFill.INSERT)} + starter-data
 * MyMetaObjectHandler strictFill 填充；cost_ms/success 显式赋值（DDL 有 DEFAULT，
 * 但失败行 success=0 必须显式写，不能依赖默认 1）。message 信息无 DDL 列，不再落库
 * （见 OperLogEvent javadoc 申报）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OperLogListener {

    private final SysOperLogMapper operLogMapper;

    @EventListener
    public void onOperLog(OperLogEvent event) {
        SysOperLog row = new SysOperLog();
        row.setModule(event.module());
        row.setAction(event.action());
        row.setTarget(event.target());
        row.setUserId(event.userId());
        row.setUsername(event.username());
        row.setIp(event.ip());
        row.setCostMs(event.costMs());
        row.setSuccess(event.success());
        try {
            operLogMapper.insert(row);
        } catch (Exception e) {
            // B1-2：oper_log best-effort 降级（I-2 债务）——写失败仅告警不污染业务主流程
            log.warn("oper_log 写入失败（best-effort 降级）module={} action={}", row.getModule(), row.getAction(), e);
        }
    }
}
