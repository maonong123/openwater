package com.water.supply.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.water.supply.mapper.AlarmMapper;
import com.water.supply.mapper.BillMapper;
import com.water.supply.mapper.IcCardMapper;
import com.water.supply.mapper.MeterReadRecordMapper;
import com.water.supply.mapper.ReconcileRecordMapper;
import com.water.supply.mapper.SysUserMapper;
import com.water.supply.service.UserRoleService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;

class AlarmTimelinessTest {

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void timelinessAggregatesViaSql() {
        AlarmServiceImpl svc = spy(new AlarmServiceImpl(
                mock(MeterReadRecordMapper.class), mock(BillMapper.class),
                mock(ReconcileRecordMapper.class), mock(IcCardMapper.class),
                mock(SysUserMapper.class), mock(UserRoleService.class)));
        // 调用次序：① 已处理单行 ② 分级分组行
        doReturn(List.of(Map.of("handled", 5L, "avg_h", new BigDecimal("12.0"), "within24", 4L)),
                List.of(Map.of("level", 3L, "c", 2L, "avg_h", new BigDecimal("6.5")),
                        Map.of("level", 2L, "c", 3L, "avg_h", new BigDecimal("15.0"))))
                .when(svc).listMaps(any(Wrapper.class));
        doReturn(1L).when(svc).count(any(Wrapper.class));

        Map<String, Object> t = svc.timeliness();

        assertThat(t.get("handledCount")).isEqualTo(5L);
        assertThat((BigDecimal) t.get("avgHandleHours")).isEqualByComparingTo("12.0");
        assertThat((BigDecimal) t.get("within24Rate")).isEqualByComparingTo("80.0");
        assertThat(t.get("over48Pending")).isEqualTo(1L);
        List<Map<String, Object>> byLevel = (List<Map<String, Object>>) t.get("byLevel");
        assertThat(byLevel).hasSize(3);
        assertThat(byLevel.get(0)).containsEntry("levelName", "紧急").containsEntry("count", 2L);
        assertThat(byLevel.get(2).get("count")).isEqualTo(0L); // 无数据级别补零
    }
}
