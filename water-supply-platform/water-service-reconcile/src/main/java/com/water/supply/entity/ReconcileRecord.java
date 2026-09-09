package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.water.supply.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 对账记录实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_reconcile_record")
public class ReconcileRecord extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 对账批次号 */
    private String batchNo;

    /** 账单号 */
    private String billNo;

    /** 支付单号 */
    private String paymentNo;

    /** 用户编号 */
    private String customerNo;

    /** 所属供水公司编码 */
    private String companyCode;

    /** 应付金额 */
    private BigDecimal billAmount;

    /** 实付金额 */
    private BigDecimal paidAmount;

    /** 差额 */
    private BigDecimal diffAmount;

    /** 对账结果: 0-待对账 1-一致 2-不一致 */
    private Integer status;

    /** 对账时间 */
    private LocalDateTime reconcileTime;

    /** 差异说明 */
    private String remark;
}
