package com.water.supply.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.water.supply.entity.PaymentOrder;

import java.math.BigDecimal;

/**
 * 支付服务
 */
public interface PaymentService extends IService<PaymentOrder> {

    /**
     * 创建支付单
     */
    PaymentOrder createPayment(PaymentOrder order);

    /**
     * 支付成功回调（更新状态、写 Kafka 结果）
     */
    PaymentOrder paySuccess(String paymentNo, String tradeNo);

    /**
     * 退款
     */
    PaymentOrder refund(String paymentNo, BigDecimal amount);
}
