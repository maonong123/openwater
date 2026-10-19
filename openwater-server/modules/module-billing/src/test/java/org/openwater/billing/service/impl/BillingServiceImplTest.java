package org.openwater.billing.service.impl;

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
}
