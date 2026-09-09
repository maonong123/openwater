package com.water.supply.service;

import com.water.supply.entity.PaymentOrder;
import com.water.supply.exception.BusinessException;
import com.water.supply.feign.BillingClient;
import com.water.supply.mapper.PaymentOrderMapper;
import com.water.supply.service.impl.PaymentServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {
    @Mock BillingClient billingClient;
    @Mock PaymentOrderMapper mapper;
    @InjectMocks PaymentServiceImpl service;

    @Test
    void paySuccessIdempotentWhenAlreadyPaid() {
        PaymentOrder paid = new PaymentOrder();
        paid.setPaymentNo("P-1");
        paid.setPayStatus(2);
        paid.setBillNo("B-1");
        when(mapper.selectOne(any())).thenReturn(paid);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        PaymentOrder result = service.paySuccess("P-1", "T-1");

        assertSame(paid, result);
        verify(billingClient, never()).settle(any(), any());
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
        verify(billingClient, never()).rollback(any(), any());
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
        verify(billingClient, never()).rollback(any(), any());
        verify(mapper, never()).update(any(), any());
    }
}