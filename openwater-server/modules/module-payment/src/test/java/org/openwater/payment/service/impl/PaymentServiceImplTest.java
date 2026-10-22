package org.openwater.payment.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.billing.service.BillingService;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.payment.entity.PaymentOrder;
import org.openwater.payment.mapper.PaymentOrderMapper;
import org.openwater.payment.outbox.PaymentOutboxService;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 支付服务单测：旧 7 测逐字带入（D-P2 适配：BillingClient→BillingService）+
 * 红线新测（R-P1 抢占/回查双路径、R-P2 退款抢占+联动）+
 * Phase ③ B3 outbox 接入回归（rememberPending/confirm 调用序、settle 失败 PENDING 幸存）。
 * 陷阱预防（spec §9）：lambdaQuery 需 entityClass 反射注入+TableInfo 列缓存。
 */
@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    @Mock BillingService billingService;
    @Mock PaymentOrderMapper mapper;
    @Mock PaymentOutboxService outboxService;
    @Spy ObjectMapper objectMapper = new ObjectMapper();
    @InjectMocks PaymentServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), PaymentOrder.class);
    }

    @BeforeEach
    void setUp() {
        // 陷阱预防（spec §9「按实际陷阱现场选用并留预防案」）：MP 3.5.7 ServiceImpl.getEntityClass()
        // 懒解析需从 baseMapper 解包真 MybatisMapperProxy，Mockito 纯 mock 必抛 MybatisPlusException；
        // lambdaQuery（paySuccess/refund）首行即触发，直注 entityClass 绕开（billing T4 同款先例）。
        ReflectionTestUtils.setField(service, "entityClass", PaymentOrder.class);
    }

    @Test
    void paySuccessIdempotentWhenAlreadyPaid() {
        PaymentOrder paid = new PaymentOrder();
        paid.setPaymentNo("P-1");
        paid.setPayStatus(2);
        paid.setTradeNo("T-1");
        paid.setBillNo("B-1");
        when(mapper.selectOne(any())).thenReturn(paid);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        PaymentOrder result = service.paySuccess("P-1", "T-1");

        assertSame(paid, result);
        verify(billingService, never()).settleBill(any(), any());
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void paySuccessRejectsRefundedOrderAndDoesNotReconcileBill() {
        PaymentOrder refunded = new PaymentOrder();
        refunded.setPaymentNo("P-refunded");
        refunded.setPayStatus(4);
        refunded.setPayAmount(BigDecimal.valueOf(100));
        refunded.setBillNo("B-1");
        when(mapper.selectOne(any())).thenReturn(refunded);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class, () -> service.paySuccess("P-refunded", "T-late"));
        verify(billingService, never()).settleBill(any(), any());
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void paySuccessRejectsFailedOrderAndDoesNotReconcileBill() {
        PaymentOrder failed = new PaymentOrder();
        failed.setPaymentNo("P-failed");
        failed.setPayStatus(3);
        failed.setPayAmount(BigDecimal.valueOf(100));
        failed.setBillNo("B-1");
        when(mapper.selectOne(any())).thenReturn(failed);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class, () -> service.paySuccess("P-failed", "T-late"));
        verify(billingService, never()).settleBill(any(), any());
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void paySuccessRejectsBlankTradeNo() {
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class, () -> service.paySuccess("P-1", " "));
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void paySuccessRejectsTradeNoAlreadyBoundToAnotherOrder() {
        PaymentOrder pending = new PaymentOrder();
        pending.setPaymentNo("P-1");
        pending.setPayStatus(0);
        pending.setPayAmount(BigDecimal.valueOf(100));
        PaymentOrder other = new PaymentOrder();
        other.setPaymentNo("P-2");
        other.setPayStatus(2);
        other.setTradeNo("T-1");
        when(mapper.selectOne(any())).thenReturn(pending, other);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class, () -> service.paySuccess("P-1", "T-1"));
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void refundRejectsAmountExceedingPayAmount() {
        PaymentOrder paid = new PaymentOrder();
        paid.setPaymentNo("P-1");
        paid.setPayStatus(2);
        paid.setPayAmount(BigDecimal.valueOf(100));
        when(mapper.selectOne(any())).thenReturn(paid);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class, () -> service.refund("P-1", BigDecimal.valueOf(150)));
        verify(billingService, never()).rollbackBill(any(), any());
    }

    @Test
    void refundIdempotentWhenAlreadyRefunded() {
        PaymentOrder refunded = new PaymentOrder();
        refunded.setPaymentNo("P-1");
        refunded.setPayStatus(4);
        refunded.setPayAmount(BigDecimal.valueOf(100));
        when(mapper.selectOne(any())).thenReturn(refunded);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        PaymentOrder result = service.refund("P-1", BigDecimal.valueOf(100));

        assertSame(refunded, result);
        verify(billingService, never()).rollbackBill(any(), any());
        verify(mapper, never()).update(any(), any());
    }

    // ==================== 红线新测（spec §8：R-P1 抢占/回查、R-P2 退款联动） ====================

    @Test
    void paySuccessClaimsAtomicallyAndSettlesBill() {
        PaymentOrder pending = new PaymentOrder();
        pending.setPaymentNo("P-1");
        pending.setPayStatus(0);
        pending.setPayAmount(BigDecimal.valueOf(100));
        pending.setBillNo("B-1");
        PaymentOrder claimed = new PaymentOrder();
        claimed.setPaymentNo("P-1");
        claimed.setPayStatus(2);
        claimed.setTradeNo("T-1");
        claimed.setPayAmount(BigDecimal.valueOf(100));
        // selectOne 序列：初查 pending / tradeNo 绑定查 null / 抢占后回查 claimed
        when(mapper.selectOne(any())).thenReturn(pending, null, claimed);
        when(mapper.update(any(), any())).thenReturn(1);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        PaymentOrder result = service.paySuccess("P-1", "T-1");

        assertEquals(2, result.getPayStatus());
        verify(billingService).settleBill(eq("B-1"), eq(BigDecimal.valueOf(100)));
        // B3 outbox 接入：rememberPending 先于远端核销、confirm 后于核销成功（调用序硬约束）
        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        InOrder order = inOrder(outboxService, billingService);
        order.verify(outboxService).rememberPending(eq("BILL_SETTLE"), eq("P-1"), payloadCaptor.capture());
        order.verify(billingService).settleBill(eq("B-1"), eq(BigDecimal.valueOf(100)));
        order.verify(outboxService).confirm("BILL_SETTLE", "P-1");
        // 载荷契约（P4-B2 三字段）：{"billNo":...,"paidAmount":...,"paymentNo":...}（保序+真 ObjectMapper→确定串）
        assertEquals("{\"billNo\":\"B-1\",\"paidAmount\":100,\"paymentNo\":\"P-1\"}", payloadCaptor.getValue());
    }

    @Test
    void paySuccessSettleFailureKeepsPendingOutboxForJobReplay() {
        // 分叉补偿前提：settle 抛异常→主事务回滚，confirm 不达（PENDING 幸存待 OutboxScanJob 重放）
        PaymentOrder pending = new PaymentOrder();
        pending.setPaymentNo("P-1");
        pending.setPayStatus(0);
        pending.setPayAmount(BigDecimal.valueOf(100));
        pending.setBillNo("B-1");
        when(mapper.selectOne(any())).thenReturn(pending, null);
        when(mapper.update(any(), any())).thenReturn(1);
        when(billingService.settleBill(eq("B-1"), any())).thenThrow(
                new BusinessException(ResultCode.BILLING_FAILED, "账单不存在：B-1"));
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class, () -> service.paySuccess("P-1", "T-1"));

        verify(outboxService).rememberPending(eq("BILL_SETTLE"), eq("P-1"), any());
        verify(outboxService, never()).confirm(any());
    }

    @Test
    void paySuccessClaimRaceReturnsRequeriedSuccess() {
        PaymentOrder pending = new PaymentOrder();
        pending.setPaymentNo("P-1");
        pending.setPayStatus(0);
        pending.setPayAmount(BigDecimal.valueOf(100));
        pending.setBillNo("B-1");
        PaymentOrder other = new PaymentOrder();
        other.setPaymentNo("P-1");
        other.setPayStatus(2);
        other.setTradeNo("T-1");
        // selectOne 序列：初查 pending / 绑定查 null / 抢占失败后回查=他人已成功同交易号 → 幂等兜底
        when(mapper.selectOne(any())).thenReturn(pending, null, other);
        when(mapper.update(any(), any())).thenReturn(0);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        PaymentOrder result = service.paySuccess("P-1", "T-1");

        assertSame(other, result);
        verify(billingService, never()).settleBill(any(), any());
    }

    @Test
    void paySuccessClaimRaceConflictingStateThrows() {
        PaymentOrder pending = new PaymentOrder();
        pending.setPaymentNo("P-1");
        pending.setPayStatus(0);
        pending.setPayAmount(BigDecimal.valueOf(100));
        PaymentOrder conflicting = new PaymentOrder();
        conflicting.setPaymentNo("P-1");
        conflicting.setPayStatus(2);
        conflicting.setTradeNo("T-OTHER");
        when(mapper.selectOne(any())).thenReturn(pending, null, conflicting);
        when(mapper.update(any(), any())).thenReturn(0);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class, () -> service.paySuccess("P-1", "T-1"));
        verify(billingService, never()).settleBill(any(), any());
    }

    @Test
    void refundClaimsAtomicallyAndRollsBackBill() {
        PaymentOrder paid = new PaymentOrder();
        paid.setPaymentNo("P-1");
        paid.setPayStatus(2);
        paid.setPayAmount(BigDecimal.valueOf(100));
        paid.setBillNo("B-1");
        PaymentOrder refunded = new PaymentOrder();
        refunded.setPaymentNo("P-1");
        refunded.setPayStatus(4);
        refunded.setPayAmount(BigDecimal.valueOf(100));
        // selectOne 序列：初查 paid / 终态回查 refunded
        when(mapper.selectOne(any())).thenReturn(paid, refunded);
        when(mapper.update(any(), any())).thenReturn(1);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        PaymentOrder result = service.refund("P-1", BigDecimal.valueOf(50));

        assertEquals(4, result.getPayStatus());
        verify(billingService).rollbackBill(eq("B-1"), eq(BigDecimal.valueOf(50)));
    }

    @Test
    void refundRejectsNonPositiveAmount() {
        PaymentOrder paid = new PaymentOrder();
        paid.setPaymentNo("P-1");
        paid.setPayStatus(2);
        paid.setPayAmount(BigDecimal.valueOf(100));
        when(mapper.selectOne(any())).thenReturn(paid);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class, () -> service.refund("P-1", BigDecimal.ZERO));
        verify(billingService, never()).rollbackBill(any(), any());
    }

    @Test
    void refundClaimRaceThrowsWhenStatusChanged() {
        // 抢占失败路径（refund claimed==0，实码无回查直抛）：1110 异常码+逐字消息，且不触发账单回滚
        PaymentOrder paid = new PaymentOrder();
        paid.setPaymentNo("P-1");
        paid.setPayStatus(2);
        paid.setPayAmount(BigDecimal.valueOf(100));
        when(mapper.selectOne(any())).thenReturn(paid);
        when(mapper.update(any(), any())).thenReturn(0);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.refund("P-1", BigDecimal.valueOf(100)));
        assertEquals(ResultCode.PAYMENT_FAILED.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("支付单状态已变化"));
        verify(billingService, never()).rollbackBill(any(), any());
    }
}
