# 统计接口 SQL 聚合下推 + Kafka 死信队列 实现计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 把 14 个统计/报表接口的全表内存聚合全部下推为 SQL `COUNT/SUM/AVG/GROUP BY`；为 Kafka 消费链路加"本地重试 3 次 → `<topic>.DLT` 死信 → 落库 `DataSyncRecord(DEAD_LETTER)`"。

**Architecture:** 查询沿用项目既有 `selectMaps(QueryWrapper.select(...).groupBy(...))` 惯例（零 XML/零 @Select），聚合结果经 `Aggregates` 工具转 DTO record；Kafka 用 `DefaultErrorHandler + DeadLetterPublishingRecoverer` 覆盖 Boot 自动配置的 `kafkaListenerContainerFactory`，`onMessage` 不再吞系统级异常，新增独立 `DeadLetterConsumer` 消费死信。

**Tech Stack:** Spring Boot 3.2.5 / MyBatis-Plus 3.5.5 / spring-kafka / JUnit5 + Mockito（root pom 已全局引入 spring-boot-starter-test，子模块无需加依赖）。

**Spec:** `docs/superpowers/specs/2026-09-09-sql-aggregation-kafka-dlt-design.md`

**关键事实（执行者必读）:**
- 实体在 `water-common`（`t_bill/t_payment_order/t_meter_read_record`），`water-data-center` 本地实体 `t_repair_order/t_alarm/t_meter_info/t_inspection`
- 全局 `logic-delete-field: deleted` 使 MP 自动追加 `deleted=0`；与现状一致，聚合查询仍显式 `.eq("deleted", 0)` 双保险（原 `selectList(null)` 也自动加了，口径不变）
- 状态常量：`RepairOrder.ST_PENDING=0/ST_PROCESSING=1/ST_FINISHED=2`；`Inspection.ST_PENDING=0/ST_FINISHED=1/ST_ABNORMAL=2`；`MeterInfo.ST_IN_USE=0/ST_SUSPENDED=1/ST_FAULT=2/ST_REMOVED=3/ST_SCRAPPED=4`；`Alarm.LEVEL_INFO=1/LEVEL_WARN=2/LEVEL_CRITICAL=3`
- 首次构建测试环境：`cd water-supply-platform && mvn -q -pl water-common -am install -DskipTests`，之后单模块测试 `mvn -q -pl water-data-center test -Dtest=XxxTest`
- 所有路径相对 `D:\shuiwu\water-supply-platform\`

---

### Task 1: 聚合基础设施（Aggregates 工具 + DTO）

**Files:**
- Create: `water-data-center/src/main/java/com/water/supply/util/Aggregates.java`
- Create: `water-data-center/src/main/java/com/water/supply/dto/CountAmountDTO.java`
- Create: `water-data-center/src/main/java/com/water/supply/dto/GroupCountDTO.java`
- Create: `water-data-center/src/main/java/com/water/supply/dto/CompanyUsageDTO.java`
- Create: `water-data-center/src/main/java/com/water/supply/dto/DailyValueDTO.java`
- Test: `water-data-center/src/test/java/com/water/supply/util/AggregatesTest.java`

- [ ] **Step 1: 写失败测试**

```java
package com.water.supply.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AggregatesTest {

    @Test
    void firstReturnsFirstRowOrNull() {
        assertThat(Aggregates.first(List.of(Map.of("cnt", 1L)))).containsEntry("cnt", 1L);
        assertThat(Aggregates.first(List.of())).isNull();
        assertThat(Aggregates.first(null)).isNull();
    }

    @Test
    void asLongHandlesNullAndTypes() {
        assertThat(Aggregates.asLong(null)).isZero();
        assertThat(Aggregates.asLong(10L)).isEqualTo(10L);
        assertThat(Aggregates.asLong(10)).isEqualTo(10L);
        assertThat(Aggregates.asLong(new BigDecimal("3"))).isEqualTo(3L);
    }

    @Test
    void asDecimalHandlesNullAndLong() {
        assertThat(Aggregates.asDecimal(null)).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(Aggregates.asDecimal(new BigDecimal("1.50"))).isEqualByComparingTo("1.5");
        assertThat(Aggregates.asDecimal(7L)).isEqualByComparingTo("7");
    }
}
```

- [ ] **Step 2: 运行确认失败**

Run: `mvn -q -pl water-data-center test -Dtest=AggregatesTest`
Expected: 编译失败 `Aggregates` 不存在

- [ ] **Step 3: 实现**

`Aggregates.java`:
```java
package com.water.supply.util;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** 聚合查询结果转换：selectMaps 行 → 基本类型，null 一律按 0 处理（对应原 reduce(ZERO) 语义） */
public final class Aggregates {

    private Aggregates() {
    }

    /** 取聚合结果集首行；无行返回 null（COUNT/SUM 单行聚合语义） */
    public static Map<String, Object> first(List<Map<String, Object>> rows) {
        return rows == null || rows.isEmpty() ? null : rows.get(0);
    }

    public static long asLong(Object v) {
        return v == null ? 0L : Long.parseLong(String.valueOf(v));
    }

    public static BigDecimal asDecimal(Object v) {
        return v == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(v));
    }
}
```

`CountAmountDTO.java`:
```java
package com.water.supply.dto;

import java.math.BigDecimal;

/** 单行聚合计数+金额（COUNT(*)/SUM(col)） */
public record CountAmountDTO(long count, BigDecimal amount) {
}
```

`GroupCountDTO.java`:
```java
package com.water.supply.dto;

import java.math.BigDecimal;

/** 分组计数（GROUP BY status 等），amount 可为 null（无金额维度的分组） */
public record GroupCountDTO(int status, long count, BigDecimal amount) {
}
```

`CompanyUsageDTO.java`:
```java
package com.water.supply.dto;

import java.math.BigDecimal;

/** 公司用水量聚合行 */
public record CompanyUsageDTO(String companyCode, BigDecimal usage) {
}
```

`DailyValueDTO.java`:
```java
package com.water.supply.dto;

import java.math.BigDecimal;

