package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 表务流转记录（换表/维修/拆表留痕）
 */
@Data
@TableName("t_meter_change")
public class MeterChange implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final int TYPE_REPLACE = 1;
    public static final int TYPE_REPAIR = 2;
    public static final int TYPE_REMOVE = 3;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 原表号 */
    private String oldMeterNo;

    /** 新表号 */
    private String newMeterNo;

    /** 客户编号 */
    private String customerNo;

    /** 公司编码 */
    private String companyCode;

    /** 类型:1换表 2维修 3拆表 */
    private Integer changeType;

    /** 原因 */
    private String reason;

    /** 经办人 */
    private String operator;

    private LocalDateTime createTime;

    private Integer deleted;
}
