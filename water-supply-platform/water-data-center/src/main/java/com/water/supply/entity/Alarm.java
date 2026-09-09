package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 统一报警实体
 */
@Data
@TableName("t_alarm")
public class Alarm implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final String TYPE_METER_ANOMALY = "METER_ANOMALY";
    public static final String TYPE_BILL_OVERDUE = "BILL_OVERDUE";
    public static final String TYPE_RECONCILE_DIFF = "RECONCILE_DIFF";
    public static final String TYPE_IC_LOW_BALANCE = "IC_LOW_BALANCE";

    /** 级别: 一般 */
    public static final int LEVEL_INFO = 1;
    /** 级别: 重要 */
    public static final int LEVEL_WARN = 2;
    /** 级别: 紧急 */
    public static final int LEVEL_CRITICAL = 3;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 类型:METER_ANOMALY/BILL_OVERDUE/RECONCILE_DIFF/IC_LOW_BALANCE */
    private String alarmType;

    /** 级别:1一般 2重要 3紧急 */
    private Integer level;

    /** 报警标题 */
    private String title;

    /** 报警内容 */
    private String content;

    /** 业务键（类型内去重） */
    private String bizNo;

    /** 所属公司编码 */
    private String companyCode;

    /** 状态:0未处理 1已处理 */
    private Integer status;

    /** 处理人 */
    private String handler;

    /** 处理人职位（非表字段，分页查询时联表填充） */
    @TableField(exist = false)
    private String handlerRole;

    /** 处理备注 */
    private String handleRemark;

    /** 处理时间 */
    private LocalDateTime handleTime;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableField(fill = FieldFill.INSERT)
    private Long createBy;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateBy;

    @TableField(fill = FieldFill.INSERT)
    private Integer deleted;
}