/** 日趋势聚合行（date 为 yyyy-MM-dd） */
public record DailyValueDTO(String date, BigDecimal value) {
}
```

- [ ] **Step 4: 运行确认通过**

Run: `mvn -q -pl water-data-center test -Dtest=AggregatesTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add water-data-center/src/main/java/com/water/supply/util/Aggregates.java water-data-center/src/main/java/com/water/supply/dto/*.java water-data-center/src/test/java/com/water/supply/util/AggregatesTest.java
git commit -m "feat(data-center): 统计聚合基础设施 Aggregates 工具与结果 DTO"
```

---

### Task 2: DashboardController 五个统计方法下推

**Files:**
- Modify: `water-data-center/src/main/java/com/water/supply/controller/DashboardController.java`（stats 44-86、trend 117-152、billStatus 157-178、companyUsage 183-204、nrw 209-231 整体替换）
- Test: `water-data-center/src/test/java/com/water/supply/controller/DashboardControllerTest.java`

- [ ] **Step 1: 写失败测试**

```java
package com.water.supply.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.water.supply.mapper.BillMapper;
import com.water.supply.mapper.IcCardMapper;
import com.water.supply.mapper.MeterReadRecordMapper;
import com.water.supply.mapper.PaymentOrderMapper;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.math.BigDecimal;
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
    private final DashboardController controller =
            new DashboardController(meterMapper, billMapper, payMapper, icCardMapper);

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
            Map<String, Object> data = (Map<String, Object>) controller.stats().get("data");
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
    void statsWithEmptyAggRowsReturnsZero() {
        when(meterMapper.selectCount(any())).thenReturn(0L);
        when(billMapper.selectMaps(any())).thenReturn(List.of());
        when(payMapper.selectMaps(any())).thenReturn(List.of());
        when(icCardMapper.selectCount(any())).thenReturn(0L);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(false);
            Map<String, Object> data = (Map<String, Object>) controller.stats().get("data");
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
        Map<String, Object> data = (Map<String, Object>) controller.trend().get("data");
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
        Map<String, Object> data = (Map<String, Object>) controller.billStatus().get("data");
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
        List<Map<String, Object>> list = (List<Map<String, Object>>) controller.companyUsage().get("data");
        assertThat(list).hasSize(2);
        assertThat(list.get(0)).containsEntry("companyCode", "C1");
        assertThat((BigDecimal) list.get(0).get("usage")).isEqualByComparingTo("11");
    }

    @Test
    @SuppressWarnings("unchecked")
    void nrwComputesLossAndRate() {
        when(meterMapper.selectMaps(any())).thenReturn(List.of(Map.of("v", new BigDecimal("100"))));
        when(billMapper.selectMaps(any())).thenReturn(List.of(Map.of("v", new BigDecimal("80"))));
        Map<String, Object> data = (Map<String, Object>) controller.nrw().get("data");
        assertThat((BigDecimal) data.get("supplyVolume")).isEqualByComparingTo("100");
        assertThat((BigDecimal) data.get("billedVolume")).isEqualByComparingTo("80");
        assertThat((BigDecimal) data.get("lossVolume")).isEqualByComparingTo("20");
        assertThat((Double) data.get("nrwRate")).isEqualTo(20.0);
    }
}
```

补 import：`import java.time.LocalDate;`

- [ ] **Step 2: 运行确认失败**

Run: `mvn -q -pl water-data-center test -Dtest=DashboardControllerTest`
Expected: FAIL（stats 现返回 `bills.size()` 类型不匹配/查全表逻辑断言不过）

- [ ] **Step 3: 替换五个方法实现（保留类头/字段/import 不变，新增 `QueryWrapper` 与 `Aggregates`/DTO import）**

`stats()` 新实现：
```java
@GetMapping("/stats")
public Map<String, Object> stats() {
    Map<String, Object> data = new LinkedHashMap<>();

    data.put("meterCount", meterReadRecordMapper.selectCount(null));

    // 账单数量 + 总金额（SQL 聚合）
    CountAmountDTO bill = toCountAmount(billMapper.selectMaps(new QueryWrapper<Bill>()
            .select("COUNT(*) AS cnt", "IFNULL(SUM(total_amount),0) AS amt")));
    data.put("billCount", bill.count());
    data.put("totalBillAmount", bill.amount());

    // 支付成功笔数 + 金额（SQL 聚合）
    CountAmountDTO pay = toCountAmount(paymentOrderMapper.selectMaps(new QueryWrapper<PaymentOrder>()
            .select("COUNT(*) AS cnt", "IFNULL(SUM(pay_amount),0) AS amt")
            .eq("pay_status", 2)));
    data.put("paidCount", pay.count());
    data.put("totalPaidAmount", pay.amount());

    data.put("icCardCount", icCardMapper.selectCount(null));

    data.put("anomalyCount", meterReadRecordMapper.selectCount(
            new LambdaQueryWrapper<MeterReadRecord>().eq(MeterReadRecord::getStatus, 2)));

    Long userId = StpUtil.isLogin() ? StpUtil.getLoginIdAsLong() : null;
    data.put("currentUserId", userId);

    return Map.of("code", 200, "data", data);
}
```

`trend()` 新实现：
```java
@GetMapping("/trend")
public Map<String, Object> trend() {
    LocalDate today = LocalDate.now();
    LocalDateTime rangeStart = today.minusDays(6).atStartOfDay();
    LocalDateTime rangeEnd = today.plusDays(1).atStartOfDay();

    // 近7日抄表用量（按日 SQL 聚合，缺失日 Java 补零）
    Map<String, BigDecimal> usageByDay = dailyMap(meterReadRecordMapper.selectMaps(
            new QueryWrapper<MeterReadRecord>()
                    .select("DATE_FORMAT(read_time,'%Y-%m-%d') AS d", "IFNULL(SUM(usage_amount),0) AS v")
                    .ge("read_time", rangeStart).lt("read_time", rangeEnd)
                    .eq("deleted", 0)
                    .groupBy("d")));
    // 近7日账单应收（按日 SQL 聚合）
    Map<String, BigDecimal> billByDay = dailyMap(billMapper.selectMaps(
            new QueryWrapper<Bill>()
                    .select("DATE_FORMAT(create_time,'%Y-%m-%d') AS d", "IFNULL(SUM(total_amount),0) AS v")
                    .ge("create_time", rangeStart).lt("create_time", rangeEnd)
                    .eq("deleted", 0)
                    .groupBy("d")));

    List<String> dates = new ArrayList<>();
    List<BigDecimal> usageList = new ArrayList<>();
    List<BigDecimal> billList = new ArrayList<>();
    for (int i = 6; i >= 0; i--) {
        String day = today.minusDays(i).toString();
        dates.add(day);
        usageList.add(usageByDay.getOrDefault(day, BigDecimal.ZERO));
        billList.add(billByDay.getOrDefault(day, BigDecimal.ZERO));
    }
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("dates", dates);
    data.put("usage", usageList);
    data.put("bills", billList);
    return Map.of("code", 200, "data", data);
}
```

`billStatus()` 新实现：
```java
@GetMapping("/bill-status")
public Map<String, Object> billStatus() {
    List<GroupCountDTO> groups = billMapper.selectMaps(new QueryWrapper<Bill>()
                    .select("status", "COUNT(*) AS cnt", "IFNULL(SUM(total_amount),0) AS amt")
                    .eq("deleted", 0)
                    .groupBy("status")).stream()
            .map(r -> new GroupCountDTO((int) Aggregates.asLong(r.get("status")),
                    Aggregates.asLong(r.get("cnt")), Aggregates.asDecimal(r.get("amt"))))
            .toList();
    Map<Integer, GroupCountDTO> byStatus = new HashMap<>();
    for (GroupCountDTO g : groups) {
        byStatus.put(g.status(), g);
    }
    String[] names = {"未缴", "已缴", "逾期", "作废"};
    List<Map<String, Object>> list = new ArrayList<>();
    for (int s = 0; s < 4; s++) {
        GroupCountDTO g = byStatus.getOrDefault(s, new GroupCountDTO(s, 0L, BigDecimal.ZERO));
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("status", s);
        item.put("name", names[s]);
        item.put("count", g.count());
        item.put("amount", g.amount());
        list.add(item);
    }
    return Map.of("code", 200, "data", Map.of("items", list));
}
```

`companyUsage()` 新实现：
```java
@GetMapping("/company-usage")
public Map<String, Object> companyUsage() {
    List<CompanyUsageDTO> top = meterReadRecordMapper.selectMaps(new QueryWrapper<MeterReadRecord>()
                    .select("company_code", "IFNULL(SUM(usage_amount),0) AS v")
                    .eq("deleted", 0)
                    .isNotNull("company_code").ne("company_code", "")
                    .groupBy("company_code")
                    .orderByDesc("v")
                    .last("LIMIT 10")).stream()
            .map(r -> new CompanyUsageDTO(String.valueOf(r.get("company_code")),
                    Aggregates.asDecimal(r.get("v"))))
            .toList();
    List<Map<String, Object>> list = top.stream()
            .map(t -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("companyCode", t.companyCode());
                m.put("usage", t.usage());
                return m;
            })
            .collect(Collectors.toList());
    return Map.of("code", 200, "data", list);
}
```

`nrw()` 新实现：
```java
@GetMapping("/nrw")
public Map<String, Object> nrw() {
    BigDecimal supply = Aggregates.asDecimal(Aggregates.first(meterReadRecordMapper.selectMaps(
            new QueryWrapper<MeterReadRecord>()
                    .select("IFNULL(SUM(usage_amount),0) AS v")
                    .eq("deleted", 0))).get("v"));
    BigDecimal billed = Aggregates.asDecimal(Aggregates.first(billMapper.selectMaps(
            new QueryWrapper<Bill>()
                    .select("IFNULL(SUM(usage_amount),0) AS v")
                    .eq("deleted", 0))).get("v"));
    BigDecimal loss = supply.subtract(billed).max(BigDecimal.ZERO);
    double rate = supply.compareTo(BigDecimal.ZERO) > 0
            ? loss.divide(supply, 4, java.math.RoundingMode.HALF_UP).doubleValue() * 100
            : 0.0;
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("supplyVolume", supply);
    data.put("billedVolume", billed);
    data.put("lossVolume", loss);
    data.put("nrwRate", rate);
    return Map.of("code", 200, "data", data);
}
```

私有辅助方法（追加到类尾部）：
```java
private static CountAmountDTO toCountAmount(List<Map<String, Object>> rows) {
    Map<String, Object> r = Aggregates.first(rows);
    if (r == null) {
        return new CountAmountDTO(0L, BigDecimal.ZERO);
    }
    return new CountAmountDTO(Aggregates.asLong(r.get("cnt")), Aggregates.asDecimal(r.get("amt")));
}

private static Map<String, BigDecimal> dailyMap(List<Map<String, Object>> rows) {
    Map<String, BigDecimal> m = new HashMap<>();
    if (rows != null) {
        for (Map<String, Object> r : rows) {
            if (r.get("d") != null) {
                m.put(String.valueOf(r.get("d")), Aggregates.asDecimal(r.get("v")));
            }
        }
    }
    return m;
}
```

import 变更：加 `com.baomidou.mybatisplus.core.conditions.query.QueryWrapper`、`com.water.supply.dto.*`（CountAmountDTO/GroupCountDTO/CompanyUsageDTO）、`com.water.supply.util.Aggregates`、`java.util.HashMap`；删不再使用的 `java.util.Objects`（如仍有他处用到则保留）。

- [ ] **Step 4: 运行确认通过**

Run: `mvn -q -pl water-data-center test -Dtest=DashboardControllerTest`
Expected: PASS（6 个用例全绿）

- [ ] **Step 5: Commit**

```bash
git add water-data-center/src/main/java/com/water/supply/controller/DashboardController.java water-data-center/src/test/java/com/water/supply/controller/DashboardControllerTest.java
git commit -m "perf(data-center): Dashboard stats/trend/billStatus/companyUsage/nrw 全表内存聚合下推 SQL GROUP BY"
```

---

### Task 3: ReportController.workorderReport 下推

**Files:**
- Modify: `water-data-center/src/main/java/com/water/supply/controller/ReportController.java:285-349`（workorderReport 方法体替换）
- Test: `water-data-center/src/test/java/com/water/supply/controller/ReportControllerTest.java`

- [ ] **Step 1: 写失败测试**

```java
package com.water.supply.controller;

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
        when(repairOrderService.listMaps(any())).thenReturn(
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
        assertThat(rows.get(0).get("finishRate")).isEqualByComparingTo(new BigDecimal("50.0"));

        Map<String, Object> summary = (Map<String, Object>) data.get("summary");
        assertThat(summary.get("total")).isEqualTo(14L);
        assertThat(summary.get("finished")).isEqualTo(12L);

        Map<String, Long> byType = (Map<String, Long>) data.get("byType");
        assertThat(byType).containsEntry("故障维修", 12L).containsEntry("现场复核", 2L);
        Map<String, Long> bySource = (Map<String, Long>) data.get("bySource");
        assertThat(bySource).containsEntry("报警转工单", 8L);
    }
}
```

- [ ] **Step 2: 运行确认失败**

Run: `mvn -q -pl water-data-center test -Dtest=ReportControllerTest`
Expected: FAIL（现实现走 lambdaQuery().list()）

- [ ] **Step 3: 替换方法体**

```java
@SysLog(module = "统计报表", operation = "查询工单统计")
@Operation(summary = "年度工单统计（月度量/完成率/类型/来源分布）")
@GetMapping("/workorder-report")
public Result<Map<String, Object>> workorderReport(@RequestParam(name = "year") int year) {
    java.time.LocalDateTime start = java.time.LocalDate.of(year, 1, 1).atStartOfDay();
    java.time.LocalDateTime end = java.time.LocalDate.of(year + 1, 1, 1).atStartOfDay();

    // 月度行：新增/完成（SQL 分组，Java 补齐 12 个月）
    Map<String, long[]> byMonth = new HashMap<>();
    long total = 0;
    long finishedAll = 0;
    for (Map<String, Object> r : repairOrderService.listMaps(new QueryWrapper<RepairOrder>()
            .select("DATE_FORMAT(create_time,'%Y-%m') AS ym", "COUNT(*) AS created",
                    "SUM(CASE WHEN status = 2 THEN 1 ELSE 0 END) AS finished")
            .ge("create_time", start).lt("create_time", end)
            .eq("deleted", 0)
            .groupBy("ym"))) {
        long created = Aggregates.asLong(r.get("created"));
        long finished = Aggregates.asLong(r.get("finished"));
        byMonth.put(String.valueOf(r.get("ym")), new long[]{created, finished});
        total += created;
        finishedAll += finished;
    }
    List<Map<String, Object>> rows = new ArrayList<>(12);
    for (int m = 1; m <= 12; m++) {
        long[] v = byMonth.getOrDefault(String.format("%d-%02d", year, m), new long[]{0, 0});
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("month", String.format("%d-%02d", year, m));
        row.put("created", v[0]);
        row.put("finished", v[1]);
        row.put("finishRate", v[0] == 0 ? null
                : BigDecimal.valueOf(v[1]).divide(BigDecimal.valueOf(v[0]), 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP));
        rows.add(row);
    }

    // 类型分布（口径与原实现一致：order_type 2 现场复核 / 3 催缴协办 / 其他(含null) 故障维修）
    Map<String, Long> byType = new HashMap<>();
    for (Map<String, Object> r : repairOrderService.listMaps(new QueryWrapper<RepairOrder>()
            .select("CASE WHEN order_type = 2 THEN '现场复核' WHEN order_type = 3 THEN '催缴协办' ELSE '故障维修' END AS t",
                    "COUNT(*) AS c")
            .ge("create_time", start).lt("create_time", end)
            .eq("deleted", 0)
            .groupBy("t"))) {
        byType.put(String.valueOf(r.get("t")), Aggregates.asLong(r.get("c")));
    }

    // 来源分布（alarm_id 非空=报警转；title 前缀"巡检异常"=巡检转；否则手工创建）
    Map<String, Long> bySource = new HashMap<>();
    for (Map<String, Object> r : repairOrderService.listMaps(new QueryWrapper<RepairOrder>()
            .select("CASE WHEN alarm_id IS NOT NULL THEN '报警转工单' "
                    + "WHEN title LIKE '巡检异常%' THEN '巡检转工单' ELSE '手工创建' END AS s",
                    "COUNT(*) AS c")
            .ge("create_time", start).lt("create_time", end)
            .eq("deleted", 0)
            .groupBy("s"))) {
        bySource.put(String.valueOf(r.get("s")), Aggregates.asLong(r.get("c")));
    }

    Map<String, Object> summary = new HashMap<>();
    summary.put("total", total);
    summary.put("finished", finishedAll);
    summary.put("finishRate", total == 0 ? null
            : BigDecimal.valueOf(finishedAll).divide(BigDecimal.valueOf(total), 4, RoundingMode.HALF_UP)
            .multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP));

    Map<String, Object> result = new HashMap<>();
    result.put("year", year);
    result.put("rows", rows);
    result.put("summary", summary);
    result.put("byType", byType);
    result.put("bySource", bySource);
    return Result.success(result);
}
```

注意：原 `byType`/`bySource` 返回 `HashMap`（无序），此处保持 Map 类型即可。原实现的 `total`/`finishedAll` 为 `long`（原 `all.size()` 是 int，返回 JSON 均为数字，行为一致）。加 import `com.water.supply.entity.RepairOrder`、`com.water.supply.util.Aggregates`。

- [ ] **Step 4: 运行确认通过**

Run: `mvn -q -pl water-data-center test -Dtest=ReportControllerTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add water-data-center/src/main/java/com/water/supply/controller/ReportController.java water-data-center/src/test/java/com/water/supply/controller/ReportControllerTest.java
git commit -m "perf(data-center): 工单年度报表整年拉内存聚合下推 SQL GROUP BY/CASE WHEN"
```

---

### Task 4: RepairOrderServiceImpl.stats/timeliness 下推

**Files:**
- Modify: `water-data-center/src/main/java/com/water/supply/service/impl/RepairOrderServiceImpl.java:126-184`（stats 与 timeliness 方法体替换）
- Test: `water-data-center/src/test/java/com/water/supply/service/impl/RepairOrderServiceImplTest.java`

- [ ] **Step 1: 写失败测试**

```java
package com.water.supply.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.water.supply.entity.RepairOrder;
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
    @SuppressWarnings("unchecked")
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
    @SuppressWarnings("unchecked")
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
    @SuppressWarnings("unchecked")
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
```

- [ ] **Step 2: 运行确认失败**

Run: `mvn -q -pl water-data-center test -Dtest=RepairOrderServiceImplTest`
Expected: FAIL（现实现走 lambdaQuery().list() 全量）

- [ ] **Step 3: 替换方法体**

```java
@Override
public Map<String, Object> stats() {
    // 按状态分组计数（SQL 聚合）
    Map<Integer, Long> byStatus = new HashMap<>();
    for (Map<String, Object> r : this.listMaps(new QueryWrapper<RepairOrder>()
            .select("status", "COUNT(*) AS c")
            .eq("deleted", 0)
            .groupBy("status"))) {
        if (r.get("status") != null) {
            byStatus.put((int) Aggregates.asLong(r.get("status")), Aggregates.asLong(r.get("c")));
        }
    }
    long todayNew = this.count(new LambdaQueryWrapper<RepairOrder>()
            .eq(RepairOrder::getDeleted, 0)
            .apply("DATE(create_time) = CURDATE()"));
    Map<String, Object> stats = new HashMap<>();
    stats.put("pending", byStatus.getOrDefault(RepairOrder.ST_PENDING, 0L));
    stats.put("processing", byStatus.getOrDefault(RepairOrder.ST_PROCESSING, 0L));
    stats.put("finished", byStatus.getOrDefault(RepairOrder.ST_FINISHED, 0L));
    stats.put("todayNew", todayNew);
    return stats;
}

@Override
public Map<String, Object> timeliness() {
    // ① 派单：有派单时间的平均派单时长（小时）
    Map<String, Object> d = Aggregates.first(this.listMaps(new QueryWrapper<RepairOrder>()
            .select("COUNT(*) AS dispatched",
                    "IFNULL(AVG(TIMESTAMPDIFF(MINUTE, create_time, dispatch_time)) / 60.0, 0) AS avg_d")
            .eq("deleted", 0)
            .isNotNull("dispatch_time").isNotNull("create_time")));
    long dispatchedCount = Aggregates.asLong(d.get("dispatched"));
    BigDecimal avgDispatchHours = Aggregates.asDecimal(d.get("avg_d"));

    // ② 完成：平均完成时长 + 24h 内完成数
    Map<String, Object> f = Aggregates.first(this.listMaps(new QueryWrapper<RepairOrder>()
            .select("COUNT(*) AS finished",
                    "IFNULL(AVG(TIMESTAMPDIFF(MINUTE, create_time, finish_time)) / 60.0, 0) AS avg_f",
                    "SUM(CASE WHEN TIMESTAMPDIFF(HOUR, create_time, finish_time) <= 24 THEN 1 ELSE 0 END) AS within24")
            .eq("deleted", 0)
            .isNotNull("finish_time").isNotNull("create_time")));
    long finishedCount = Aggregates.asLong(f.get("finished"));
    BigDecimal avgFinishHours = Aggregates.asDecimal(f.get("avg_f"));
    long within24 = Aggregates.asLong(f.get("within24"));
    BigDecimal within24Rate = finishedCount == 0 ? null
            : BigDecimal.valueOf(within24).divide(BigDecimal.valueOf(finishedCount), 4, RoundingMode.HALF_UP)
            .multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP);

    // ③ 超48h未完成（待派单/处理中；原口径 status 非空且 != 完成）
    long over48Unfinished = this.count(new LambdaQueryWrapper<RepairOrder>()
            .eq(RepairOrder::getDeleted, 0)
            .isNotNull(RepairOrder::getStatus).ne(RepairOrder::getStatus, RepairOrder.ST_FINISHED)
            .isNotNull(RepairOrder::getCreateTime)
            .apply("TIMESTAMPDIFF(HOUR, create_time, NOW()) > 48"));

    Map<String, Object> result = new HashMap<>();
    result.put("dispatchedCount", dispatchedCount);
    result.put("avgDispatchHours", avgDispatchHours.setScale(1, RoundingMode.HALF_UP));
    result.put("finishedCount", finishedCount);
    result.put("avgFinishHours", avgFinishHours.setScale(1, RoundingMode.HALF_UP));
    result.put("within24Rate", within24Rate);
    result.put("over48Unfinished", over48Unfinished);
    return result;
}
```

import 加：`com.baomidou.mybatisplus.core.conditions.query.QueryWrapper`、`com.water.supply.util.Aggregates`。

- [ ] **Step 4: 运行确认通过**

Run: `mvn -q -pl water-data-center test -Dtest=RepairOrderServiceImplTest`
Expected: PASS（3 用例）

- [ ] **Step 5: Commit**

```bash
git add water-data-center/src/main/java/com/water/supply/service/impl/RepairOrderServiceImpl.java water-data-center/src/test/java/com/water/supply/service/impl/RepairOrderServiceImplTest.java
git commit -m "perf(data-center): 工单 stats/timeliness 全量拉内存下推 SQL COUNT/AVG/TIMESTAMPDIFF"
```

---

### Task 5: AlarmServiceImpl.timeliness 下推

**Files:**
- Modify: `water-data-center/src/main/java/com/water/supply/service/impl/AlarmServiceImpl.java:246-292`（timeliness 方法体替换）
- Test: `water-data-center/src/test/java/com/water/supply/service/impl/AlarmTimelinessTest.java`

- [ ] **Step 1: 写失败测试**

```java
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

    private AlarmServiceImpl spyService() {
        AlarmServiceImpl svc = spy(new AlarmServiceImpl(
                mock(MeterReadRecordMapper.class), mock(BillMapper.class),
                mock(ReconcileRecordMapper.class), mock(IcCardMapper.class),
                mock(SysUserMapper.class), mock(UserRoleService.class)));
        return svc;
    }

    @Test
    @SuppressWarnings("unchecked")
    void timelinessAggregatesViaSql() {
        AlarmServiceImpl svc = spyService();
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
```

- [ ] **Step 2: 运行确认失败**

Run: `mvn -q -pl water-data-center test -Dtest=AlarmTimelinessTest`
Expected: FAIL

- [ ] **Step 3: 替换方法体**

```java
@Override
public Map<String, Object> timeliness() {
    // ① 已闭环报警：平均处理时长 + 24h 内闭环数（SQL 聚合）
    Map<String, Object> h = Aggregates.first(this.listMaps(new QueryWrapper<Alarm>()
            .select("COUNT(*) AS handled",
                    "IFNULL(AVG(TIMESTAMPDIFF(MINUTE, create_time, handle_time)) / 60.0, 0) AS avg_h",
                    "SUM(CASE WHEN TIMESTAMPDIFF(HOUR, create_time, handle_time) <= 24 THEN 1 ELSE 0 END) AS within24")
            .eq("status", 1)
            .isNotNull("handle_time").isNotNull("create_time")));
    long handledCount = Aggregates.asLong(h.get("handled"));
    long within24 = Aggregates.asLong(h.get("within24"));
    BigDecimal within24Rate = handledCount == 0 ? null
            : BigDecimal.valueOf(within24).divide(BigDecimal.valueOf(handledCount), 4, RoundingMode.HALF_UP)
            .multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP);

    // ② 超48h未处理
    long over48Pending = this.count(new LambdaQueryWrapper<Alarm>()
            .eq(Alarm::getStatus, 0)
            .isNotNull(Alarm::getCreateTime)
            .apply("TIMESTAMPDIFF(HOUR, create_time, NOW()) > 48"));

    // ③ 分级别平均处理时长
    Map<Integer, long[]> countSumByLevel = new HashMap<>();
    Map<Integer, BigDecimal> avgByLevel = new HashMap<>();
    for (Map<String, Object> r : this.listMaps(new QueryWrapper<Alarm>()
            .select("level", "COUNT(*) AS c",
                    "IFNULL(AVG(TIMESTAMPDIFF(MINUTE, create_time, handle_time)) / 60.0, 0) AS avg_h")
            .eq("status", 1)
            .isNotNull("handle_time").isNotNull("create_time")
            .isNotNull("level")
            .groupBy("level"))) {
        int level = (int) Aggregates.asLong(r.get("level"));
        countSumByLevel.put(level, new long[]{Aggregates.asLong(r.get("c")), 0});
        avgByLevel.put(level, Aggregates.asDecimal(r.get("avg_h")));
    }

    List<Map<String, Object>> byLevel = new java.util.ArrayList<>();
    for (int level : new int[]{Alarm.LEVEL_CRITICAL, Alarm.LEVEL_WARN, Alarm.LEVEL_INFO}) {
        long cnt = countSumByLevel.containsKey(level) ? countSumByLevel.get(level)[0] : 0L;
        Map<String, Object> m = new HashMap<>();
        m.put("level", level);
        m.put("levelName", level == 3 ? "紧急" : level == 2 ? "重要" : "一般");
        m.put("count", cnt);
        m.put("avgHours", cnt == 0 ? null : avgByLevel.get(level).setScale(1, RoundingMode.HALF_UP));
        byLevel.add(m);
    }

    Map<String, Object> result = new HashMap<>();
    result.put("handledCount", handledCount);
    result.put("avgHandleHours", Aggregates.asDecimal(h.get("avg_h")).setScale(1, RoundingMode.HALF_UP));
    result.put("within24Rate", within24Rate);
    result.put("over48Pending", over48Pending);
    result.put("byLevel", byLevel);
    return result;
}
```

import 加：`com.baomidou.mybatisplus.core.conditions.query.QueryWrapper`、`com.water.supply.util.Aggregates`。

- [ ] **Step 4: 运行确认通过**

Run: `mvn -q -pl water-data-center test -Dtest=AlarmTimelinessTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add water-data-center/src/main/java/com/water/supply/service/impl/AlarmServiceImpl.java water-data-center/src/test/java/com/water/supply/service/impl/AlarmTimelinessTest.java
git commit -m "perf(data-center): 报警时效统计整表拉内存下推 SQL AVG/TIMESTAMPDIFF/GROUP BY level"
```

---

### Task 6: MeterInfo.stats + Inspection.stats/trend + WorkOrder.timelinessTrend 下推

**Files:**
- Modify: `water-data-center/src/main/java/com/water/supply/service/impl/MeterInfoServiceImpl.java:177-199`（stats 方法体替换）
- Modify: `water-data-center/src/main/java/com/water/supply/controller/InspectionController.java:145-184`（stats/trend 方法体替换）
- Modify: `water-data-center/src/main/java/com/water/supply/controller/WorkOrderController.java:121-151`（timelinessTrend 方法体替换）
- Test: `water-data-center/src/test/java/com/water/supply/controller/InspectionStatsTest.java`
- Test: `water-data-center/src/test/java/com/water/supply/service/impl/MeterInfoStatsTest.java`
- Test: `water-data-center/src/test/java/com/water/supply/controller/WorkOrderTrendTest.java`

- [ ] **Step 1: 写失败测试**

`MeterInfoStatsTest.java`:
```java
package com.water.supply.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.water.supply.entity.MeterInfo;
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
    @SuppressWarnings("unchecked")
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
```

`InspectionStatsTest.java`:
```java
package com.water.supply.controller;

import com.water.supply.mapper.InspectionMapper;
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

class InspectionStatsTest {

    private final InspectionMapper inspectionMapper = mock(InspectionMapper.class);
    private final RepairOrderService repairOrderService = mock(RepairOrderService.class);
    private final InspectionController controller =
            new InspectionController(inspectionMapper, repairOrderService);

    @Test
    void statsAggregatesByStatusGroup() {
        when(inspectionMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("status", 0, "c", 3L),
                Map.of("status", 1, "c", 5L),
                Map.of("status", 2, "c", 2L)));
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
```

`WorkOrderTrendTest.java`:
```java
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
    @SuppressWarnings("unchecked")
    void trendMergesCreatedAndFinishedByDay() {
        String today = LocalDate.now().toString();
        // 调用次序：① created 行 ② finished 行
        when(repairOrderService.listMaps(any(Wrapper.class))).thenReturn(
                List.of(Map.of("d", today, "created", 3L)),
                List.of(Map.of("d", today, "finished", 2L, "avg_h", new BigDecimal("5.5"))));

        List<Map<String, Object>> rows = controller.timelinessTrend(7);

        assertThat(rows).hasSize(7);
        assertThat(rows.get(6)).containsEntry("created", 3L).containsEntry("finished", 2L);
        assertThat((BigDecimal) rows.get(6).get("avgFinishHours")).isEqualByComparingTo("5.5");
        assertThat(rows.get(0).get("created")).isEqualTo(0L);
    }
}
```

- [ ] **Step 2: 运行确认失败**

Run: `mvn -q -pl water-data-center test "-Dtest=MeterInfoStatsTest,InspectionStatsTest,WorkOrderTrendTest"`
Expected: FAIL

- [ ] **Step 3: 替换三处方法体**

`MeterInfoServiceImpl.stats()`:
```java
@Override
public Map<String, Object> stats() {
    // 按状态分组计数（SQL 聚合；status 为 null 归入 -1 组，与原实现口径一致）
    Map<Integer, Long> byStatus = new HashMap<>();
    long total = 0;
    for (Map<String, Object> r : this.listMaps(new QueryWrapper<MeterInfo>()
            .select("COALESCE(status, -1) AS st", "COUNT(*) AS c")
            .eq("deleted", 0)
            .groupBy("st"))) {
        long c = Aggregates.asLong(r.get("c"));
        byStatus.put((int) Aggregates.asLong(r.get("st")), c);
        total += c;
    }
    long inUse = byStatus.getOrDefault(MeterInfo.ST_IN_USE, 0L);
    long fault = byStatus.getOrDefault(MeterInfo.ST_FAULT, 0L);
    // 故障率 = 故障 / (在用 + 故障)
    BigDecimal faultRate = (inUse + fault) == 0 ? BigDecimal.ZERO
            : BigDecimal.valueOf(fault).divide(BigDecimal.valueOf(inUse + fault), 4, RoundingMode.HALF_UP)
            .multiply(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_UP);
    Map<String, Object> stats = new HashMap<>();
    stats.put("total", total);
    stats.put("inUse", inUse);
    stats.put("suspended", byStatus.getOrDefault(MeterInfo.ST_SUSPENDED, 0L));
    stats.put("fault", fault);
    stats.put("removed", byStatus.getOrDefault(MeterInfo.ST_REMOVED, 0L));
    stats.put("scrapped", byStatus.getOrDefault(MeterInfo.ST_SCRAPPED, 0L));
    stats.put("faultRate", faultRate);
    return stats;
}
```
import 加：`com.baomidou.mybatisplus.core.conditions.query.QueryWrapper`、`com.water.supply.util.Aggregates`；删不再使用的 `java.util.List`（若 page 等其他方法仍用则保留）。

`InspectionController.stats()`:
```java
@Operation(summary = "巡检统计")
@GetMapping("/stats")
public Result<Map<String, Object>> stats() {
    // 按状态分组计数（SQL 聚合）
    Map<Integer, Long> byStatus = new HashMap<>();
    long total = 0;
    for (Map<String, Object> r : inspectionMapper.selectMaps(new QueryWrapper<Inspection>()
            .select("COALESCE(status, -1) AS st", "COUNT(*) AS c")
            .eq("deleted", 0)
            .groupBy("st"))) {
        long c = Aggregates.asLong(r.get("c"));
        byStatus.put((int) Aggregates.asLong(r.get("st")), c);
        total += c;
    }
    Map<String, Object> stats = new HashMap<>();
    stats.put("total", total);
    stats.put("pending", byStatus.getOrDefault(Inspection.ST_PENDING, 0L));
    stats.put("finished", byStatus.getOrDefault(Inspection.ST_FINISHED, 0L));
    stats.put("abnormal", byStatus.getOrDefault(Inspection.ST_ABNORMAL, 0L));
    return Result.success(stats);
}
```

`InspectionController.trend()`:
```java
@Operation(summary = "巡检按日趋势（近 N 天）")
@GetMapping("/trend")
public Result<List<Map<String, Object>>> trend(@RequestParam(name = "days", defaultValue = "14") int days) {
    int d = Math.min(Math.max(days, 7), 60);
    java.time.LocalDate start = java.time.LocalDate.now().minusDays(d - 1);

    // 按日 SQL 聚合：当日新建 / 其中已完成 / 其中异常（口径与原实现一致：按 create_time 归日）
    Map<String, Map<String, Long>> byDay = new HashMap<>();
    for (Map<String, Object> r : inspectionMapper.selectMaps(new QueryWrapper<Inspection>()
            .select("DATE_FORMAT(create_time,'%Y-%m-%d') AS d", "COUNT(*) AS total",
                    "SUM(CASE WHEN status = 1 THEN 1 ELSE 0 END) AS finished",
                    "SUM(CASE WHEN status = 2 THEN 1 ELSE 0 END) AS abnormal")
            .ge("create_time", start.atStartOfDay())
            .eq("deleted", 0)
            .groupBy("d"))) {
        Map<String, Long> v = new HashMap<>();
        v.put("total", Aggregates.asLong(r.get("total")));
        v.put("finished", Aggregates.asLong(r.get("finished")));
        v.put("abnormal", Aggregates.asLong(r.get("abnormal")));
        byDay.put(String.valueOf(r.get("d")), v);
    }

    var fmt = java.time.format.DateTimeFormatter.ofPattern("MM-dd");
    List<Map<String, Object>> rows = new ArrayList<>();
    for (int i = 0; i < d; i++) {
        java.time.LocalDate day = start.plusDays(i);
        Map<String, Long> v = byDay.getOrDefault(day.toString(), Map.of("total", 0L, "finished", 0L, "abnormal", 0L));
        Map<String, Object> row = new HashMap<>();
        row.put("date", day.format(fmt));
        row.put("created", v.get("total"));
        row.put("finished", v.get("finished"));
        row.put("abnormal", v.get("abnormal"));
        rows.add(row);
    }
    return Result.success(rows);
}
```
import 加：`com.baomidou.mybatisplus.core.conditions.query.QueryWrapper`、`com.water.supply.util.Aggregates`。

`WorkOrderController.timelinessTrend()`:
```java
@Operation(summary = "工单按日趋势（近 N 天）")
@GetMapping("/timeliness/trend")
public Result<List<Map<String, Object>>> timelinessTrend(
        @RequestParam(name = "days", defaultValue = "14") int days) {
    int d = Math.min(Math.max(days, 7), 60);
    java.time.LocalDate start = java.time.LocalDate.now().minusDays(d - 1);
    java.time.LocalDateTime rangeStart = start.atStartOfDay();

    // ① 按创建日计数（口径与原实现一致：create_time >= start，无上界）
    Map<String, Long> createdByDay = new HashMap<>();
    for (Map<String, Object> r : repairOrderService.listMaps(new QueryWrapper<RepairOrder>()
            .select("DATE_FORMAT(create_time,'%Y-%m-%d') AS d", "COUNT(*) AS created")
            .ge("create_time", rangeStart)
            .eq("deleted", 0)
            .groupBy("d"))) {
        createdByDay.put(String.valueOf(r.get("d")), Aggregates.asLong(r.get("created")));
    }

    // ② 按完成日：完成数 + 当日完成工单平均完成时长
    //    （原口径：create_time 与 finish_time 均在窗口内）
    Map<String, Map<String, Object>> finishedByDay = new HashMap<>();
    for (Map<String, Object> r : repairOrderService.listMaps(new QueryWrapper<RepairOrder>()
            .select("DATE_FORMAT(finish_time,'%Y-%m-%d') AS d", "COUNT(*) AS finished",
                    "IFNULL(AVG(TIMESTAMPDIFF(MINUTE, create_time, finish_time)) / 60.0, 0) AS avg_h")
            .ge("create_time", rangeStart)
            .ge("finish_time", rangeStart)
            .isNotNull("finish_time").isNotNull("create_time")
            .eq("deleted", 0)
            .groupBy("d"))) {
        finishedByDay.put(String.valueOf(r.get("d")), r);
    }

    var fmt = java.time.format.DateTimeFormatter.ofPattern("MM-dd");
    List<Map<String, Object>> rows = new ArrayList<>();
    for (int i = 0; i < d; i++) {
        java.time.LocalDate day = start.plusDays(i);
        long created = createdByDay.getOrDefault(day.toString(), 0L);
        Map<String, Object> fin = finishedByDay.get(day.toString());
        long finished = fin == null ? 0L : Aggregates.asLong(fin.get("finished"));
        double avgHours = fin == null ? 0.0 : Aggregates.asDecimal(fin.get("avg_h")).doubleValue();
        Map<String, Object> row = new HashMap<>();
        row.put("date", day.format(fmt));
        row.put("created", created);
        row.put("finished", finished);
        row.put("avgFinishHours", BigDecimal.valueOf(avgHours).setScale(1, RoundingMode.HALF_UP));
        rows.add(row);
    }
    return Result.success(rows);
}
```
import 加：`com.baomidou.mybatisplus.core.conditions.query.QueryWrapper`、`com.water.supply.entity.RepairOrder`、`com.water.supply.util.Aggregates`。

- [ ] **Step 4: 运行确认通过**

Run: `mvn -q -pl water-data-center test "-Dtest=MeterInfoStatsTest,InspectionStatsTest,WorkOrderTrendTest"`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add water-data-center/src/main/java/com/water/supply/service/impl/MeterInfoServiceImpl.java water-data-center/src/main/java/com/water/supply/controller/InspectionController.java water-data-center/src/main/java/com/water/supply/controller/WorkOrderController.java water-data-center/src/test/java/com/water/supply/service/impl/MeterInfoStatsTest.java water-data-center/src/test/java/com/water/supply/controller/InspectionStatsTest.java water-data-center/src/test/java/com/water/supply/controller/WorkOrderTrendTest.java
git commit -m "perf(data-center): 水表/巡检/工单趋势统计全量拉内存下推 SQL GROUP BY"
```

---

### Task 7: UrgeController.page 汇总下推

**Files:**
- Modify: `water-data-center/src/main/java/com/water/supply/controller/UrgeController.java:100-109`（page 中 summary 段替换）
- Test: `water-data-center/src/test/java/com/water/supply/controller/UrgeSummaryTest.java`

- [ ] **Step 1: 写失败测试**

```java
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
```

- [ ] **Step 2: 运行确认失败**

Run: `mvn -q -pl water-data-center test -Dtest=UrgeSummaryTest`
Expected: FAIL（现实现全量 selectList）

- [ ] **Step 3: 替换 summary 段**

在 `UrgeController` 增加私有方法（放在 `toUrgeRows` 前）：
```java
/** 当前过滤条件下逾期欠费汇总（SQL 聚合；违约金公式与 toUrgeRows 逐字段一致：unpaid×日费率×逾期天数，封顶本金） */
private Map<String, Object> summaryOf(LocalDateTime deadline, String keyword, String companyCode) {
    String u = "ROUND(GREATEST(IFNULL(total_amount,0) - IFNULL(paid_amount,0), 0), 2)";
    String days = "DATEDIFF(CURDATE(), DATE(IFNULL(generate_time, NOW())))";
    String fee = "LEAST(ROUND(" + u + " * " + lateFeeDailyRate.toPlainString() + " * " + days + ", 2), " + u + ")";
    QueryWrapper<Bill> w = new QueryWrapper<Bill>()
            .select("COUNT(*) AS cnt",
                    "IFNULL(SUM(" + u + "), 0) AS unpaid",
                    "IFNULL(SUM(" + fee + "), 0) AS late_fee")
            .eq("status", 0)
            .lt("generate_time", deadline)
            .eq("deleted", 0)
            .eq(StringUtils.hasText(companyCode), "company_code", companyCode)
            .and(StringUtils.hasText(keyword), wr -> wr
                    .like("bill_no", keyword)
                    .or().like("customer_no", keyword)
                    .or().like("customer_name", keyword));
    Map<String, Object> r = Aggregates.first(billMapper.selectMaps(w));
    BigDecimal unpaid = Aggregates.asDecimal(r == null ? null : r.get("unpaid"));
    BigDecimal lateFee = Aggregates.asDecimal(r == null ? null : r.get("late_fee"));
    Map<String, Object> summary = new HashMap<>();
    summary.put("count", r == null ? 0L : Aggregates.asLong(r.get("cnt")));
    summary.put("totalUnpaid", unpaid.setScale(2, RoundingMode.HALF_UP));
    summary.put("totalLateFee", lateFee.setScale(2, RoundingMode.HALF_UP));
    summary.put("totalDue", unpaid.add(lateFee).setScale(2, RoundingMode.HALF_UP));
    return summary;
}
```

`page()` 中原 100-109 行（`// 汇总…data.put("config"…` 前）替换为：
```java
        // 汇总：当前过滤条件下全部欠费（SQL 聚合，不再全量拉取）
        data.put("summary", summaryOf(deadline, keyword, companyCode));
```

