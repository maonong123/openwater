package com.water.supply.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.water.supply.entity.Bill;
import com.water.supply.mapper.BillMapper;
import com.water.supply.mapper.CustomerMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UrgeSummaryTest {

    private final BillMapper billMapper = mock(BillMapper.class);
    private final CustomerMapper customerMapper = mock(CustomerMapper.class);
    private final UrgeController controller = new UrgeController(billMapper, customerMapper);

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(controller, "overdueDays", 30);
        ReflectionTestUtils.setField(controller, "lateFeeDailyRate", new java.math.BigDecimal("0.001"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void pageSummaryAggregatesViaSql() {
        when(billMapper.selectPage(any(), any())).thenReturn(new Page<>());
        when(billMapper.selectMaps(any())).thenReturn(List.of(Map.of(
                "cnt", 3L,
                "unpaid", new java.math.BigDecimal("300.00"),
                "late_fee", new java.math.BigDecimal("9.00"))));

        Map<String, Object> data = controller.page(1, 10, null, null).getData();

        Map<String, Object> summary = (Map<String, Object>) data.get("summary");
        assertThat(summary.get("count")).isEqualTo(3L);
        assertThat((java.math.BigDecimal) summary.get("totalUnpaid")).isEqualByComparingTo("300.00");
        assertThat((java.math.BigDecimal) summary.get("totalLateFee")).isEqualByComparingTo("9.00");
        assertThat((java.math.BigDecimal) summary.get("totalDue")).isEqualByComparingTo("309.00");
    }
}
