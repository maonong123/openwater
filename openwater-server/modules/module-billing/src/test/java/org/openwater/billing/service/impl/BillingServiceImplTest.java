package org.openwater.billing.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.billing.entity.Bill;
import org.openwater.common.exception.BusinessException;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.metering.entity.WaterPriceTier;
import org.openwater.metering.mapper.WaterPriceTierMapper;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BillingServiceImplTest {
    @Mock BillMapper mapper;
    @Mock WaterPriceTierMapper waterPriceTierMapper;
    @InjectMocks BillingServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        // lambdaQuery（settleBill/rollbackBill/listForExport）SFunction 列解析需 TableInfo 列缓存（T4 metering 同款）
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Bill.class);
    }

    @BeforeEach
    void setUp() {
        // 陷阱预防（spec §9）：MP 3.5.7 ServiceImpl.getEntityClass() 懒解析需从 baseMapper 解包真
        // MybatisMapperProxy，Mockito 纯 mock 必抛 MybatisPlusException；直注 entityClass 绕开
        // （MeterReadServiceImplTest / PriceTierServiceImplTest 全仓先例）。
        ReflectionTestUtils.setField(service, "entityClass", Bill.class);
    }

    @Test
    void returnsExistingBillForSameCustomerAndBillMonth() {
        Bill existing = bill();
        when(mapper.selectOne(any())).thenReturn(existing);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        Bill result = service.generateBill(bill());

        assertSame(existing, result);
        // 备案（spec §9，javap 实证）：MP 3.5.7 BaseMapper 新增 insert(Collection<T>) 默认重载，
        // 旧款裸 any() 对 insert(T)/insert(Collection<T>) 二义编译错；typed any(Bill.class)
        // 命中 insert(T)（MeterReadServiceImplTest 同款先例）。
        verify(mapper, never()).insert(any(Bill.class));
    }

    private Bill bill() {
        Bill bill = new Bill();
        bill.setCustomerNo("C-1");
        bill.setBillMonth(LocalDate.of(2026, 1, 1));
        bill.setWaterFee(BigDecimal.valueOf(20));
        return bill;
    }

    @Test
    void settleBillAtomicallyAccumulatesAndReturnsUpdated() {
        Bill bill = bill();
        bill.setBillNo("B-1");
        bill.setPaidAmount(BigDecimal.TEN);
        bill.setTotalAmount(BigDecimal.valueOf(100));
        when(mapper.update(isNull(), any())).thenReturn(1);
        when(mapper.selectOne(any())).thenReturn(bill);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        Bill result = service.settleBill("B-1", BigDecimal.TEN);

        assertSame(bill, result);
        verify(mapper).update(isNull(), any());
    }

    @Test
    void settleBillThrowsWhenBillNotExists() {
        when(mapper.selectOne(any())).thenReturn(null);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class, () -> service.settleBill("B-nope", BigDecimal.TEN));
    }

    @Test
    void settleBillRejectsNegativeAmount() {
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
        assertThrows(BusinessException.class, () -> service.settleBill("B-1", BigDecimal.valueOf(-1)));
    }

    @Test
    void settleBillRejectsCancelledBillBeforeUpdating() {
        Bill cancelled = bill();
        cancelled.setBillNo("B-cancelled");
        cancelled.setStatus(3);
        cancelled.setPaidAmount(BigDecimal.ZERO);
        cancelled.setTotalAmount(BigDecimal.valueOf(100));
        when(mapper.selectOne(any())).thenReturn(cancelled);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class,
                () -> service.settleBill("B-cancelled", BigDecimal.TEN));
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void settleBillRejectsAmountThatWouldExceedTotal() {
        Bill bill = bill();
        bill.setBillNo("B-overpay");
        bill.setStatus(0);
        bill.setPaidAmount(BigDecimal.valueOf(80));
        bill.setTotalAmount(BigDecimal.valueOf(100));
        when(mapper.selectOne(any())).thenReturn(bill);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class,
                () -> service.settleBill("B-overpay", BigDecimal.valueOf(30)));
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void rollbackBillRejectsCancelledBillBeforeUpdating() {
        Bill cancelled = bill();
        cancelled.setBillNo("B-cancelled");
        cancelled.setStatus(3);
        cancelled.setPaidAmount(BigDecimal.valueOf(50));
        cancelled.setTotalAmount(BigDecimal.valueOf(100));
        when(mapper.selectOne(any())).thenReturn(cancelled);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class,
                () -> service.rollbackBill("B-cancelled", BigDecimal.TEN));
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void rollbackBillDecrementByRefundAmount() {
        Bill bill = bill();
        bill.setBillNo("B-1");
        bill.setPaidAmount(BigDecimal.ZERO);
        when(mapper.update(isNull(), any())).thenReturn(1);
        when(mapper.selectOne(any())).thenReturn(bill);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        Bill result = service.rollbackBill("B-1", BigDecimal.valueOf(30));

        assertSame(bill, result);
        verify(mapper).update(isNull(), any());
    }

    @Test
    void rollbackBillReturnsNullWhenNotExists() {
        when(mapper.selectOne(any())).thenReturn(null);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertNull(service.rollbackBill("B-missing", BigDecimal.valueOf(30)));
        verify(mapper, never()).update(any(), any());
    }

    // ==================== P5 语义修正（spec §2/plan §Task 2：求值序+降级规则+rows==0） ====================

    @Test
    void settleBillThrowsWhenRowsZero() {
        // 抢占失败（并发下状态已变）：BILLING_FAILED 逐字消息，且不重查（rows==0 直抛）
        Bill bill = bill();
        bill.setBillNo("B-race");
        bill.setStatus(0);
        bill.setPaidAmount(BigDecimal.ZERO);
        bill.setTotalAmount(BigDecimal.valueOf(100));
        when(mapper.selectOne(any())).thenReturn(bill);
        when(mapper.update(isNull(), any())).thenReturn(0);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.settleBill("B-race", BigDecimal.TEN));

        assertEquals("账单状态已变化，请刷新后重试：B-race", ex.getMessage());
        verify(mapper, times(1)).selectOne(any());
    }

    @Test
    void settleStatusCaseReadsOldPaid() {
        // P5 求值序修正断言：status CASE 片段必须先于 paid_amount 赋值（MySQL SET 左到右，
        // 后置则 CASE 读到新值→部分核销提前置已缴，spec §2.1 DB 实证）
        Bill bill = bill();
        bill.setBillNo("B-order");
        bill.setStatus(0);
        bill.setPaidAmount(BigDecimal.ZERO);
        bill.setTotalAmount(BigDecimal.valueOf(100));
        when(mapper.selectOne(any())).thenReturn(bill);
        when(mapper.update(isNull(), any())).thenReturn(1);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        service.settleBill("B-order", BigDecimal.TEN);

        @SuppressWarnings("unchecked")
        org.mockito.ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<Bill>> captor =
                org.mockito.ArgumentCaptor.forClass((Class) com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper.class);
        verify(mapper).update(isNull(), captor.capture());
        // MP 3.5.7 UpdateWrapper.getSqlSet() 返回逗号拼接单串（javap 实证）——setSql 顺序=串内出现序
        String sqlSet = captor.getValue().getSqlSet();
        int statusIdx = sqlSet.indexOf("status = CASE");
        int paidIdx = sqlSet.indexOf("paid_amount =");
        assertTrue(statusIdx >= 0 && paidIdx >= 0, "两片段均在");
        assertTrue(statusIdx < paidIdx, "status CASE 必须先于 paid_amount（求值序修正，串内出现序=SET 求值序）");
        assertTrue(sqlSet.contains("IFNULL(paid_amount, 0)"), "CASE 判据自持旧值列引用");
    }

    @Test
    void rollbackStatusDowngradesPartialAndZero() {
        // P5 降级规则断言：三态 CASE（缴清→1 / 有余额→2 / 归零→0）+ paid 前置 GREATEST 钳零在后
        Bill bill = bill();
        bill.setBillNo("B-down");
        bill.setPaidAmount(BigDecimal.valueOf(100));
        when(mapper.update(isNull(), any())).thenReturn(1);
        when(mapper.selectOne(any())).thenReturn(bill);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        service.rollbackBill("B-down", BigDecimal.valueOf(30));

        @SuppressWarnings("unchecked")
        org.mockito.ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<Bill>> captor =
                org.mockito.ArgumentCaptor.forClass((Class) com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper.class);
        verify(mapper).update(isNull(), captor.capture());
        String sqlSet = captor.getValue().getSqlSet();
        int statusIdx = sqlSet.indexOf("status = CASE");
        int paidIdx = sqlSet.indexOf("paid_amount = GREATEST");
        assertTrue(statusIdx >= 0 && paidIdx >= 0, "两片段均在");
        assertTrue(statusIdx < paidIdx, "降级 CASE 必须先于 paid（读旧值）");
        assertTrue(sqlSet.contains("THEN 1") && sqlSet.contains("THEN 2") && sqlSet.contains("ELSE 0"),
                "降级三分支：缴清→1/有余额→2/归零→0");
    }

    // ==================== 阶梯计费（D-B6 新增：旧仓零单测的红线级函数 R-B5） ====================

    private WaterPriceTier tier(String name, String min, String max, String price) {
        WaterPriceTier t = new WaterPriceTier();
        t.setTierName(name);
        if (min != null) t.setMinTon(new BigDecimal(min));
        if (max != null) t.setMaxTon(new BigDecimal(max));
        t.setPricePerTon(new BigDecimal(price));
        return t;
    }

    @Test
    void tieredFeeReturnsZeroWhenNoTiers() {
        when(waterPriceTierMapper.selectList(any())).thenReturn(List.of());

        BigDecimal fee = service.calculateTieredWaterFee(BigDecimal.valueOf(100), "HQ001");

        assertEquals(0, BigDecimal.ZERO.compareTo(fee));
    }

    @Test
    void tieredFeeSingleUnlimitedTier() {
        when(waterPriceTierMapper.selectList(any()))
                .thenReturn(List.of(tier("一档", "0", null, "3")));

        BigDecimal fee = service.calculateTieredWaterFee(BigDecimal.valueOf(10), "HQ001");

        assertEquals(0, new BigDecimal("30.00").compareTo(fee));
    }

    @Test
    void tieredFeeThreeTierSeedUsage250() {
        when(waterPriceTierMapper.selectList(any())).thenReturn(List.of(
                tier("第一档", "0", "180", "2.8"),
                tier("第二档", "180", "260", "3.8"),
                tier("第三档", "260", null, "5.6")));

        // 180×2.8 + 70×3.8 = 504 + 266 = 770
        BigDecimal fee = service.calculateTieredWaterFee(BigDecimal.valueOf(250), "HQ001");

        assertEquals(0, new BigDecimal("770.00").compareTo(fee));
    }

    @Test
    void tieredFeeThreeTierSeedUsage300() {
        when(waterPriceTierMapper.selectList(any())).thenReturn(List.of(
                tier("第一档", "0", "180", "2.8"),
                tier("第二档", "180", "260", "3.8"),
                tier("第三档", "260", null, "5.6")));

        // 180×2.8 + 80×3.8 + 40×5.6 = 504 + 304 + 224 = 1032
        BigDecimal fee = service.calculateTieredWaterFee(BigDecimal.valueOf(300), "HQ001");

        assertEquals(0, new BigDecimal("1032.00").compareTo(fee));
    }

    @Test
    void tieredFeeBoundaryUsage180OnlyFirstTier() {
        when(waterPriceTierMapper.selectList(any())).thenReturn(List.of(
                tier("第一档", "0", "180", "2.8"),
                tier("第二档", "180", "260", "3.8"),
                tier("第三档", "260", null, "5.6")));

        // 恰用满第一档：180×2.8 = 504
        BigDecimal fee = service.calculateTieredWaterFee(BigDecimal.valueOf(180), "HQ001");

        assertEquals(0, new BigDecimal("504.00").compareTo(fee));
    }

    @Test
    void tieredFeeCrossTierUsage200() {
        when(waterPriceTierMapper.selectList(any())).thenReturn(List.of(
                tier("第一档", "0", "180", "2.8"),
                tier("第二档", "180", "260", "3.8"),
                tier("第三档", "260", null, "5.6")));

        // 180×2.8 + 20×3.8 = 504 + 76 = 580
        BigDecimal fee = service.calculateTieredWaterFee(BigDecimal.valueOf(200), "HQ001");

        assertEquals(0, new BigDecimal("580.00").compareTo(fee));
    }

    @Test
    void listForExportCapsPageSizeAt50000() {
        // 导出上限治理：page size 必须等于 EXPORT_MAX_ROWS，不能出现旧 .list() 无界查询
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
        when(mapper.selectPage(any(Page.class), any())).thenReturn(new Page<Bill>(1, 50000));

        service.listForExport(null);

        ArgumentCaptor<Page<Bill>> pageCaptor = ArgumentCaptor.forClass(Page.class);
        verify(mapper).selectPage(pageCaptor.capture(), any());
        assertEquals(50_000, pageCaptor.getValue().getSize());
    }

    @Test
    void generateBatchLoadsPriceTiersOnceForSameCompany() {
        // N+1 治理：同一公司批量生成 3 条账单，水价档只应查 1 次（原实现每条各查 1 次）
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
        when(mapper.selectOne(any())).thenReturn(null);
        when(mapper.insert(any(Bill.class))).thenReturn(1);
        when(waterPriceTierMapper.selectList(any()))
                .thenReturn(List.of(tier("一档", "0", null, "3")));

        List<Bill> batch = new java.util.ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            Bill b = new Bill();
            b.setCustomerNo("C-" + i);
            b.setBillMonth(LocalDate.of(2026, 3, 1));
            b.setUsageAmount(BigDecimal.TEN);
            b.setCompanyCode("HQ001");
            batch.add(b);
        }

        service.generateBatch(batch);

        verify(waterPriceTierMapper, times(1)).selectList(any());
        for (Bill b : batch) {
            // 10 吨 × 3 元 = 30.00，验证预加载档位仍正确参与计费
            assertEquals(0, new BigDecimal("30.00").compareTo(b.getWaterFee()));
        }
    }
}