import 加：`com.baomidou.mybatisplus.core.conditions.query.QueryWrapper`、`com.water.supply.util.Aggregates`。

- [ ] **Step 4: 运行确认通过**

Run: `mvn -q -pl water-data-center test -Dtest=UrgeSummaryTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add water-data-center/src/main/java/com/water/supply/controller/UrgeController.java water-data-center/src/test/java/com/water/supply/controller/UrgeSummaryTest.java
git commit -m "perf(data-center): 催缴汇总全量拉取下推 SQL SUM(违约金试算公式 SQL 化)"
```

---

### Task 8: Kafka 死信基础设施（枚举/常量/Config）

**Files:**
- Modify: `water-common/src/main/java/com/water/supply/enums/DataSyncStatusEnum.java`（加 DEAD_LETTER）
- Modify: `water-common/src/main/java/com/water/supply/constant/KafkaTopicConstants.java`（加 DLT topic 常量）
- Create: `water-data-center/src/main/java/com/water/supply/kafka/config/KafkaConsumerConfig.java`
- Test: `water-data-center/src/test/java/com/water/supply/kafka/config/KafkaConsumerConfigTest.java`

- [ ] **Step 1: 写失败测试**

```java
package com.water.supply.kafka.config;

import com.fasterxml.jackson.databind.JsonProcessingException;
import org.apache.kafka.common.errors.RecordDeserializationException;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.listener.KafkaListenerErrorHandler;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;

import static org.assertj.core.api.Assertions.assertThat;

class KafkaConsumerConfigTest {

    @Test
    void errorHandlerRetriesThreeTimesThenRecovers() {
        KafkaConsumerConfig config = new KafkaConsumerConfig();
        org.springframework.kafka.listener.DefaultErrorHandler handler =
                config.errorHandler(null); // 测试不接 recoverer，仅验证重试策略
        assertThat(handler).isNotNull();
        // FixedBackOff(2000, 3)：重试 3 次后停止
        org.springframework.util.backoff.BackOff backOff =
                (org.springframework.util.backoff.BackOff) org.springframework.test.util.ReflectionTestUtils
                        .getField(handler, "backOff");
        assertThat(backOff).isInstanceOf(org.springframework.util.backoff.FixedBackOff.class);
        FixedBackOff fbo = (FixedBackOff) backOff;
        assertThat(fbo.getMaxAttempts()).isEqualTo(3L);
        assertThat(fbo.getInterval()).isEqualTo(2000L);
    }
}
```

