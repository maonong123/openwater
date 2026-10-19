package org.openwater.ops.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 巡检任务实体（管网/表井/大表核查）（业务列逐字平射旧 com.water.supply.entity.Inspection；基列五件套继承 MpBaseEntity）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_inspection")
public class Inspection extends MpBaseEntity {

    public static final int ST_PENDING = 0;
    public static final int ST_FINISHED = 1;
    public static final int ST_ABNORMAL = 2;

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
}
