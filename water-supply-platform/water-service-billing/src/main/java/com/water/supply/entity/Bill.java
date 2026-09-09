package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.water.supply.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 账单实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_bill")
public class Bill extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 账单号 */
    private String billNo;

    /** 用户编号 */
    private String customerNo;

    /** 用户名 */
    private String customerName;

    /** 所属供水公司编码 */
    private String companyCode;

    /** 账单月份 */
    private LocalDate billMonth;

    /** 用水量 */
    private BigDecimal usageAmount;

    /** 水费 */
    private BigDecimal waterFee;

    /** 污水处理费 */
    private BigDecimal sewageFee;

    /** 附加费 */
    private BigDecimal extraFee;

    /** 应收金额 */
    private BigDecimal totalAmount;

    /** 已收金额 */
    private BigDecimal paidAmount;

    /** 账单状态: 0-未缴 1-已缴 2-逾期 3-作废 */
    private Integer status;

    /** 出账时间 */
    private LocalDateTime generateTime;
}
