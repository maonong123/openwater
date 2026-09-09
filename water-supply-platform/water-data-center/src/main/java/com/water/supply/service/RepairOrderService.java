package com.water.supply.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.water.supply.entity.RepairOrder;

import java.util.Map;

/**
 * 维修工单服务（报警联动派单→处置→闭环）
 */
public interface RepairOrderService extends IService<RepairOrder> {

    /**
     * 分页查询
     */
    Page<RepairOrder> page(long current, long size, Integer status, Integer orderType, String keyword);

    /**
     * 创建工单；alarmId 非空时联动闭环来源报警（备注"已转工单"）
     */
    RepairOrder create(RepairOrder order, String operator);

    /**
     * 派单：指定处理人，状态转处理中
     */
    RepairOrder dispatch(Long id, String handler, String dispatcher);

    /**
     * 完成工单：填写处理结果
     */
    RepairOrder finish(Long id, String result);

    /**
     * 工单统计
     */
    Map<String, Object> stats();

    /**
     * 时效统计：平均派单时长 / 平均完成时长 / 24h 完成率 / 超48h未完成
     */
    Map<String, Object> timeliness();
}
