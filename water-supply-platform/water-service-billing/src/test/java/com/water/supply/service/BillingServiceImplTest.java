package com.water.supply.service;

import com.water.supply.entity.Bill;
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
import static org.mockito.ArgumentMatchers.any;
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
}
