package org.openwater.payment.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.common.exception.BusinessException;
import org.openwater.payment.entity.PaymentOrder;
import org.openwater.payment.entity.ReconcileRecord;
import org.openwater.payment.mapper.PaymentOrderMapper;
import org.openwater.payment.mapper.ReconcileRecordMapper;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 对账服务单测（旧仓无测试，全新增；spec §8）：
 * dedupe updateById/save 双路径、diff→status、autoReconcile skip 语义。
 * 陷阱预防（spec §9）：dedupe/autoReconcile 走 lambdaQuery。
 */
@ExtendWith(MockitoExtension.class)
class ReconcileServiceImplTest {

    @Mock BillMapper billMapper;
    @Mock PaymentOrderMapper paymentOrderMapper;
    @Mock ReconcileRecordMapper mapper;
    @InjectMocks ReconcileServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), ReconcileRecord.class);
    }

    @BeforeEach
    void setUp() {
        // 陷阱预防（spec §9）：entityClass 直注（dedupe lambdaQuery/autoReconcile status=1 list）
        ReflectionTestUtils.setField(service, "entityClass", ReconcileRecord.class);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
    }

    private ReconcileRecord record(String billNo, String bill, String paid) {
        ReconcileRecord r = new ReconcileRecord();
        r.setBillNo(billNo);
        r.setCustomerNo("C-1");
        r.setCompanyCode("HQ001");
        r.setBillAmount(bill == null ? null : new BigDecimal(bill));
        r.setPaidAmount(paid == null ? null : new BigDecimal(paid));
        return r;
    }

    private Bill bill(String billNo, String total) {
        Bill b = new Bill();
        b.setBillNo(billNo);
        b.setCustomerNo("C-1");
        b.setCompanyCode("HQ001");
        b.setTotalAmount(total == null ? null : new BigDecimal(total));
        return b;
    }

    @Test
    void reconcileBatchComputesConsistentStatus() {
        when(mapper.selectOne(any())).thenReturn(null);

        List<ReconcileRecord> saved = service.reconcileBatch(List.of(record("B-1", "100", "100")));

        assertEquals(1, saved.size());
        assertEquals(0, BigDecimal.ZERO.compareTo(saved.get(0).getDiffAmount()));
        assertEquals(1, saved.get(0).getStatus());
        assertTrue(saved.get(0).getBatchNo().startsWith("BATCH-"));
        verify(mapper).insert(any(ReconcileRecord.class));
    }

    @Test
    void reconcileBatchComputesMismatchStatus() {
        when(mapper.selectOne(any())).thenReturn(null);

        List<ReconcileRecord> saved = service.reconcileBatch(List.of(record("B-1", "100", "80")));

        assertEquals(2, saved.get(0).getStatus());
        assertEquals(0, BigDecimal.valueOf(-20).compareTo(saved.get(0).getDiffAmount()));
    }

    @Test
    void reconcileBatchUpdatesExistingRecordByBillNo() {
        ReconcileRecord existed = record("B-1", "0", "0");
        existed.setId(1L);
        when(mapper.selectOne(any())).thenReturn(existed);
        when(mapper.updateById(any(ReconcileRecord.class))).thenReturn(1);

        List<ReconcileRecord> saved = service.reconcileBatch(List.of(record("B-1", "100", "100")));

        assertEquals(1L, saved.get(0).getId());
        assertEquals(1, saved.get(0).getStatus());
        verify(mapper, never()).insert(any(ReconcileRecord.class));
        verify(mapper).updateById(any(ReconcileRecord.class));
    }

    @Test
    void autoReconcileSkipsUnpaidAndAlreadyReconciledBills() {
        Bill b1 = bill("B-1", "100");
        Bill b2 = bill("B-2", "100");
        Bill b3 = bill("B-3", "100");
        when(billMapper.selectList(any())).thenReturn(List.of(b1, b2, b3));
        PaymentOrder o1 = new PaymentOrder();
        o1.setPaymentNo("P-1");
        o1.setBillNo("B-1");
        o1.setPayAmount(BigDecimal.valueOf(100));
        PaymentOrder o3 = new PaymentOrder();
        o3.setPaymentNo("P-3");
        o3.setBillNo("B-3");
        o3.setPayAmount(BigDecimal.valueOf(90));
        when(paymentOrderMapper.selectList(any())).thenReturn(List.of(o1, o3));
        // 已对平集合：B-3 已 status=1 → 跳过
        ReconcileRecord reconciled = new ReconcileRecord();
        reconciled.setBillNo("B-3");
        reconciled.setStatus(1);
        when(mapper.selectList(any())).thenReturn(List.of(reconciled));

        List<ReconcileRecord> saved = service.reconcileBatch(List.of());

        assertEquals(1, saved.size());
        assertEquals("B-1", saved.get(0).getBillNo());
        assertEquals(0, BigDecimal.valueOf(100).compareTo(saved.get(0).getBillAmount()));
        assertEquals(0, BigDecimal.valueOf(100).compareTo(saved.get(0).getPaidAmount()));
    }

    @Test
    void autoReconcileEmptyBillsReturnsEmpty() {
        when(billMapper.selectList(any())).thenReturn(List.of());

        List<ReconcileRecord> saved = service.reconcileBatch(null);

        assertTrue(saved.isEmpty());
    }
}
