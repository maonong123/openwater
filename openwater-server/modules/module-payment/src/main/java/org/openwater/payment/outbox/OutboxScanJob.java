package org.openwater.payment.outbox;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.service.BillingService;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.payment.entity.PaymentOrder;
import org.openwater.payment.mapper.PaymentOrderMapper;
import org.openwater.payment.outbox.mapper.PaymentOutboxMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 支付落账 outbox 补偿扫描 job（Phase ③ B3）。
 *
 * <p>职责：扫 PENDING 到期行 → CAS 抢占（status 0→2，多实例并发防重）→ 重放核销
 * {@code BillingService.settleBill(billNo, paidAmount)} → 成功/已核销幂等收口置 CONFIRMED、
 * 其他失败 markFailed 退避。分叉闭环：远端渠道已扣款而本地主事务回滚时，REQUIRES_NEW
 * 幸存的 PENDING 行由此 job 重放落账（spec §4 / plan §Task 7 Step 4）。
 *
 * <p>事务备案：本方法本身不加事务——逐条独立处理，单条失败不牵连整批；
 * 重放 settleBill 自带事务（REQUIRED），confirm/markFailed 各自新事务。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxScanJob {

    /** 单轮最多重放条数（与 .last("LIMIT 50") 对齐） */
    static final int BATCH_LIMIT = 50;

    private final PaymentOutboxMapper outboxMapper;
    private final PaymentOutboxService outboxService;
    private final BillingService billingService;
    private final PaymentOrderMapper paymentOrderMapper;
    private final ObjectMapper objectMapper;

    // B3 补偿扫描可配（B1-5 同款）：fixedDelay 由 openwater.jobs.outbox-scan 注入（毫秒，
    // 默认 300000；环境变量 OPENWATER_JOBS_OUTBOX_SCAN relaxed binding 覆盖）。
    // 不设 initialDelay：启动即扫一轮恰好覆盖"宕机遗留 PENDING"的冷启动补偿。
    @Scheduled(fixedDelayString = "${openwater.jobs.outbox-scan:300000}")
    public void scan() {
        try {
            List<PaymentOutbox> rows = outboxMapper.selectList(new LambdaQueryWrapper<PaymentOutbox>()
                    .eq(PaymentOutbox::getStatus, PaymentOutbox.STATUS_PENDING)
                    .and(w -> w.isNull(PaymentOutbox::getNextRetryTime)
                            .or().le(PaymentOutbox::getNextRetryTime, LocalDateTime.now()))
                    .last("LIMIT " + BATCH_LIMIT));
            for (PaymentOutbox row : rows) {
                replayOne(row);
            }
        } catch (Exception e) {
            log.error("outbox 定时扫描失败", e);
        }
    }

    /**
     * 单条重放：CAS 抢占（UPDATE SET status=2 WHERE id=? AND status=0，affected=0=其他实例
     * 已抢占→跳过）→ 解析 payload → settleBill → confirm；
     * 「已核销」判别（禁消息字符串匹配，备案）= BusinessException 码值 1501（BILLING_FAILED）
     * ∧ 实码复核账单 status==1 双条件——1501 还覆盖「不存在/超额/状态已变化」等真失败，
     * 一刀切按码确认会掩盖故障。
     * settle 成功后 confirm 自身异常：落账已提交，重放会重复核销（R-P3-9）——保持 COMPENSATING
     * + error 日志人工介入，不 markFailed 回扫。
     */
    private void replayOne(PaymentOutbox row) {
        int claimed = outboxMapper.update(null,
                new UpdateWrapper<PaymentOutbox>()
                        .eq("id", row.getId())
                        .eq("status", PaymentOutbox.STATUS_PENDING)
                        .set("status", PaymentOutbox.STATUS_COMPENSATING));
        if (claimed == 0) {
            log.info("outbox 行已被其他实例抢占，跳过：id={}, businessNo={}", row.getId(), row.getBusinessNo());
            return;
        }
        String billNo;
        BigDecimal paidAmount;
        String paymentNo;
        try {
            JsonNode payload = objectMapper.readTree(row.getPayload());
            billNo = payload.path("billNo").asText(null);
            JsonNode amount = payload.get("paidAmount");
            paidAmount = amount == null || amount.isNull() ? BigDecimal.ZERO : new BigDecimal(amount.asText());
            // P4-B2：payload 显式携 paymentNo（旧两字段 payload 缺失→回退 businessNo 同值）
            paymentNo = payload.path("paymentNo").asText(row.getBusinessNo());
        } catch (Exception e) {
            outboxService.markFailed(row.getEventType(), row.getBusinessNo(), "outbox 载荷解析失败：" + e.getMessage());
            return;
        }
        try {
            billingService.settleBill(billNo, paidAmount);
        } catch (BusinessException e) {
            if (e.getCode() == ResultCode.BILLING_FAILED.getCode() && isBillSettled(billNo)) {
                // 已核销幂等收口：重放遇已核销=补偿目标达成 → CONFIRMED
                outboxService.confirm(row.getEventType(), row.getBusinessNo());
            } else {
                outboxService.markFailed(row.getEventType(), row.getBusinessNo(), e.getMessage());
            }
            return;
        } catch (Exception e) {
            outboxService.markFailed(row.getEventType(), row.getBusinessNo(), e.getMessage());
            return;
        }
        try {
            outboxService.confirm(row.getEventType(), row.getBusinessNo());
        } catch (Exception e) {
            log.error("outbox confirm 失败（settle 已提交，保持 COMPENSATING 待人工核查）：businessNo={}",
                    row.getBusinessNo(), e);
        }
        // P4-B2 重放成功后核验支付单状态：pay_status≠2（SUCCESS）→ 仅告警不改动——
        // 支付单侧补偿归回调重试，本 job 不越权改支付状态机（spec §3 备案）
        PaymentOrder order = paymentOrderMapper.selectOne(
                new LambdaQueryWrapper<PaymentOrder>().eq(PaymentOrder::getPaymentNo, paymentNo));
        if (order == null || order.getPayStatus() == null || order.getPayStatus() != 2) {
            log.warn("outbox 重放核销成功但本地支付单未达终态（待人工核查）：paymentNo={}, payStatus={}",
                    paymentNo, order == null ? "行不存在" : order.getPayStatus());
        }
    }

    /** 已核销复核：账单存在且 status==1（已缴清）；不存在/未缴清均不算达成 */
    private boolean isBillSettled(String billNo) {
        Bill bill = billingService.getOne(
                new LambdaQueryWrapper<Bill>().eq(Bill::getBillNo, billNo), false);
        return bill != null && bill.getStatus() != null && bill.getStatus() == 1;
    }
}
