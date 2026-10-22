package org.openwater.payment.outbox;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.service.BillingService;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.payment.entity.PaymentOrder;
import org.openwater.payment.mapper.PaymentOrderMapper;
import org.openwater.payment.outbox.mapper.PaymentOutboxMapper;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * outbox 补偿扫描 job 单测（Phase ③ B3，全 Mockito）：
 * 扫描筛选口径（getSqlSegment 断言=status/next_retry_time IS NULL OR <=/LIMIT 50，
 * MeterInfoServiceImplTest wrapper 断言同款先例）、重放成功→confirm、
 * 「已核销」幂等收口（1501+账单 status==1 双条件）、1501∧未缴清负分支→markFailed
 * （T7-R 评审 P2-3 双条件判别器另一翼收口）、他异常→markFailed+CAS affected=0 跳过。
 * 陷阱预防（spec §9）：LambdaQueryWrapper 渲染需 TableInfo——PaymentOutbox/Bill 双注册。
 */
@ExtendWith(MockitoExtension.class)
class OutboxScanJobTest {

    @Mock PaymentOutboxMapper outboxMapper;
    @Mock PaymentOutboxService outboxService;
    @Mock BillingService billingService;
    @Mock PaymentOrderMapper paymentOrderMapper;

    private OutboxScanJob job;

    @Captor ArgumentCaptor<LambdaQueryWrapper<PaymentOutbox>> scanWrapperCaptor;

