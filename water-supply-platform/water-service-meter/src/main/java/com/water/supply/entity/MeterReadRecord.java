package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.water.supply.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 抄表记录实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_meter_read_record")
public class MeterReadRecord extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 用户编号 */
    private String customerNo;

    /** 用户名 */
    private String customerName;

    /** 所属供水公司编码 */
    private String companyCode;

    /** 表号 */
    private String meterNo;

    /** 上次读数 */
    private BigDecimal lastRead;

    /** 本次读数 */
    private BigDecimal currentRead;

    /** 本期用量 */
    private BigDecimal usageAmount;

    /** 抄表时间 */
    private LocalDateTime readTime;

    /** 抄表状态: 0-待出账 1-已出账 2-异常 */
    private Integer status;

    /** 抄表方式: manual-人工, auto-自动, ic-IC卡 */
    private String readType;
}
