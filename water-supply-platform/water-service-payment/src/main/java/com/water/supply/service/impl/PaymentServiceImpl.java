package com.water.supply.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.water.supply.entity.PaymentOrder;
import com.water.supply.exception.BusinessException;
import com.water.supply.feign.BillingClient;
import com.water.supply.mapper.PaymentOrderMapper;
import com.water.supply.result.Result;
import com.water.supply.result.ResultCode;
import com.water.supply.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * 支付服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentServiceImpl extends ServiceImpl<PaymentOrderMapper, PaymentOrder>
        implements PaymentService {

    private static final AtomicLong PAY_SEQ = new AtomicLong(System.currentTimeMillis() % 100000);

    private final BillingClient billingClient;

    private static String nextPaymentNo() {
        return "PAY-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) +
                String.format("%04d", (long) (PAY_SEQ.incrementAndGet() % 10000));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PaymentOrder createPayment(PaymentOrder order) {
        if (order.getPayAmount() == null || order.getPayAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "支付金额必须大于0");
        }
        if (StringUtils.hasText(order.getPaymentNo())) {
            PaymentOrder existed = this.lambdaQuery()
                    .eq(PaymentOrder::getPaymentNo, order.getPaymentNo())
                    .one();
            if (existed != null) {
                return existed;
            }
        } else {
            order.setPaymentNo(nextPaymentNo());
        }
        order.setPayStatus(0);
        this.save(order);
        return order;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PaymentOrder paySuccess(String paymentNo, String tradeNo) {
        PaymentOrder order = this.lambdaQuery().eq(PaymentOrder::getPaymentNo, paymentNo).one();
        if (order == null) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "支付单不存在：" + paymentNo);
        }
        if (order.getBillNo() != null && !order.getBillNo().isBlank()) {
            BigDecimal paidAmount = order.getPayAmount() == null ? BigDecimal.ZERO : order.getPayAmount();
            checkBilling("账单核销失败",
                    () -> billingClient.settle(order.getBillNo(), paidAmount));
        }
        order.setPayStatus(2);
        order.setTradeNo(tradeNo);
        order.setPayTime(LocalDateTime.now());
        this.updateById(order);
        log.info("支付成功: paymentNo={}, tradeNo={}", paymentNo, tradeNo);
        return order;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PaymentOrder refund(String paymentNo, BigDecimal amount) {
        PaymentOrder order = this.lambdaQuery().eq(PaymentOrder::getPaymentNo, paymentNo).one();
        if (order == null) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "支付单不存在：" + paymentNo);
        }
        if (order.getPayStatus() != 2) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "仅已成功支付的单据可退款");
        }
        if (order.getBillNo() != null && !order.getBillNo().isBlank()) {
            checkBilling("账单回滚失败",
                    () -> billingClient.rollback(order.getBillNo()));
        }
        order.setPayStatus(4);
        this.updateById(order);
        log.info("退款处理: paymentNo={}, amount={}", paymentNo, amount);
        return order;
    }

    /**
     * 联动账单服务：远端成功才继续（更新支付单终态），否则抛异常触发事务回滚。
     */
    private void checkBilling(String failPrefix, Supplier<Result<?>> call) {
        try {
            Result<?> r = call.get();
            if (r != null && r.getCode() == ResultCode.SUCCESS.getCode()) {
                return;
            }
            String msg = (r != null && r.getMessage() != null && !r.getMessage().isBlank())
                    ? r.getMessage()
                    : (r != null ? r.toString() : "空响应");
            throw new BusinessException(ResultCode.PAYMENT_FAILED, failPrefix + "：" + msg);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, failPrefix + "：" + e.getMessage());
        }
    }
}