    @BeforeAll
    static void initWrapperTableMeta() {
        // 渲染前置：裸 JUnit 环境无 MP 运行时，手工注入表元数据（纯内存初始化，无 DB 连接）——
        // 使 getSqlSegment() 可在测试面展开
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, PaymentOutbox.class);
        TableInfoHelper.initTableInfo(assistant, Bill.class);
        TableInfoHelper.initTableInfo(assistant, PaymentOrder.class);
    }

    @BeforeEach
    void setUp() {
        job = new OutboxScanJob(outboxMapper, outboxService, billingService, paymentOrderMapper, new ObjectMapper());
    }

    private static PaymentOutbox row(long id, String businessNo, String billNo, String paidAmount) {
        PaymentOutbox row = new PaymentOutbox();
        row.setId(id);
        row.setEventType("BILL_SETTLE");
        row.setBusinessNo(businessNo);
        row.setPayload("{\"billNo\":\"" + billNo + "\",\"paidAmount\":" + paidAmount + "}");
        row.setStatus(PaymentOutbox.STATUS_PENDING);
        return row;
    }

    @Test
    void scanQueriesDuePendingLimited50() {
        when(outboxMapper.selectList(any())).thenReturn(List.of());

        job.scan();

        verify(outboxMapper).selectList(scanWrapperCaptor.capture());
        String segment = scanWrapperCaptor.getValue().getSqlSegment();
        assertTrue(segment.contains("status"));
        assertTrue(segment.contains("next_retry_time"));
        assertTrue(segment.contains("IS NULL"));
        assertTrue(segment.contains("OR"));
        assertTrue(segment.contains("LIMIT 50"));
        assertTrue(scanWrapperCaptor.getValue().getParamNameValuePairs().containsValue(0));
        // 无到期行→零 CAS/零重放
        verify(outboxMapper, never()).update(any(), any());
        verify(billingService, never()).settleBill(any(), any());
    }

    @Test
    void replaySuccessConfirmsInOrder() {
        PaymentOutbox r = row(1L, "P-1", "B-1", "100");
        when(outboxMapper.selectList(any())).thenReturn(List.of(r));
        when(outboxMapper.update(any(), any())).thenReturn(1);
        PaymentOrder settled = new PaymentOrder();
        settled.setPaymentNo("P-1");
        settled.setPayStatus(2);
        when(paymentOrderMapper.selectOne(any())).thenReturn(settled);

        job.scan();

        InOrder order = inOrder(outboxMapper, billingService, outboxService);
        order.verify(outboxMapper).update(any(), any());
        order.verify(billingService).settleBill(eq("B-1"), eq(BigDecimal.valueOf(100)));
        order.verify(outboxService).confirm("BILL_SETTLE", "P-1");
        verify(outboxService, never()).markFailed(any(), any(), any());
    }

    @Test
    void replayAlreadySettledBillConfirmsIdempotently() {
        // 1501「账单当前状态不可核销」（账单 status=1 已缴清）→ 幂等收口：重放遇已核销=补偿达成
        PaymentOutbox r = row(1L, "P-1", "B-1", "100");
        when(outboxMapper.selectList(any())).thenReturn(List.of(r));
        when(outboxMapper.update(any(), any())).thenReturn(1);
        when(billingService.settleBill(eq("B-1"), any())).thenThrow(
                new BusinessException(ResultCode.BILLING_FAILED, "账单当前状态不可核销：B-1"));
        Bill settled = new Bill();
        settled.setBillNo("B-1");
        settled.setStatus(1);
        when(billingService.getOne(any(), anyBoolean())).thenReturn(settled);

        job.scan();

        verify(outboxService).confirm("BILL_SETTLE", "P-1");
        verify(outboxService, never()).markFailed(any(), any(), any());
    }

    @Test
    void replayUnsettledBillOn1501MarksFailedNotConfirm() {
        // 1501 ∧ 账单未缴清（getOne 返回 status=0）→ 双条件判别器负分支（T7-R 评审 P2-3）：
        // 「已核销」不成立=真失败（覆盖不存在/超额/状态已变化同族）→ markFailed 退避重扫，禁 confirm
        PaymentOutbox r = row(1L, "P-1", "B-1", "100");
        when(outboxMapper.selectList(any())).thenReturn(List.of(r));
        when(outboxMapper.update(any(), any())).thenReturn(1);
        when(billingService.settleBill(eq("B-1"), any())).thenThrow(
                new BusinessException(ResultCode.BILLING_FAILED, "账单当前状态不可核销：B-1"));
        Bill unsettled = new Bill();
        unsettled.setBillNo("B-1");
        unsettled.setStatus(0);
        when(billingService.getOne(any(), anyBoolean())).thenReturn(unsettled);

        job.scan();

        verify(outboxService, never()).confirm(any(), any());
        verify(outboxService).markFailed(eq("BILL_SETTLE"), eq("P-1"), eq("账单当前状态不可核销：B-1"));
        // markFailed 语义（status 回 0 + retry_count+1 + 退避）由 PaymentOutboxServiceImplTest
        // markFailedBackoffGrowsThenCappedAtThirtyMinutes 承接，此处只断言 job 判别器路由
        verify(outboxService, times(1)).markFailed(any(), any(), any());
    }

    @Test
    void replayFailureMarksFailedAndCasContendedSkips() {
        // 两行两路径：r1 CAS affected=0（另一实例抢占）→ 全跳过；
        // r2 CAS=1 + settle 非业务异常 → markFailed（退避交由 outboxService 落）
        PaymentOutbox contended = row(1L, "P-1", "B-1", "100");
        PaymentOutbox failing = row(2L, "P-2", "B-2", "60");
        when(outboxMapper.selectList(any())).thenReturn(List.of(contended, failing));
        when(outboxMapper.update(any(), any())).thenReturn(0, 1);
        when(billingService.settleBill(eq("B-2"), any())).thenThrow(new RuntimeException("connection reset"));

        job.scan();

        // r1 跳过：只 CAS 一次抢占尝试，不 settle 不 confirm 不 markFailed
        verify(outboxMapper, times(2)).update(any(), any());
        verify(billingService, times(1)).settleBill(eq("B-2"), eq(BigDecimal.valueOf(60)));
        verify(outboxService, never()).confirm(any(), any());
        verify(outboxService).markFailed("BILL_SETTLE", "P-2", "connection reset");
        verify(outboxService, times(1)).markFailed(any(), any(), any());
    }
}
