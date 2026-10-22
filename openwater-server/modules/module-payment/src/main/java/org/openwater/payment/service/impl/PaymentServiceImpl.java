package org.openwater.payment.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.openwater.billing.service.BillingService;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.payment.entity.PaymentOrder;
import org.openwater.payment.mapper.PaymentOrderMapper;
import org.openwater.payment.outbox.PaymentOutboxService;
import org.openwater.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 支付服务实现（旧源逐字 port；D-P2：Feign BillingClient→BillingService 服务层直调）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentServiceImpl extends ServiceImpl<PaymentOrderMapper, PaymentOrder>
        implements PaymentService {

    private static final AtomicLong PAY_SEQ = new AtomicLong(System.currentTimeMillis() % 100000);

    private final BillingService billingService;
    private final PaymentOutboxService outboxService;
    private final ObjectMapper objectMapper;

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
            // Phase ③ B3 outbox 方案落地（原 TODO 分叉备案收口）：远端核销调用前先以 REQUIRES_NEW
            // 独立事务写 PENDING 补偿记录——远端已核销/本地主事务提交失败回滚时该记录幸存，
            // OutboxScanJob 据此重放落账实现最终一致；载荷构建失败发生在远端调用前，无资金分叉
            outboxService.rememberPending("BILL_SETTLE", paymentNo,
                    outboxPayload(order.getBillNo(), paidAmount, paymentNo));
            checkBilling("账单核销失败",
                    () -> billingService.settleBill(order.getBillNo(), paidAmount));
            // checkBilling 成功→置 CONFIRMED：confirm 挂本主事务（REQUIRED）随落账原子提交；
            // checkBilling 抛异常→主事务回滚（confirm 一并回滚，PENDING 幸存待 job 重放）
            outboxService.confirm("BILL_SETTLE", paymentNo);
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
                    () -> billingService.rollbackBill(order.getBillNo(), refundAmount));
        }
        log.info("退款处理: paymentNo={}, amount={}", paymentNo, refundAmount);
        return this.lambdaQuery().eq(PaymentOrder::getPaymentNo, paymentNo).one();
    }

    /**
     * outbox 补偿载荷 JSON：{"billNo":...,"paidAmount":...,"paymentNo":...}
     * （LinkedHashMap 保序，三固定字段；P4-B2 payload 显式携 paymentNo——job 重放成功后
     * 据此核验支付单状态，防「远端已核销但本地支付单未达终态」静默分叉）。
     * 序列化失败即 PAYMENT_FAILED 抛出——发生在远端核销调用前，主事务整体回滚，无资金分叉。
     */
    private String outboxPayload(String billNo, BigDecimal paidAmount, String paymentNo) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("billNo", billNo);
        payload.put("paidAmount", paidAmount);
        payload.put("paymentNo", paymentNo);
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "outbox 载荷序列化失败：" + e.getMessage());
        }
    }

    /**
     * 联动账单服务：服务层失败即抛异常触发事务回滚。
     * D-P2 适配备案：旧 Feign Supplier<Result<?>>+code 检查改为直调——billingService 失败时抛
     * BusinessException（含其 message），rethrow 即保语义；其他异常 wrap PAYMENT_FAILED。
     */
    private void checkBilling(String failPrefix, Runnable call) {
        try {
            call.run();
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, failPrefix + "：" + e.getMessage());
        }
    }
}
