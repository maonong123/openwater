package org.openwater.payment.service;

import com.baomidou.mybatisplus.extension.service.IService;
import org.openwater.payment.entity.PaymentOrder;

import java.math.BigDecimal;

/**
 * 支付服务
 */
public interface PaymentService extends IService<PaymentOrder> {

    /**
     * 创建支付单（单号幂等：有 paymentNo 重放返回，无则生成）
     */
    PaymentOrder createPayment(PaymentOrder order);

    /**
     * 支付成功回调（更新状态、联动账单核销）——幂等：同交易号重放直接返回
     */
    PaymentOrder paySuccess(String paymentNo, String tradeNo);

    /**
     * 退款（更新状态、联动账单回滚）——幂等：已退款单直接返回
     */
    PaymentOrder refund(String paymentNo, BigDecimal amount);
}
