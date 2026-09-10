package com.water.supply.controller;

import com.water.supply.mapper.InspectionMapper;
import com.water.supply.service.RepairOrderService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InspectionStatsTest {

    private final InspectionMapper inspectionMapper = mock(InspectionMapper.class);
    private final RepairOrderService repairOrderService = mock(RepairOrderService.class);
    private final InspectionController controller =
            new InspectionController(inspectionMapper, repairOrderService);

    @Test
    void statsAggregatesByStatusGroup() {
        when(inspectionMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("st", 0, "c", 3L),
                Map.of("st", 1, "c", 5L),
                Map.of("st", 2, "c", 2L)));
        Map<String, Object> stats = controller.stats().getData();
        assertThat(stats.get("total")).isEqualTo(10L);
        assertThat(stats.get("pending")).isEqualTo(3L);
        assertThat(stats.get("finished")).isEqualTo(5L);
        assertThat(stats.get("abnormal")).isEqualTo(2L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void trendFillsMissingDays() {
        String today = LocalDate.now().toString();
        when(inspectionMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("d", today, "total", 4L, "finished", 1L, "abnormal", 1L)));
        List<Map<String, Object>> rows = controller.trend(7).getData();
        assertThat(rows).hasSize(7);
        assertThat(rows.get(6)).containsEntry("created", 4L)
                .containsEntry("finished", 1L).containsEntry("abnormal", 1L);
        assertThat(rows.get(0).get("created")).isEqualTo(0L); // 缺失日补零
        assertThat(rows.get(6)).containsKey("date");
    }
}
