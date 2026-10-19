package org.openwater.billing.controller;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.asset.mapper.CustomerMapper;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.mapper.BillMapper;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UrgeControllerTest {

    private final BillMapper billMapper = mock(BillMapper.class);
    private final CustomerMapper customerMapper = mock(CustomerMapper.class);
    private final UrgeController controller = new UrgeController(billMapper, customerMapper);

    @BeforeAll
    static void initTableInfo() {
        // 陷阱预防（spec §9）：buildWrapper 的 LambdaQueryWrapper SFunction 解析需 TableInfo 列缓存
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Bill.class);
    }

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(controller, "overdueDays", 30);
        ReflectionTestUtils.setField(controller, "lateFeeDailyRate", new java.math.BigDecimal("0.001"));
        // 备案（spec §9 授权，plan Task 5 内联块缺陷修正）：payDeadlineDays 的 @Value 默认值 15 仅在
        // Spring 容器内生效，纯 new 实例化时 int 字段裸默认 0，plan 未注入即断言 15 必红；与上两键同款
        // 按 @Value 默认口径显式注入后，pageExposesUrgeConfigKeys 断言 config 三键透出（产品码零改动）。
        ReflectionTestUtils.setField(controller, "payDeadlineDays", 15);
    }

    private Bill bill(String total, String paid, LocalDateTime generateTime) {
        Bill b = new Bill();
        b.setBillNo("B-TEST");
        b.setCustomerNo("C-TEST");
        b.setCompanyCode("HQ001");
        b.setTotalAmount(total == null ? null : new BigDecimal(total));
        b.setPaidAmount(paid == null ? null : new BigDecimal(paid));
        b.setGenerateTime(generateTime);
        return b;
    }

    private Page<Bill> pageOf(Bill... bills) {
        Page<Bill> page = new Page<>(1, 10);
        page.setRecords(List.of(bills));
        page.setTotal(bills.length);
        return page;
    }

    @Test
    @SuppressWarnings("unchecked")
    void pageSummaryAggregatesViaSql() {
        // 旧仓 UrgeSummaryTest 逐字带入（selectMaps 桩→summary 断言）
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

    // ==================== 违约金红线 R-B4（D-B6 同批新增） ====================

    @Test
    @SuppressWarnings("unchecked")
    void lateFeeCappedAtUnpaidPrincipal() {
        // unpaid=200, rate=0.5, days=100 → 裸违约金 10000 → LEAST 封顶 200.00
        ReflectionTestUtils.setField(controller, "lateFeeDailyRate", new BigDecimal("0.5"));
        Bill b = bill("200.00", "0.00", LocalDateTime.now().minusDays(100));
        when(billMapper.selectPage(any(), any())).thenReturn(pageOf(b));
        when(billMapper.selectMaps(any())).thenReturn(List.of());
        when(customerMapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> data = controller.page(1, 10, null, null).getData();
        List<UrgeController.UrgeRow> rows = (List<UrgeController.UrgeRow>) data.get("records");

        assertThat(rows).hasSize(1);
        UrgeController.UrgeRow row = rows.get(0);
        assertThat(row.getUnpaidAmount()).isEqualByComparingTo("200.00");
        assertThat(row.getLateFee()).isEqualByComparingTo("200.00"); // 封顶=本金
        assertThat(row.getTotalDue()).isEqualByComparingTo("400.00");
    }

    @Test
    @SuppressWarnings("unchecked")
    void lateFeeZeroWhenFullyPaid() {
        Bill b = bill("100.00", "100.00", LocalDateTime.now().minusDays(50));
        when(billMapper.selectPage(any(), any())).thenReturn(pageOf(b));
        when(billMapper.selectMaps(any())).thenReturn(List.of());
        when(customerMapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> data = controller.page(1, 10, null, null).getData();
        UrgeController.UrgeRow row = ((List<UrgeController.UrgeRow>) data.get("records")).get(0);

        assertThat(row.getUnpaidAmount()).isEqualByComparingTo("0.00");
        assertThat(row.getLateFee()).isEqualByComparingTo("0.00");
        assertThat(row.getTotalDue()).isEqualByComparingTo("0.00");
    }

    @Test
    @SuppressWarnings("unchecked")
    void lateFeeZeroWhenOverdueDaysZero() {
        Bill b = bill("100.00", "0.00", LocalDateTime.now());
        when(billMapper.selectPage(any(), any())).thenReturn(pageOf(b));
        when(billMapper.selectMaps(any())).thenReturn(List.of());
        when(customerMapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> data = controller.page(1, 10, null, null).getData();
        UrgeController.UrgeRow row = ((List<UrgeController.UrgeRow>) data.get("records")).get(0);

        assertThat(row.getOverdueDays()).isEqualTo(0L);
        assertThat(row.getLateFee()).isEqualByComparingTo("0.00");
        assertThat(row.getTotalDue()).isEqualByComparingTo("100.00");
    }

    @Test
    void pageExposesUrgeConfigKeys() {
        when(billMapper.selectPage(any(), any())).thenReturn(new Page<>());
        when(billMapper.selectMaps(any())).thenReturn(List.of());

        Map<String, Object> data = controller.page(1, 10, null, null).getData();

        Map<String, Object> config = (Map<String, Object>) data.get("config");
        assertThat(config.get("overdueDays")).isEqualTo(30);
        assertThat((BigDecimal) config.get("lateFeeDailyRate")).isEqualByComparingTo("0.001");
        assertThat(config.get("payDeadlineDays")).isEqualTo(15);
    }
}
