package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.water.supply.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 支付单实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_payment_order")
public class PaymentOrder extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 支付单号 */
    private String paymentNo;

    /** 账单号 */
    private String billNo;

    /** 用户编号 */
    private String customerNo;

    /** 所属供水公司编码 */
    private String companyCode;

    /** 支付金额 */
    private BigDecimal payAmount;

    /** 支付方式: wechat-微信, alipay-支付宝, bank-银行代扣, ic-IC卡, counter-柜台 */
    private String payChannel;

    /** 支付状态: 0-已创建 1-支付中 2-成功 3-失败 4-已退款 */
    private Integer payStatus;

    /** 第三方交易号 */
    private String tradeNo;

    /** 支付时间 */
    private LocalDateTime payTime;
}
