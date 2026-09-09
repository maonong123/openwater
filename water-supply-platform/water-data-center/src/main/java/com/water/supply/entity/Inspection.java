package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 巡检任务实体（管网/表井/大表核查）
 */
@Data
@TableName("t_inspection")
public class Inspection implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final int ST_PENDING = 0;
    public static final int ST_FINISHED = 1;
    public static final int ST_ABNORMAL = 2;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 巡检单号 */
    private String inspectNo;

    /** 类型:1管网巡检 2表井巡检 3大表核查 */
    private Integer inspectType;

    /** 所属公司 */
    private String companyCode;

    /** 巡检人 */
    private String inspector;

    /** 计划日期 */
    private LocalDate planDate;

    /** 巡检区域/位置 */
    private String address;

    /** 状态:0待巡检 1已完成 2异常上报 */
    private Integer status;

    /** 巡检结果 */
    private String result;

    /** 异常描述 */
    private String abnormalDesc;

    /** 联动工单号（异常上报自动生成） */
    private String orderNo;

    /** 完成时间 */
    private LocalDateTime finishTime;

    private LocalDateTime createTime;

    private Integer deleted;
}