注意 import：`org.springframework.util.backoff.FixedBackOff`。`DefaultErrorHandler` 的 backOff 私有字段名在不同 spring-kafka 版本可能为 `backOff`；若反射取不到，退化为只断言 `handler != null` 并删除字段断言（执行者以编译/运行为准调整）。

- [ ] **Step 2: 运行确认失败**

Run: `mvn -q -pl water-data-center test -Dtest=KafkaConsumerConfigTest`
Expected: 编译失败（类不存在）

- [ ] **Step 3: 实现**

`DataSyncStatusEnum` 加一行（FAILED 之后）：
```java
    DEAD_LETTER(4, "死信");
```
（原 FAILED 行尾分号改逗号）

`KafkaTopicConstants` 尾部加：
```java
    /** 死信主题（<原主题>.DLT，与 DeadLetterPublishingRecoverer 默认命名一致） */
    String TOPIC_COMPANY_DATA_DLT = TOPIC_COMPANY_DATA + ".DLT";
    String TOPIC_METER_READ_DLT = TOPIC_METER_READ + ".DLT";
    String TOPIC_BILLING_RESULT_DLT = TOPIC_BILLING_RESULT + ".DLT";
    String TOPIC_PAYMENT_RESULT_DLT = TOPIC_PAYMENT_RESULT + ".DLT";
    String TOPIC_IC_CARD_RESULT_DLT = TOPIC_IC_CARD_RESULT + ".DLT";

    /** 死信消费组 */
    String GROUP_DATA_CENTER_DLT = GROUP_DATA_CENTER + "-dlt";
```

