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
import java.util.concurrent.ThreadLocalRandom;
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
        // 追加 4 位随机段，降低多实例部署时进程内序列重复造成单号冲突的概率（数据库唯一约束最终兜底）
        return "PAY-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) +
                String.format("%04d", (long) (PAY_SEQ.incrementAndGet() % 10000)) +
                String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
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
        if (!StringUtils.hasText(tradeNo)) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "第三方交易号不能为空");
        }
        PaymentOrder order = this.lambdaQuery().eq(PaymentOrder::getPaymentNo, paymentNo).one();
        if (order == null) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "支付单不存在：" + paymentNo);
        }
        if (order.getPayStatus() != null && order.getPayStatus() == 2) {
            // 幂等：同一支付单的同一交易号重复回调直接返回，防止账单重复核销
            if (tradeNo.equals(order.getTradeNo())) {
                return order;
            }
            // 已成功但交易号不一致，视为异常重复/串单回调，拒绝处理
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "支付单已成功且交易号不一致：" + paymentNo);
        }
        if (order.getPayStatus() != null && order.getPayStatus() != 0 && order.getPayStatus() != 1) {
            // 3=失败、4=已退款等终态不得复活为成功
            throw new BusinessException(ResultCode.PAYMENT_FAILED,
                    "支付单当前状态不可置为成功：" + paymentNo + "，status=" + order.getPayStatus());
        }
        // 交易号唯一绑定：同一第三方交易号不能落到不同的支付单
        PaymentOrder bound = this.lambdaQuery()
                .eq(PaymentOrder::getTradeNo, tradeNo)
                .ne(PaymentOrder::getPaymentNo, paymentNo)
                .one();
        if (bound != null) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "交易号已被其他支付单占用：" + tradeNo);
        }
        // 原子抢占状态：并发回调仅一个请求能进入账单核销
        int claimed = baseMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<PaymentOrder>()
                        .eq("payment_no", paymentNo)
                        .in("pay_status", 0, 1)
                        .set("pay_status", 2)
                        .set("trade_no", tradeNo)
                        .set("pay_time", LocalDateTime.now()));
        if (claimed == 0) {
            PaymentOrder current = this.lambdaQuery().eq(PaymentOrder::getPaymentNo, paymentNo).one();
            if (current != null && current.getPayStatus() != null && current.getPayStatus() == 2
                    && tradeNo.equals(current.getTradeNo())) {
                return current;
            }
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "支付单状态已变化，请刷新后重试：" + paymentNo);
        }
        if (order.getBillNo() != null && !order.getBillNo().isBlank()) {
            BigDecimal paidAmount = order.getPayAmount() == null ? BigDecimal.ZERO : order.getPayAmount();
            // TODO 远端核销成功后若本地事务提交失败，会出现远端已核销/本地未记录的分叉；
            //  彻底解决需引入本地消息表或 TCC，当前以"远端失败即整体回滚+回调可重试"为补偿策略
            checkBilling("账单核销失败",
                    () -> billingClient.settle(order.getBillNo(), paidAmount));
        }
        log.info("支付成功: paymentNo={}, tradeNo={}", paymentNo, tradeNo);
        return this.lambdaQuery().eq(PaymentOrder::getPaymentNo, paymentNo).one();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PaymentOrder refund(String paymentNo, BigDecimal amount) {
        PaymentOrder order = this.lambdaQuery().eq(PaymentOrder::getPaymentNo, paymentNo).one();
        if (order == null) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "支付单不存在：" + paymentNo);
        }
        // 幂等：已退款单直接返回
        if (order.getPayStatus() != null && order.getPayStatus() == 4) {
            return order;
        }
        if (order.getPayStatus() == null || order.getPayStatus() != 2) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "仅已成功支付的单据可退款");
        }
        BigDecimal payAmount = order.getPayAmount() == null ? BigDecimal.ZERO : order.getPayAmount();
        BigDecimal refundAmount = amount == null ? payAmount : amount;
        if (refundAmount.compareTo(BigDecimal.ZERO) <= 0 || refundAmount.compareTo(payAmount) > 0) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "退款金额非法：必须大于0且不超过支付金额");
        }
        // 原子抢占状态：仅已支付(2)可转已退款(4)，防并发重复退款
        int claimed = baseMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<PaymentOrder>()
                        .eq("payment_no", paymentNo)
                        .eq("pay_status", 2)
                        .set("pay_status", 4));
        if (claimed == 0) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "支付单状态已变化，请刷新后重试");
        }
        if (order.getBillNo() != null && !order.getBillNo().isBlank()) {
            checkBilling("账单回滚失败",
                    () -> billingClient.rollback(order.getBillNo(), refundAmount));
        }
        log.info("退款处理: paymentNo={}, amount={}", paymentNo, refundAmount);
        return this.lambdaQuery().eq(PaymentOrder::getPaymentNo, paymentNo).one();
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