package com.water.supply.service.impl;

import com.water.supply.entity.DataSyncRecord;
import com.water.supply.enums.DataSyncStatusEnum;
import com.water.supply.mapper.DataSyncRecordMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DataSyncServiceImplTest {

    @Mock DataSyncRecordMapper mapper;
    @InjectMocks DataSyncServiceImpl service;

    @Test
    void acceptsDeadLetterAsTerminalStatus() {
        DataSyncRecord record = new DataSyncRecord();
        record.setId(1L);
        record.setStatus(DataSyncStatusEnum.PROCESSING.getCode());
        when(mapper.selectById(1L)).thenReturn(record);
        when(mapper.update(any(), any())).thenReturn(1);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        service.markResult(1L, DataSyncStatusEnum.DEAD_LETTER.getCode(), "DLT:failure");

        verify(mapper).update(any(), any());
    }
}
