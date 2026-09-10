package com.water.supply.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.water.supply.service.AlarmService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;

class RepairOrderServiceImplTest {

    private final AlarmService alarmService = mock(AlarmService.class);

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void statsAggregatesByStatusGroup() {
        RepairOrderServiceImpl svc = spy(new RepairOrderServiceImpl(alarmService));
        doReturn(List.of(
                Map.of("status", 0L, "c", 2L),
                Map.of("status", 1L, "c", 3L),
                Map.of("status", 2L, "c", 5L))).when(svc).listMaps(any(Wrapper.class));
        doReturn(1L).when(svc).count(any(Wrapper.class));

        Map<String, Object> stats = svc.stats();

        assertThat(stats.get("pending")).isEqualTo(2L);
        assertThat(stats.get("processing")).isEqualTo(3L);
        assertThat(stats.get("finished")).isEqualTo(5L);
        assertThat(stats.get("todayNew")).isEqualTo(1L);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void timelinessAggregatesViaSql() {
        RepairOrderServiceImpl svc = spy(new RepairOrderServiceImpl(alarmService));
        // 调用次序：① 派单单行 ② 完成单行
        doReturn(List.of(Map.of("dispatched", 4L, "avg_d", new BigDecimal("1.5"))),
                List.of(Map.of("finished", 4L, "avg_f", new BigDecimal("20.0"), "within24", 3L)))
                .when(svc).listMaps(any(Wrapper.class));
        doReturn(2L).when(svc).count(any(Wrapper.class));

        Map<String, Object> t = svc.timeliness();

        assertThat(t.get("dispatchedCount")).isEqualTo(4L);
        assertThat((BigDecimal) t.get("avgDispatchHours")).isEqualByComparingTo("1.5");
        assertThat(t.get("finishedCount")).isEqualTo(4L);
        assertThat((BigDecimal) t.get("avgFinishHours")).isEqualByComparingTo("20.0");
        assertThat((BigDecimal) t.get("within24Rate")).isEqualByComparingTo("75.0");
        assertThat(t.get("over48Unfinished")).isEqualTo(2L);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void timelinessWithNoFinishedReturnsNullRate() {
        RepairOrderServiceImpl svc = spy(new RepairOrderServiceImpl(alarmService));
        doReturn(List.of(Map.of("dispatched", 0L, "avg_d", BigDecimal.ZERO)),
                List.of(Map.of("finished", 0L, "avg_f", BigDecimal.ZERO, "within24", 0L)))
                .when(svc).listMaps(any(Wrapper.class));
        doReturn(0L).when(svc).count(any(Wrapper.class));

        Map<String, Object> t = svc.timeliness();

        assertThat(t.get("within24Rate")).isNull();
        assertThat((BigDecimal) t.get("avgFinishHours")).isEqualByComparingTo("0.0");
    }
}
