package org.openwater.report.controller;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
// 备案（plan ◆ 指令，块与编译真值冲突最小修正）：块桩 repairOrderService.listMaps(any())
// 撞 IService.listMaps 双重载（Wrapper/IPage）编译二义（跑红实测）——按 ◆ 微调桩为显式
// 类型见证 ArgumentMatchers.<Wrapper<RepairOrder>>any()（匹配语义同块 any()），先例
// 446d8ce/1dc20cc 桩冲突备案款同族。
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.metering.mapper.MeterReadRecordMapper;
import org.openwater.ops.entity.RepairOrder;
import org.openwater.ops.service.RepairOrderService;
import org.openwater.report.controller.ReportController;
import org.springframework.mock.web.MockHttpServletResponse;
import org.mockito.ArgumentMatchers;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 报表端点直测（SQL 聚合下推+12 月补齐/补零口径保真）。
 *
 * <p>备案（plan ◆ 指令，块与编译真值冲突最小修正）：workorder 桩 listMaps(any()) 撞
 * IService Wrapper/IPage 双重载二义——微调为显式类型见证 <Wrapper<RepairOrder>>any()
 * （见 import 处备案），断言/语义零改动。
 */
class ReportControllerTest {

    private static ReportController controller;
    private static MeterReadRecordMapper meterReadRecordMapper;
    private static BillMapper billMapper;
    private static RepairOrderService repairOrderService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), org.openwater.metering.entity.MeterReadRecord.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), org.openwater.billing.entity.Bill.class);
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        meterReadRecordMapper = mock(MeterReadRecordMapper.class);
        billMapper = mock(BillMapper.class);
        repairOrderService = mock(RepairOrderService.class);
        controller = new ReportController(meterReadRecordMapper, billMapper, repairOrderService);
    }

    @Test
    @SuppressWarnings("unchecked")
    void monthlyComputesNrwAndRecoveryWithRollup() {
        when(meterReadRecordMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("ym", "2026-01", "v", new BigDecimal("100")),
                Map.of("ym", "2026-02", "v", new BigDecimal("120"))));
        when(billMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("ym", "2026-01", "sold", new BigDecimal("80"),
                        "receivable", new BigDecimal("100"), "received", new BigDecimal("90"))));

        Map<String, Object> data = (Map<String, Object>) controller.monthly(2026).getData();

        List<Map<String, Object>> rows = (List<Map<String, Object>>) data.get("rows");
        assertEquals(12, rows.size());
        Map<String, Object> jan = rows.get(0);
        assertEquals("2026-01", jan.get("month"));
        assertEquals(0, new BigDecimal("100").compareTo((BigDecimal) jan.get("supply")));
        assertEquals(0, new BigDecimal("80").compareTo((BigDecimal) jan.get("sold")));
        assertEquals(0, new BigDecimal("20.00").compareTo((BigDecimal) jan.get("nrw")));
        assertEquals(0, new BigDecimal("90.00").compareTo((BigDecimal) jan.get("recovery")));
        // 同比/环比：基月 2025-01 无数据 → null（pctText 渲染 "-"）
        assertNull(jan.get("supplyYoY"));
        Map<String, Object> summary = (Map<String, Object>) data.get("summary");
        assertEquals(0, new BigDecimal("220").compareTo((BigDecimal) summary.get("totalSupply")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void monthlyEmptyDataProducesZeroPaddedRows() {
        when(meterReadRecordMapper.selectMaps(any())).thenReturn(List.of());
        when(billMapper.selectMaps(any())).thenReturn(List.of());

        Map<String, Object> data = (Map<String, Object>) controller.monthly(2026).getData();

        List<Map<String, Object>> rows = (List<Map<String, Object>>) data.get("rows");
        assertEquals(12, rows.size());
        assertNull(rows.get(0).get("nrw"));
        assertNull(rows.get(0).get("recovery"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void monthlyExportProducesXlsxBytes() throws Exception {
        when(meterReadRecordMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("ym", "2026-01", "v", new BigDecimal("100"))));
        when(billMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("ym", "2026-01", "sold", new BigDecimal("80"),
                        "receivable", new BigDecimal("100"), "received", new BigDecimal("90"))));

        MockHttpServletResponse response = new MockHttpServletResponse();
        controller.monthlyExport(2026, response);

        byte[] bytes = response.getContentAsByteArray();
        assertTrue(bytes.length > 0);
        assertEquals((byte) 0x50, bytes[0]);
        assertEquals((byte) 0x4B, bytes[1]);
        assertTrue(response.getHeader("Content-disposition").contains("monthly-report-2026.xlsx"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void dmaBalanceComputesLossAndSortsByLossRate() {
        when(meterReadRecordMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("company_code", "HQ001", "v", new BigDecimal("100")),
                Map.of("company_code", "SEC001", "v", new BigDecimal("50"))));
        when(billMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("company_code", "HQ001", "v", new BigDecimal("80")),
                Map.of("company_code", "SEC001", "v", new BigDecimal("60"))));

        Map<String, Object> data = (Map<String, Object>) controller.dmaBalance(2026, 1).getData();

        List<Map<String, Object>> items = (List<Map<String, Object>>) data.get("items");
        assertEquals(2, items.size());
        // SEC001 loss = max(50-60,0)=0 → lossRate 0；HQ001 loss = 20 → lossRate 20.00 → HQ001 在前
        assertEquals("HQ001", items.get(0).get("companyCode"));
        assertEquals("HQ001", items.get(0).get("companyName")); // 砍 WaterCompanyMapper → 名回退 code
        assertEquals(0, new BigDecimal("20").compareTo((BigDecimal) items.get(0).get("loss")));
        assertEquals(0, new BigDecimal("0").compareTo((BigDecimal) items.get(1).get("loss")));
        Map<String, Object> balance = (Map<String, Object>) data.get("balance");
        assertEquals(0, new BigDecimal("150").compareTo((BigDecimal) balance.get("supply")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void workorderReportAggregatesThreeSections() {
        // 备案（见 import 处）：listMaps 双重载二义——显式类型见证 <Wrapper<RepairOrder>>any()
        when(repairOrderService.listMaps(ArgumentMatchers.<Wrapper<RepairOrder>>any())).thenReturn(
                List.of(Map.of("ym", "2026-01", "created", 10L, "finished", 8L)),
                List.of(Map.of("t", "故障维修", "cnt", 6L)),
                List.of(Map.of("t", "手工创建", "cnt", 10L)));

        Map<String, Object> data = (Map<String, Object>) controller.workorderReport(2026).getData();

        List<Map<String, Object>> rows = (List<Map<String, Object>>) data.get("rows");
        assertEquals(12, rows.size());
        assertEquals(0, new BigDecimal("80.0").compareTo((BigDecimal) rows.get(0).get("finishRate")));
        Map<String, Object> summary = (Map<String, Object>) data.get("summary");
        assertEquals(10L, summary.get("total"));
        assertEquals(8L, summary.get("finished"));
        List<Map<String, Object>> byType = (List<Map<String, Object>>) data.get("byType");
        assertEquals("故障维修", byType.get(0).get("name"));
        List<Map<String, Object>> bySource = (List<Map<String, Object>>) data.get("bySource");
        assertEquals("手工创建", bySource.get(0).get("name"));
    }
}
