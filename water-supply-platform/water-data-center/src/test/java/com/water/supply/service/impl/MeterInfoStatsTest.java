package com.water.supply.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.water.supply.mapper.MeterChangeMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;

class MeterInfoStatsTest {

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void statsAggregatesByStatusGroup() {
        MeterInfoServiceImpl svc = spy(new MeterInfoServiceImpl(mock(MeterChangeMapper.class)));
        doReturn(List.of(
                Map.of("st", 0L, "c", 60L),
                Map.of("st", 2L, "c", 10L),
                Map.of("st", 1L, "c", 20L))).when(svc).listMaps(any(Wrapper.class));

        Map<String, Object> stats = svc.stats();

        assertThat(stats.get("total")).isEqualTo(90L);
        assertThat(stats.get("inUse")).isEqualTo(60L);
        assertThat(stats.get("fault")).isEqualTo(10L);
        assertThat(stats.get("suspended")).isEqualTo(20L);
        assertThat(stats.get("removed")).isEqualTo(0L); // 无数据状态补零
        assertThat((java.math.BigDecimal) stats.get("faultRate")).isEqualByComparingTo("14.29");
    }
}
