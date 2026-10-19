package org.openwater.payment.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 支付单实体（业务列逐字平射旧 com.water.supply.entity.PaymentOrder；基列五件套继承 MpBaseEntity）。
 * 单号幂等：uk_payment_no——创建重放与回调抢占见 PaymentServiceImpl。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_payment_order")
public class PaymentOrder extends MpBaseEntity {

    /** 状态:0创建 */
    public static final int STATUS_CREATED = 0;
    /** 状态:1支付中 */
    public static final int STATUS_PAYING = 1;
    /** 状态:2成功 */
    public static final int STATUS_SUCCESS = 2;
    /** 状态:3失败 */
    public static final int STATUS_FAILED = 3;
    /** 状态:4退款 */
    public static final int STATUS_REFUNDED = 4;

    /** 支付单号 */
    private String paymentNo;

    /** 账单号 */
    private String billNo;

    /** 用户编号 */
    private String customerNo;

    /** 所属公司编码 */
    private String companyCode;

    /** 支付金额 */
    private BigDecimal payAmount;

    /** 方式:wechat微信 alipay支付宝 bank银行代扣 ic卡 counter柜台 */
    private String payChannel;

    /** 状态:0创建 1支付中 2成功 3失败 4退款 */
    private Integer payStatus;

    /** 第三方交易号 */
    private String tradeNo;

    /** 支付时间 */
    private LocalDateTime payTime;

    /** 平铺 by 列：无自动填充（spec §6，t_meter_read_record 同款） */
    private Long createBy;

    private Long updateBy;
}
