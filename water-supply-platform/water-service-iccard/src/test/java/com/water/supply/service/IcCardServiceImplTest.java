package com.water.supply.service;

import com.water.supply.entity.IcCard;
import com.water.supply.exception.BusinessException;
import com.water.supply.mapper.IcCardMapper;
import com.water.supply.mapper.IcCardTransMapper;
import com.water.supply.service.impl.IcCardServiceImpl;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IcCardServiceImplTest {

    @Mock IcCardMapper mapper;
    @Mock IcCardTransMapper transMapper;
    @Mock HttpServletRequest request;
    @InjectMocks IcCardServiceImpl service;

    @Test
    void consumeRejectsLostCardBeforeChangingBalance() {
        IcCard lost = card();
        lost.setStatus(1);
        when(mapper.selectOne(any())).thenReturn(lost);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class,
                () -> service.consume("CARD-1", BigDecimal.TEN));
        verify(mapper, never()).update(isNull(), any());
        verify(transMapper, never()).insert(any());
    }

    @Test
    void rechargeRejectsLostCardBeforeChangingBalance() {
        IcCard lost = card();
        lost.setStatus(1);
        when(mapper.selectOne(any())).thenReturn(lost);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class,
                () -> service.recharge("CARD-1", BigDecimal.TEN));
        verify(mapper, never()).update(isNull(), any());
        verify(transMapper, never()).insert(any());
    }

    private IcCard card() {
        IcCard card = new IcCard();
        card.setCardNo("CARD-1");
        card.setStatus(0);
        card.setBalance(BigDecimal.valueOf(100));
        card.setTotalRecharge(BigDecimal.valueOf(100));
        card.setDeleted(0);
        return card;
    }
}
