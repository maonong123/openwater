package org.openwater.billing.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 账单实体（业务列逐字平射旧 com.water.supply.entity.Bill；基列五件套继承 MpBaseEntity）。
 * 幂等自然键：uk_bill_natural(customer_no, bill_month)——重放/并发兜底见 BillingServiceImpl。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_bill")
public class Bill extends MpBaseEntity {

    /** 状态:0未缴 */
    public static final int STATUS_UNPAID = 0;
    /** 状态:1已缴 */
    public static final int STATUS_PAID = 1;
    /** 状态:2逾期 */
    public static final int STATUS_OVERDUE = 2;
    /** 状态:3作废 */
    public static final int STATUS_CANCELLED = 3;

    private String billNo;

    private String customerNo;

    private String customerName;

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

    /** 状态:0未缴 1已缴 2逾期 3作废 */
    private Integer status;

    /** 出账时间 */
    private LocalDateTime generateTime;

    /** 平铺 by 列：无自动填充（spec §6，t_meter_read_record 同款） */
    private Long createBy;

    private Long updateBy;
}
