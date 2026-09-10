package com.water.supply.controller;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.water.supply.service.RepairOrderService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WorkOrderTrendTest {

    private final RepairOrderService repairOrderService = mock(RepairOrderService.class);
    private final WorkOrderController controller = new WorkOrderController(repairOrderService);

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void trendMergesCreatedAndFinishedByDay() {
        String today = LocalDate.now().toString();
        // 调用次序：① created 行 ② finished 行
        when(repairOrderService.listMaps(any(Wrapper.class))).thenReturn(
                List.of(Map.of("d", today, "created", 3L)),
                List.of(Map.of("d", today, "finished", 2L, "avg_h", new BigDecimal("5.5"))));

        List<Map<String, Object>> rows = controller.timelinessTrend(7).getData();

        assertThat(rows).hasSize(7);
        assertThat(rows.get(6)).containsEntry("created", 3L).containsEntry("finished", 2L);
        assertThat((BigDecimal) rows.get(6).get("avgFinishHours")).isEqualByComparingTo("5.5");
        assertThat(rows.get(0).get("created")).isEqualTo(0L);
    }
}
