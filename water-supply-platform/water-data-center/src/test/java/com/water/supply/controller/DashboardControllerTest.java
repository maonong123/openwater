package com.water.supply.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.water.supply.mapper.BillMapper;
import com.water.supply.mapper.IcCardMapper;
import com.water.supply.mapper.MeterReadRecordMapper;
import com.water.supply.mapper.PaymentOrderMapper;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class DashboardControllerTest {

    private final MeterReadRecordMapper meterMapper = mock(MeterReadRecordMapper.class);
    private final BillMapper billMapper = mock(BillMapper.class);
    private final PaymentOrderMapper payMapper = mock(PaymentOrderMapper.class);
    private final IcCardMapper icCardMapper = mock(IcCardMapper.class);
    // 缓存层在 Redis 不可用时降级直查，故 mock 不设桩即可（内部 NPE 被捕获后走直查分支）
    private final StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
    private final DashboardController controller =
            new DashboardController(meterMapper, billMapper, payMapper, icCardMapper,
                    redisTemplate, new ObjectMapper());

    @Test
    @SuppressWarnings("unchecked")
    void statsAggregatesViaSql() {
        when(meterMapper.selectCount(any())).thenReturn(5L, 2L); // 总数、异常数（按调用次序）
        when(billMapper.selectMaps(any())).thenReturn(
                List.of(Map.of("cnt", 10L, "amt", new BigDecimal("100.50"))));
        when(payMapper.selectMaps(any())).thenReturn(
                List.of(Map.of("cnt", 3L, "amt", new BigDecimal("30.00"))));
        when(icCardMapper.selectCount(any())).thenReturn(7L);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(42L);
            Map<String, Object> data = (Map<String, Object>) controller.stats().getData();
            assertThat(data.get("billCount")).isEqualTo(10L);
            assertThat((BigDecimal) data.get("totalBillAmount")).isEqualByComparingTo("100.50");
            assertThat(data.get("paidCount")).isEqualTo(3L);
            assertThat((BigDecimal) data.get("totalPaidAmount")).isEqualByComparingTo("30.00");
            assertThat(data.get("meterCount")).isEqualTo(5L);
            assertThat(data.get("anomalyCount")).isEqualTo(2L);
            assertThat(data.get("currentUserId")).isEqualTo(42L);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void statsWithEmptyAggRowsReturnsZero() {
        when(meterMapper.selectCount(any())).thenReturn(0L);
        when(billMapper.selectMaps(any())).thenReturn(List.of());
        when(payMapper.selectMaps(any())).thenReturn(List.of());
        when(icCardMapper.selectCount(any())).thenReturn(0L);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(false);
            Map<String, Object> data = (Map<String, Object>) controller.stats().getData();
            assertThat(data.get("billCount")).isEqualTo(0L);
            assertThat((BigDecimal) data.get("totalBillAmount")).isEqualByComparingTo(BigDecimal.ZERO);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void trendFillsMissingDaysWithZero() {
        LocalDate today = LocalDate.now();
        String todayStr = today.toString();
        String threeDaysAgo = today.minusDays(3).toString();
        when(meterMapper.selectMaps(any())).thenReturn(List.of(Map.of("d", threeDaysAgo, "v", new BigDecimal("5"))));
        when(billMapper.selectMaps(any())).thenReturn(List.of(Map.of("d", todayStr, "v", new BigDecimal("9"))));
        Map<String, Object> data = (Map<String, Object>) controller.trend().getData();
        List<String> dates = (List<String>) data.get("dates");
        List<BigDecimal> usage = (List<BigDecimal>) data.get("usage");
        List<BigDecimal> bills = (List<BigDecimal>) data.get("bills");
        assertThat(dates).hasSize(7).endsWith(todayStr);
        assertThat(usage.get(6)).isEqualByComparingTo(BigDecimal.ZERO); // 今天无抄表 → 补零
        assertThat(usage.get(3)).isEqualByComparingTo("5");             // 3天前有
        assertThat(bills.get(6)).isEqualByComparingTo("9");
    }

    @Test
    @SuppressWarnings("unchecked")
    void billStatusPadsAllFourStatuses() {
        when(billMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("status", 0, "cnt", 4L, "amt", new BigDecimal("40")),
                Map.of("status", 2, "cnt", 6L, "amt", new BigDecimal("60"))));
        Map<String, Object> data = (Map<String, Object>) controller.billStatus().getData();
        List<Map<String, Object>> items = (List<Map<String, Object>>) data.get("items");
        assertThat(items).hasSize(4);
        assertThat(items.get(0)).containsEntry("count", 4L);
        assertThat(items.get(1).get("count")).isEqualTo(0L); // 无数据状态补零
        assertThat((BigDecimal) items.get(2).get("amount")).isEqualByComparingTo("60");
    }

    @Test
    @SuppressWarnings("unchecked")
    void companyUsageMapsSortedRows() {
        when(meterMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("company_code", "C1", "v", new BigDecimal("11")),
                Map.of("company_code", "C2", "v", new BigDecimal("9"))));
        List<Map<String, Object>> list = (List<Map<String, Object>>) controller.companyUsage().getData();
        assertThat(list).hasSize(2);
        assertThat(list.get(0)).containsEntry("companyCode", "C1");
        assertThat((BigDecimal) list.get(0).get("usage")).isEqualByComparingTo("11");
    }

    @Test
    @SuppressWarnings("unchecked")
    void nrwComputesLossAndRate() {
        when(meterMapper.selectMaps(any())).thenReturn(List.of(Map.of("v", new BigDecimal("100"))));
        when(billMapper.selectMaps(any())).thenReturn(List.of(Map.of("v", new BigDecimal("80"))));
        Map<String, Object> data = (Map<String, Object>) controller.nrw().getData();
        assertThat((BigDecimal) data.get("supplyVolume")).isEqualByComparingTo("100");
        assertThat((BigDecimal) data.get("billedVolume")).isEqualByComparingTo("80");
        assertThat((BigDecimal) data.get("lossVolume")).isEqualByComparingTo("20");
        assertThat((Double) data.get("nrwRate")).isEqualTo(20.0);
    }
}
