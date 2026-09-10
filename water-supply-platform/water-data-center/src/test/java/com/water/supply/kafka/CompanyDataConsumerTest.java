package com.water.supply.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.water.supply.adapter.AdapterRegistry;
import com.water.supply.adapter.FieldMappingApplier;
import com.water.supply.dto.CompanyDataDTO;
import com.water.supply.entity.DataSyncRecord;
import com.water.supply.enums.DataSyncStatusEnum;
import com.water.supply.feign.BillingClient;
import com.water.supply.feign.IcCardClient;
import com.water.supply.feign.MeterClient;
import com.water.supply.feign.PaymentClient;
import com.water.supply.service.CustomerService;
import com.water.supply.service.DataLineageService;
import com.water.supply.service.DataSyncService;
import com.water.supply.service.WaterCompanyService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CompanyDataConsumerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final DataSyncService dataSyncService = mock(DataSyncService.class);
    private final DataLineageService dataLineageService = mock(DataLineageService.class);
    private final CustomerService customerService = mock(CustomerService.class);
    private final WaterCompanyService waterCompanyService = mock(WaterCompanyService.class);
    private final AdapterRegistry adapterRegistry = mock(AdapterRegistry.class);
    private final FieldMappingApplier fieldMappingApplier = mock(FieldMappingApplier.class);
    private final MeterClient meterClient = mock(MeterClient.class);
    private final BillingClient billingClient = mock(BillingClient.class);
    private final PaymentClient paymentClient = mock(PaymentClient.class);
    private final IcCardClient icCardClient = mock(IcCardClient.class);

    private final CompanyDataConsumer consumer = new CompanyDataConsumer(objectMapper, dataSyncService,
            dataLineageService, customerService, waterCompanyService, adapterRegistry, fieldMappingApplier,
            meterClient, billingClient, paymentClient, icCardClient);

    private static final String PAYLOAD = """
            {"batchNo":"B1","companyCode":"C1","dataType":"meter","dataList":["{}"]}""";

    @Test
    void malformedPayloadThrowsWithoutMarkingFailed() {
        assertThatThrownBy(() -> consumer.onMessage("not-json"))
                .isInstanceOf(IllegalArgumentException.class);
        verify(dataSyncService, never()).markResult(anyLong(), anyInt(), anyString());
    }

    @Test
    void dbFailurePropagatesForRetry() {
        when(dataSyncService.findByBatchNo(anyString())).thenThrow(new RuntimeException("db down"));
        assertThatThrownBy(() -> consumer.onMessage(PAYLOAD))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("db down");
    }

    @Test
    void successBatchSkipIsSilent() throws Exception {
        DataSyncRecord done = new DataSyncRecord();
        done.setStatus(DataSyncStatusEnum.SUCCESS.getCode());
        when(dataSyncService.findByBatchNo("B1")).thenReturn(done);

        consumer.onMessage(PAYLOAD); // 批次已成功 → 跳过，无分发

        verify(adapterRegistry, never()).parse(anyString(), anyString(), any());
        verify(dataSyncService, never()).markResult(anyLong(), anyInt(), anyString());
    }

    @Test
    void singleItemBizFailureMarksFailedWithoutThrowing() throws Exception {
        DataSyncRecord record = new DataSyncRecord();
        record.setId(9L);
        when(dataSyncService.findByBatchNo("B1")).thenReturn(record);
        org.mockito.Mockito.doThrow(new IllegalStateException("bad field"))
                .when(adapterRegistry).parse(anyString(), anyString(), any());

        consumer.onMessage(PAYLOAD); // 单条失败：标 FAILED，不抛

        verify(dataSyncService).markResult(eq(9L), anyInt(), anyString());
    }

    @Test
    void markResultFailurePropagatesForRetry() throws Exception {
        DataSyncRecord record = new DataSyncRecord();
        record.setId(9L);
        when(dataSyncService.findByBatchNo("B1")).thenReturn(record);
        org.mockito.Mockito.doThrow(new IllegalStateException("bad field"))
                .when(adapterRegistry).parse(anyString(), anyString(), any());
        org.mockito.Mockito.doThrow(new RuntimeException("mark failed"))
                .when(dataSyncService).markResult(anyLong(), anyInt(), anyString());

        assertThatThrownBy(() -> consumer.onMessage(PAYLOAD))
                .hasMessageContaining("mark failed");
    }
}
