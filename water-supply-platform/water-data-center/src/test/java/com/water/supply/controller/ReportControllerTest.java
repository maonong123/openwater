package com.water.supply.controller;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.water.supply.mapper.BillMapper;
import com.water.supply.mapper.MeterReadRecordMapper;
import com.water.supply.mapper.WaterCompanyMapper;
import com.water.supply.service.RepairOrderService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReportControllerTest {

    private final MeterReadRecordMapper meterMapper = mock(MeterReadRecordMapper.class);
    private final BillMapper billMapper = mock(BillMapper.class);
    private final WaterCompanyMapper companyMapper = mock(WaterCompanyMapper.class);
    private final RepairOrderService repairOrderService = mock(RepairOrderService.class);
    private final ReportController controller =
            new ReportController(meterMapper, billMapper, companyMapper, repairOrderService);

    @Test
    @SuppressWarnings("unchecked")
    void workorderReportAggregatesViaSql() {
        int year = java.time.Year.now().getValue();
        // 按调用次序：月度行、类型分布、来源分布
        when(repairOrderService.listMaps(any(Wrapper.class))).thenReturn(
                List.of(Map.of("ym", year + "-01", "created", 4L, "finished", 2L),
                        Map.of("ym", year + "-03", "created", 10L, "finished", 10L)),
                List.of(Map.of("t", "故障维修", "c", 12L), Map.of("t", "现场复核", "c", 2L)),
                List.of(Map.of("s", "报警转工单", "c", 8L), Map.of("s", "手工创建", "c", 6L)));

        Map<String, Object> data = (Map<String, Object>) controller.workorderReport(year).getData();

        List<Map<String, Object>> rows = (List<Map<String, Object>>) data.get("rows");
        assertThat(rows).hasSize(12);
        assertThat(rows.get(0)).containsEntry("created", 4L).containsEntry("finished", 2L);
        assertThat(rows.get(2)).containsEntry("created", 10L);
        assertThat(rows.get(1)).containsEntry("created", 0L); // 无数据月补零
        assertThat((BigDecimal) rows.get(0).get("finishRate")).isEqualByComparingTo(new BigDecimal("50.0"));

        Map<String, Object> summary = (Map<String, Object>) data.get("summary");
        assertThat(summary.get("total")).isEqualTo(14L);
        assertThat(summary.get("finished")).isEqualTo(12L);

        Map<String, Long> byType = (Map<String, Long>) data.get("byType");
        assertThat(byType).containsEntry("故障维修", 12L).containsEntry("现场复核", 2L);
        Map<String, Long> bySource = (Map<String, Long>) data.get("bySource");
        assertThat(bySource).containsEntry("报警转工单", 8L);
    }
}
