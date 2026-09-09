package com.water.supply.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.water.supply.entity.Alarm;

import java.util.List;
import java.util.Map;

/**
 * 统一报警服务
 */
public interface AlarmService extends IService<Alarm> {

    /**
     * 分页查询报警
     */
    Page<Alarm> page(long current, long size, String alarmType, Integer level, Integer status);

    /**
     * 扫描各业务域生成报警（已存在的 bizNo 不重复生成），返回各类型新增数量
     */
    Map<String, Integer> scan();

    /**
     * 未处理报警统计：total + 各类型数量
     */
    Map<String, Object> unhandledStats();

    /**
     * 处理时效统计：平均处理时长 / 24h 内处理率 / 超48h未处理 / 分级别平均时长
     */
    Map<String, Object> timeliness();

    /**
     * 处理报警
     */
    Alarm handle(Long id, String remark, String handler);
}
