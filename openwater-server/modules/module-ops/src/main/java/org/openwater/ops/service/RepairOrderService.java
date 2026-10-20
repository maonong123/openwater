package org.openwater.ops.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import org.openwater.ops.entity.RepairOrder;

import java.util.Map;

/**
 * 维修工单服务（报警联动派单→处置→闭环；WO- 单号；报警联动经 AlarmService，失败不阻断）
 */
public interface RepairOrderService extends IService<RepairOrder> {

    /** 分页（deleted=0 + status/orderType eq + keyword like 三列 orderNo/title/handler） */
    IPage<RepairOrder> page(long current, long size, Integer status, Integer orderType, String keyword);

    /** 创建工单（operator=SecurityContext credentials；alarmId 非空联动报警闭环，失败不阻断） */
    RepairOrder create(RepairOrder order, String operator);

    /** 派单（仅待派单可派；dispatcher 空=系统） */
    RepairOrder dispatch(Long id, String handler, String dispatcher);

    /** 完成（仅处理中可完成；result 空=已处理） */
    RepairOrder finish(Long id, String result);

    /** 统计（pending/processing/finished/todayNew） */
    Map<String, Object> stats();

    /** 时效（avgDispatchHours/avgFinishHours/within24Rate/over48Unfinished） */
    Map<String, Object> timeliness();
}
