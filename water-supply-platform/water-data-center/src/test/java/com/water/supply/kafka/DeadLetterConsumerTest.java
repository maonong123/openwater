package com.water.supply.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.water.supply.dto.CompanyDataDTO;
import com.water.supply.entity.DataSyncRecord;
import com.water.supply.enums.DataSyncStatusEnum;
import com.water.supply.service.DataSyncService;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DeadLetterConsumerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final DataSyncService dataSyncService = mock(DataSyncService.class);
    private final DeadLetterConsumer consumer = new DeadLetterConsumer(objectMapper, dataSyncService);

    @Test
    void deadLetterUpsertsRecordWithDeadLetterStatus() {
        CompanyDataDTO dto = new CompanyDataDTO();
        dto.setBatchNo("B1");
        when(dataSyncService.findByBatchNo("B1")).thenReturn(null);
        DataSyncRecord saved = new DataSyncRecord();
        saved.setId(5L);
        when(dataSyncService.saveSyncRecord(any())).thenReturn(saved);

        consumer.onDeadLetter("{\"batchNo\":\"B1\"}", "water.company.data.DLT", "boom");

        verify(dataSyncService).markResult(eq(5L), eq(DataSyncStatusEnum.DEAD_LETTER.getCode()), anyString());
    }

    @Test
    void persistenceFailureIsPropagatedForKafkaRetry() {
        when(dataSyncService.findByBatchNo("B1")).thenReturn(null);
        when(dataSyncService.saveSyncRecord(any())).thenThrow(new IllegalStateException("database unavailable"));

        assertThrows(IllegalStateException.class,
                () -> consumer.onDeadLetter("{\"batchNo\":\"B1\"}", "water.company.data.DLT", "boom"));
    }

    @Test
    void dirtyPayloadOnlyLogs() {
        consumer.onDeadLetter("not-json", "water.company.data.DLT", "boom");
        verify(dataSyncService, never()).markResult(anyLong(), anyInt(), anyString());
    }
}
