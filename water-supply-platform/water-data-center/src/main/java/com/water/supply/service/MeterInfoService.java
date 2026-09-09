package com.water.supply.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.water.supply.entity.MeterChange;
import com.water.supply.entity.MeterInfo;

import java.util.List;
import java.util.Map;

/**
 * 表务管理服务（水表档案全生命周期）
 */
public interface MeterInfoService extends IService<MeterInfo> {

    /**
     * 分页查询水表档案
     */
    Page<MeterInfo> page(long current, long size, String keyword, String companyCode, Integer status);

    /**
     * 新增水表（表号唯一校验）
     */
    MeterInfo saveMeter(MeterInfo meter);

    /**
     * 更新水表档案
     */
    MeterInfo updateMeter(MeterInfo meter);

    /**
     * 状态流转
     */
    void updateStatus(Long id, Integer status);

    /**
     * 表务流转：换表（旧表拆除+新表在用）/维修（修复恢复在用）/拆表（报废）
     */
    Map<String, Object> changeMeter(MeterChange change, String operator);

    /**
     * 流转记录查询（按客户或表号）
     */
    List<MeterChange> changes(String customerNo, String meterNo);

    /**
     * 表务统计：总量/各状态数/故障率
     */
    Map<String, Object> stats();
}