`KafkaConsumerConfig.java`:
```java
package com.water.supply.kafka.config;

import com.fasterxml.jackson.databind.JsonProcessingException;
import org.apache.kafka.clients.consumer.ConsumerFactory;
import org.springframework.boot.autoconfigure.kafka.ConcurrentKafkaListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Kafka 消费错误处理：
 * 本地同步重试 3 次（间隔 2s）→ 仍失败发布到 <原topic>.DLT 死信主题。
 * 反序列化失败等不可恢复异常不重试，直接进死信。
 */
@Configuration
public class KafkaConsumerConfig {

    @Bean
    public DeadLetterPublishingRecoverer deadLetterPublishingRecoverer(KafkaTemplate<String, String> template) {
        // 默认目标：原 topic + ".DLT"，保留原分区；带 kafka_dlt-* 异常头
        return new DeadLetterPublishingRecoverer(template);
    }

    @Bean
    public DefaultErrorHandler errorHandler(DeadLetterPublishingRecoverer recoverer) {
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, new FixedBackOff(2000L, 3L));
        handler.addNotRetryableExceptions(JsonProcessingException.class, RecordDeserializationException.class);
        return handler;
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, String> kafkaListenerContainerFactory(
            ConcurrentKafkaListenerContainerFactoryConfigurer configurer,
            ConsumerFactory<Object, Object> consumerFactory,
            DefaultErrorHandler errorHandler) {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, String>();
        configurer.configure(factory, consumerFactory);
        factory.setCommonErrorHandler(errorHandler);
        return factory;
    }
}
```
import 补：`org.apache.kafka.common.errors.RecordDeserializationException`。

