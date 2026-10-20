package org.openwater.ops.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import org.openwater.ops.entity.Alarm;

import java.util.List;
import java.util.Map;

/**
 * 统一报警服务（scan 四 collector 跨四域读：metering/billing/payment+reconcile；D-O2 单向无环）。
 */
public interface AlarmService extends IService<Alarm> {

    /**
     * 分页查询（状态升序→级别降序→创建时间倒序；联表填充处理人职位 handlerRole）。
     */
    IPage<Alarm> page(long current, long size, String alarmType, Integer level, Integer status);

    /**
     * 未处理报警统计（角标）：total + byType 四键。
     */
    Map<String, Object> unhandledStats();

    /**
     * 处理时效聚合（SQL 下推）：avgHours/within24/over48Pending/byLevel。
     */
    Map<String, Object> timeliness();

    /**
     * 扫描四类业务域生成报警（uk_type_biz 类型内防重双保险；返回 created 汇总）。
     */
    Map<String, Object> scan();

    /**
     * 处理报警（置已处理 + 处理人/备注/时间；404=NOT_FOUND「报警记录不存在：」）。
     */
    Alarm handle(Long id, String remark, String handler);

    /**
     * 导出全量（当前筛选，page(1,100000) 复用）。
     */
    List<Alarm> listForExport(String alarmType, Integer level, Integer status);
}
