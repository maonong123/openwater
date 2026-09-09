package com.water.supply.service;

import com.water.supply.entity.MeterReadRecord;
import com.water.supply.mapper.MeterReadRecordMapper;
import com.water.supply.service.impl.MeterReadServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MeterReadServiceImplTest {
    @Mock MeterReadRecordMapper mapper;
    @InjectMocks MeterReadServiceImpl service;

    @Test
    void returnsExistingRecordForSameCustomerMeterAndReadTime() {
        LocalDateTime readTime = LocalDateTime.of(2026, 1, 1, 8, 0);
        MeterReadRecord existing = record(readTime);
        when(mapper.selectOne(any())).thenReturn(existing);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        MeterReadRecord result = service.submitMeterRead(record(readTime));

        assertSame(existing, result);
        verify(mapper, never()).insert(any());
    }

    private MeterReadRecord record(LocalDateTime time) {
        MeterReadRecord record = new MeterReadRecord();
        record.setCustomerNo("C-1");
        record.setMeterNo("M-1");
        record.setReadTime(time);
        record.setLastRead(BigDecimal.TEN);
        record.setCurrentRead(BigDecimal.valueOf(12));
        return record;
    }
}
