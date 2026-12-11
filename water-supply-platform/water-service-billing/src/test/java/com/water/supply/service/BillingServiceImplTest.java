package com.water.supply.service;

import com.water.supply.entity.Bill;
import com.water.supply.exception.BusinessException;
import com.water.supply.mapper.BillMapper;
import com.water.supply.mapper.WaterPriceTierMapper;
import com.water.supply.service.impl.BillingServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BillingServiceImplTest {
    @Mock BillMapper mapper;
    @Mock WaterPriceTierMapper waterPriceTierMapper;
    @InjectMocks BillingServiceImpl service;

    @Test
    void returnsExistingBillForSameCustomerAndBillMonth() {
        Bill existing = bill();
        when(mapper.selectOne(any())).thenReturn(existing);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        Bill result = service.generateBill(bill());

        assertSame(existing, result);
        verify(mapper, never()).insert(any());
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
}
