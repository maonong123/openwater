package org.openwater.asset.service;

import org.openwater.asset.dto.MeterChangeRequest;
import org.openwater.asset.dto.MeterSaveRequest;
import org.openwater.asset.dto.MeterUpdateRequest;
import org.openwater.asset.entity.MeterChange;
import org.openwater.asset.entity.MeterInfo;
import org.openwater.common.result.PageResult;

import java.util.Map;

/**
 * 表务管理服务（水表档案全生命周期；port 自旧 MeterInfoService，语义逐字；
 * 适配点=BusinessException+ResultCode / PageResult 出口（R28）/ DTO record 入参 /
 * operator 取 SecurityContext username（spec §4.2））。
 */
public interface MeterInfoService {

    /**
     * 分页查询（keyword 模糊匹配表号/客户编号/安装位置，create_time 倒序）。
     */
    PageResult<MeterInfo> page(long current, long size, String keyword, String companyCode, Integer status);

    /**
     * 新建水表档案（表号唯一校验，重复 409；新建档恒在用）。
     */
    MeterInfo saveMeter(MeterSaveRequest req);

    /**
     * 更新水表档案（id 必存 404；表号不可与其他记录冲突；可选字段 hasText 口径）。
     */
    MeterInfo updateMeter(MeterUpdateRequest req);

    /**
     * 状态流转（0在用 1停用 2故障 3已拆除 4已报废；值域外 400）。
     */
    void updateStatus(Long id, Integer status);

    /**
     * 表务动作（1换表=新表建档在用+旧表拆除 / 2维修=恢复在用 / 3拆表=报废；
     * operator 由服务端取 SecurityContext username，spec §1）。
     */
    Map<String, Object> changeMeter(MeterChangeRequest req);

    /**
     * 流转台账分页（customerNo 或 meterNo 条件口径：meterNo 匹配新/旧双表号列，spec §4.2；
     * P4-A3 PageResult 化=R-P4-2 唯一授权例外，LIMIT 20 硬截断拆除，current/size 默认 1/20）。
     */
    PageResult<MeterChange> changes(String customerNo, String meterNo, long current, long size);

    /**
     * 表务统计：总量/各状态数/故障率（fault/(inUse+fault)）。
     */
    Map<String, Object> stats();
}
