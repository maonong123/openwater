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
 * 维修工单实体（报警联动派单→处置→闭环）
 */
@Data
@TableName("t_repair_order")
public class RepairOrder implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final int ST_PENDING = 0;
    public static final int ST_PROCESSING = 1;
    public static final int ST_FINISHED = 2;

    public static final int TYPE_REPAIR = 1;
    public static final int TYPE_RECHECK = 2;
    public static final int TYPE_URGE = 3;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 工单号 */
    private String orderNo;

    /** 来源报警ID（可空=手工创建） */
    private Long alarmId;

    /** 类型:1故障维修 2现场复核 3催缴协办 */
    private Integer orderType;

    /** 标题 */
    private String title;

    /** 问题描述 */
    private String description;

    /** 优先级:1一般 2重要 3紧急 */
    private Integer priority;

    /** 状态:0待派单 1处理中 2已完成 */
    private Integer status;

    /** 所属公司 */
    private String companyCode;

    /** 派单人 */
    private String dispatcher;

    /** 处理人 */
    private String handler;

    /** 处理结果 */
    private String result;

    /** 派单时间 */
    private LocalDateTime dispatchTime;

    /** 完成时间 */
    private LocalDateTime finishTime;

    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    private Integer deleted;
}