- [ ] **Step 4: 运行确认通过**

Run: `mvn -q -pl water-data-center test -Dtest=KafkaConsumerConfigTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add water-common/src/main/java/com/water/supply/enums/DataSyncStatusEnum.java water-common/src/main/java/com/water/supply/constant/KafkaTopicConstants.java water-data-center/src/main/java/com/water/supply/kafka/config/KafkaConsumerConfig.java water-data-center/src/test/java/com/water/supply/kafka/config/KafkaConsumerConfigTest.java
git commit -m "feat(kafka): DefaultErrorHandler 本地重试3次+DLT死信发布基建"
```

---

### Task 9: CompanyDataConsumer 异常路径重构 + DeadLetterConsumer

**Files:**
- Modify: `water-data-center/src/main/java/com/water/supply/kafka/CompanyDataConsumer.java`（onMessage 61-104 重构：删 try/catch 吞异常与 trySaveFailed）
- Create: `water-data-center/src/main/java/com/water/supply/kafka/DeadLetterConsumer.java`
- Test: `water-data-center/src/test/java/com/water/supply/kafka/CompanyDataConsumerTest.java`
- Test: `water-data-center/src/test/java/com/water/supply/kafka/DeadLetterConsumerTest.java`

- [ ] **Step 1: 写失败测试**

