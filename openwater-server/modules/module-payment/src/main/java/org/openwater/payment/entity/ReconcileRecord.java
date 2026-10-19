package org.openwater.payment.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 对账记录实体（业务列逐字平射旧 com.water.supply.entity.ReconcileRecord；基列五件套继承 MpBaseEntity）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_reconcile_record")
public class ReconcileRecord extends MpBaseEntity {

    /** 结果:0待对账 */
    public static final int STATUS_PENDING = 0;
    /** 结果:1一致 */
    public static final int STATUS_CONSISTENT = 1;
    /** 结果:2不一致 */
    public static final int STATUS_MISMATCH = 2;

    /** 对账批次号 */
    private String batchNo;

    /** 账单号 */
    private String billNo;

    /** 支付单号 */
    private String paymentNo;

    /** 用户编号 */
    private String customerNo;

    /** 所属公司编码 */
    private String companyCode;

    /** 应付金额 */
    private BigDecimal billAmount;

    /** 实付金额 */
    private BigDecimal paidAmount;

    /** 差额 */
    private BigDecimal diffAmount;

    /** 结果:0待对账 1一致 2不一致 */
    private Integer status;

    /** 对账时间 */
    private LocalDateTime reconcileTime;

    /** 差异说明 */
    private String remark;

    /** 平铺 by 列：无自动填充（spec §6，t_meter_read_record 同款） */
    private Long createBy;

    private Long updateBy;
}