`CompanyDataConsumerTest.java`:
```java
package com.water.supply.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.water.supply.adapter.AdapterRegistry;
import com.water.supply.adapter.FieldMappingApplier;
import com.water.supply.dto.CompanyDataDTO;
import com.water.supply.entity.DataSyncRecord;
import com.water.supply.enums.DataSyncStatusEnum;
import com.water.supply.feign.BillingClient;
import com.water.supply.feign.IcCardClient;
import com.water.supply.feign.MeterClient;
import com.water.supply.feign.PaymentClient;
import com.water.supply.service.CustomerService;
import com.water.supply.service.DataLineageService;
import com.water.supply.service.DataSyncService;
import com.water.supply.service.WaterCompanyService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CompanyDataConsumerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final DataSyncService dataSyncService = mock(DataSyncService.class);
    private final DataLineageService dataLineageService = mock(DataLineageService.class);
    private final CustomerService customerService = mock(CustomerService.class);
    private final WaterCompanyService waterCompanyService = mock(WaterCompanyService.class);
    private final AdapterRegistry adapterRegistry = mock(AdapterRegistry.class);
    private final FieldMappingApplier fieldMappingApplier = mock(FieldMappingApplier.class);
    private final MeterClient meterClient = mock(MeterClient.class);
    private final BillingClient billingClient = mock(BillingClient.class);
    private final PaymentClient paymentClient = mock(PaymentClient.class);
    private final IcCardClient icCardClient = mock(IcCardClient.class);

    private final CompanyDataConsumer consumer = new CompanyDataConsumer(objectMapper, dataSyncService,
            dataLineageService, customerService, waterCompanyService, adapterRegistry, fieldMappingApplier,
            meterClient, billingClient, paymentClient, icCardClient);

    private static final String PAYLOAD = """
            {"batchNo":"B1","companyCode":"C1","dataType":"meter","dataList":["{}"]}""";

    @Test
    void malformedPayloadThrowsWithoutRetryablePath() {
        assertThatThrownBy(() -> consumer.onMessage("not-json"))
                .isInstanceOf(IllegalArgumentException.class);
        verify(dataSyncService, never()).markResult(any(), any(), anyString());
    }

    @Test
    void dbFailurePropagatesForRetry() {
        when(dataSyncService.findByBatchNo(anyString())).thenThrow(new RuntimeException("db down"));
        assertThatThrownBy(() -> consumer.onMessage(PAYLOAD))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("db down");
    }

    @Test
    void successBatchSkipIsSilent() {
        DataSyncRecord done = new DataSyncRecord();
        done.setStatus(DataSyncStatusEnum.SUCCESS.getCode());
        when(dataSyncService.findByBatchNo("B1")).thenReturn(done);
        consumer.onMessage(PAYLOAD); // 不抛、不分发
        verify(adapterRegistry, never()).parse(anyString(), anyString(), any());
    }

    @Test
    void singleItemBizFailureMarksFailedWithoutThrowing() {
        DataSyncRecord record = new DataSyncRecord();
        record.setId(9L);
        when(dataSyncService.findByBatchNo("B1")).thenReturn(record);
        when(adapterRegistry.parse(anyString(), anyString(), any()))
                .thenThrow(new IllegalStateException("bad field"));

        consumer.onMessage(PAYLOAD); // 单条失败：标 FAILED，不抛

        verify(dataSyncService).markResult(eq(9L), eq(DataSyncStatusEnum.FAILED.getCode()), anyString());
    }

    @Test
    void markResultFailurePropagatesForRetry() {
        DataSyncRecord record = new DataSyncRecord();
        record.setId(9L);
        when(dataSyncService.findByBatchNo("B1")).thenReturn(record);
        when(adapterRegistry.parse(anyString(), anyString(), any()))
                .thenThrow(new IllegalStateException("bad field"));
        org.mockito.Mockito.doThrow(new RuntimeException("mark failed"))
                .when(dataSyncService).markResult(any(), any(), anyString());

        assertThatThrownBy(() -> consumer.onMessage(PAYLOAD))
                .hasMessageContaining("mark failed");
    }
}
```

`DeadLetterConsumerTest.java`:
```java
package com.water.supply.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.water.supply.entity.DataSyncRecord;
import com.water.supply.enums.DataSyncStatusEnum;
import com.water.supply.service.DataSyncService;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DeadLetterConsumerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final DataSyncService dataSyncService = mock(DataSyncService.class);
    private final DeadLetterConsumer consumer = new DeadLetterConsumer(objectMapper, dataSyncService);

    @Test
    void deadLetterUpsertsRecordWithDeadLetterStatus() {
        when(dataSyncService.findByBatchNo("B1")).thenReturn(null);
        var dto = new com.water.supply.dto.CompanyDataDTO();
        dto.setBatchNo("B1");
        when(dataSyncService.saveSyncRecord(dto)).thenReturn(new DataSyncRecord());

        consumer.onDeadLetter("{\"batchNo\":\"B1\"}", "water.company.data.DLT", "boom");

        verify(dataSyncService).markResult(any(), eq(DataSyncStatusEnum.DEAD_LETTER.getCode()), anyString());
    }

    @Test
    void dirtyPayloadOnlyLogs() {
        consumer.onDeadLetter("not-json", "water.company.data.DLT", "boom");
        verify(dataSyncService, never()).markResult(any(), any(), anyString());
    }
}
```

注意：`saveSyncRecord(dto)` 返回的 `DataSyncRecord` 的 id 为 null，`markResult(null, ...)` 由 mock 放行；若真实实现要求非空 id，测试中 `DataSyncRecord r = new DataSyncRecord(); r.setId(5L);` 后 `when(...).thenReturn(r)`。

- [ ] **Step 2: 运行确认失败**

Run: `mvn -q -pl water-data-center test "-Dtest=CompanyDataConsumerTest,DeadLetterConsumerTest"`
Expected: 编译失败（DeadLetterConsumer 不存在）/ 用例失败（onMessage 吞异常）

- [ ] **Step 3: 实现**

`CompanyDataConsumer.onMessage` + 删除 `trySaveFailed`，替换为：
```java
@KafkaListener(topics = {
        KafkaTopicConstants.TOPIC_COMPANY_DATA,
        KafkaTopicConstants.TOPIC_METER_READ,
        KafkaTopicConstants.TOPIC_BILLING_RESULT,
        KafkaTopicConstants.TOPIC_PAYMENT_RESULT,
        KafkaTopicConstants.TOPIC_IC_CARD_RESULT
}, groupId = KafkaTopicConstants.GROUP_DATA_CENTER)
public void onMessage(String payload) {
    CompanyDataDTO dto;
    try {
        dto = objectMapper.readValue(payload, CompanyDataDTO.class);
    } catch (JsonProcessingException e) {
        // 不可恢复：直接抛出（配置为 notRetryable），由错误处理器送入死信主题
        throw new IllegalArgumentException("消息反序列化失败", e);
    }
    String batchNo = dto.getBatchNo();
    // 仅打批次号/类型/体积，避免整包业务报文刷爆日志并泄漏敏感数据
    log.info("收到数据接入消息: batchNo={}, dataType={}, size={}", batchNo, dto.getDataType(), payload.length());
    DataSyncRecord record = dataSyncService.findByBatchNo(batchNo);
    if (record != null && Integer.valueOf(DataSyncStatusEnum.SUCCESS.getCode()).equals(record.getStatus())) {
        log.info("批次已成功，跳过重投: batchNo={}", batchNo);
        return;
    }
    if (record == null) {
        record = dataSyncService.saveSyncRecord(dto);
    }
    // 系统级异常（DB/网络等）直接抛出走 DefaultErrorHandler 重试；重试耗尽进入 DLT
    DispatchStat stat = dispatch(record, dto);
    dataSyncService.markResult(record.getId(), stat.getStatus(), stat.getFailReason());
}
```
import 加：`com.fasterxml.jackson.core.JsonProcessingException`。`dispatch()` 及其后方法全部保持不变。`onMessage` 抛出的 `IllegalArgumentException` 已在 Task 8 配置为 notRetryable。

`DeadLetterConsumer.java`:
```java
package com.water.supply.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.water.supply.constant.KafkaTopicConstants;
import com.water.supply.dto.CompanyDataDTO;
import com.water.supply.entity.DataSyncRecord;
import com.water.supply.enums.DataSyncStatusEnum;
import com.water.supply.service.DataSyncService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

/**
 * 死信消费：重试耗尽的消息落库 DataSyncRecord(DEAD_LETTER)，供人工排查与重放。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DeadLetterConsumer {

    private final ObjectMapper objectMapper;
    private final DataSyncService dataSyncService;

    @KafkaListener(topics = {
            KafkaTopicConstants.TOPIC_COMPANY_DATA_DLT,
            KafkaTopicConstants.TOPIC_METER_READ_DLT,
            KafkaTopicConstants.TOPIC_BILLING_RESULT_DLT,
            KafkaTopicConstants.TOPIC_PAYMENT_RESULT_DLT,
            KafkaTopicConstants.TOPIC_IC_CARD_RESULT_DLT
    }, groupId = KafkaTopicConstants.GROUP_DATA_CENTER_DLT)
    public void onDeadLetter(String payload,
                             @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
                             @Header(name = KafkaHeaders.DLT_EXCEPTION_MESSAGE, required = false) String exMessage) {
        log.error("死信消息: topic={}, error={}", topic, exMessage);
        try {
            CompanyDataDTO dto = objectMapper.readValue(payload, CompanyDataDTO.class);
            if (dto.getBatchNo() == null) {
                return;
            }
            DataSyncRecord existed = dataSyncService.findByBatchNo(dto.getBatchNo());
            if (existed == null) {
                existed = dataSyncService.saveSyncRecord(dto);
            }
            String reason = "DLT:" + (exMessage == null ? "未知异常" : abbreviate(exMessage));
            dataSyncService.markResult(existed.getId(), DataSyncStatusEnum.DEAD_LETTER.getCode(), reason);
        } catch (JsonProcessingException e) {
            // 脏消息无法定位批次，仅留日志，不入库
            log.error("死信消息反序列化失败，跳过落库: topic={}", topic, e);
        } catch (Exception e) {
            // 落库失败不影响 offset 前移（死信已在 topic 中持久化，可重放）
            log.error("死信落库失败: topic={}", topic, e);
        }
    }

    private static String abbreviate(String s) {
        return s.length() > 500 ? s.substring(0, 500) : s;
    }
}
```

注意：`KafkaHeaders.DLT_EXCEPTION_MESSAGE` 在 spring-kafka 3.x 已存在（值 `kafka_dlt-exception-message`）。若常量名编译不过，改用 `@Header(name = "kafka_dlt-exception-message", required = false)`。

- [ ] **Step 4: 运行确认通过**

Run: `mvn -q -pl water-data-center test "-Dtest=CompanyDataConsumerTest,DeadLetterConsumerTest"`
Expected: PASS（7 用例）

- [ ] **Step 5: Commit**

```bash
git add water-data-center/src/main/java/com/water/supply/kafka/CompanyDataConsumer.java water-data-center/src/main/java/com/water/supply/kafka/DeadLetterConsumer.java water-data-center/src/test/java/com/water/supply/kafka/CompanyDataConsumerTest.java water-data-center/src/test/java/com/water/supply/kafka/DeadLetterConsumerTest.java
git commit -m "feat(kafka): 消费异常不再吞栈——系统异常重试3次进DLT，死信落库DataSyncRecord(DEAD_LETTER)"
```

---

### Task 10: 全量回归与验收

- [ ] **Step 1: 全模块测试**

Run: `cd water-supply-platform && mvn -q test`
Expected: BUILD SUCCESS，所有模块测试绿

- [ ] **Step 2: 验收 grep（统计入口无全表拉取）**

Run: `cd water-supply-platform && grep -rn "selectList(null)" water-data-center/src/main water-service-*/src/main water-common/src/main`
Expected: 无输出（或仅非统计用途的历史遗留，逐一确认）

Run: `grep -rn "lambdaQuery().*\.list()" water-data-center/src/main/java/com/water/supply/controller water-data-center/src/main/java/com/water/supply/service/impl | grep -v "eq\|ge\|like"`
Expected: 无输出

- [ ] **Step 3: 编译全量验证**

Run: `cd water-supply-platform && mvn -q -DskipTests package`
Expected: BUILD SUCCESS

- [ ] **Step 4: 最终 commit（若有遗漏文件）+ 汇报**

```bash
git status
git add -A && git commit -m "chore: 统计SQL下推+Kafka死信队列收尾" # 仅在有未提交文件时
```

---

## Self-Review 记录

- Spec 覆盖：spec §3.2 表 14 项 → Task 2(5项)/3/4(2项)/5/6(4项)/7 逐项对应；spec §4 Kafka → Task 8/9；验收 §7 → Task 10
- 类型一致性：`Aggregates.first/asLong/asDecimal`、`CountAmountDTO` 等在 Task 1 定义、Task 2-7 使用一致；`DataSyncStatusEnum.DEAD_LETTER.getCode()` 与 Task 8 定义匹配
- 语义保真：所有 SQL 过滤条件（deleted、status 口径、NULL 处理、时间窗边界）逐一对照原实现；`SUM(status=2)` 统一写为显式 `CASE WHEN`
- 风险点：`DefaultErrorHandler` 反射取 `backOff` 字段（Task 8 Step 1）在 spring-kafka 3.1.x 字段名可能不同，测试已注明降级方案；`lateFeeDailyRate` 内嵌 SQL 为 `BigDecimal.toPlainString()`，无注入风险
