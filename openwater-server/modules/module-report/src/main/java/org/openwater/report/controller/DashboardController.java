package org.openwater.report.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.billing.util.Aggregates;
import org.openwater.common.result.Result;
import org.openwater.metering.entity.MeterReadRecord;
import org.openwater.metering.mapper.MeterReadRecordMapper;
import org.openwater.payment.entity.IcCard;
import org.openwater.payment.entity.PaymentOrder;
import org.openwater.payment.mapper.IcCardMapper;
import org.openwater.payment.mapper.PaymentOrderMapper;
import org.openwater.report.dto.CompanyUsageDTO;
import org.openwater.report.dto.CountAmountDTO;
import org.openwater.report.dto.GroupCountDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Dashboard 仪表盘控制器。
 * 统计类接口加 2 分钟 Redis 短缓存，避免大屏高频轮询打穿数据库；
 * 最近记录类接口数据实时性要求高，不缓存。
 *
 * <p>port 自 water-supply-platform/water-data-center DashboardController（319 行逐字保真，
 * 差异照 plan Task 7 差异表六处）：
 * ① package org.openwater.report.controller；
 * ② imports 换源（MeterReadRecordMapper→metering/BillMapper→billing/PaymentOrderMapper/
 * IcCardMapper→payment/DTO×3→report.dto/Result→common.result/Aggregates→billing.util）；
 * StringRedisTemplate/ObjectMapper 保留；StpUtil（Sa-Token）砍除→SecurityContext；
 * ③ 类注解 @Slf4j @RestController @RequestMapping("/api/report/dashboard")
 * @RequiredArgsConstructor，final 六依赖（声明序同 @RequiredArgsConstructor 构造序）；
 * ④ 权限：七端点各挂 @PreAuthorize("@ss.hasPermi('report:dashboard:stats|recent-bills|"+
 * recent-payments|trend|bill-status|company-usage|nrw')")，全读端零 @OperLog；
 * ⑤ currentUserId：StpUtil.isLogin()?getLoginIdAsLong():null → currentUserId()
 * （SecurityContext principal instanceof Long，null 安全+try/catch warn 先例款，spec §6 备案；
 * P4-B3 备案：匿名→null 语义不等价不收敛 CurrentUser，见方法注）；stats 缓存键
 * stats:{id|anon} 语义保留；
 * ⑥ 主体逻辑（cached 包装 CACHE_PREFIX/TTL 120s/读命中反序列化/读写失败 debug 降级直查、
 * stats 六键、recent-bills/recent-payments LIMIT 10 实时不缓存、trend 近 7 日补零、
 * bill-status 四态补齐 names、company-usage TOP10、nrw 当月限定+double rate、
 * toCountAmount/dailyMap）逐字；company-usage 返回 shape 备案：旧源 unwrap items 返回
 * Result&lt;List&gt;——plan Task 7 Step 1 测试块断言 payload=缓存 wrapper Map（getData()
 * .get("items")），按块返回 wrapper 本体（TOP10/缓存语义不变）。路由备案：spec §5 表列
 * /api/dashboard，plan 差异表#3 定 /api/report/dashboard（plan 唯一口径优先）。
 */
@Slf4j
@RestController
@RequestMapping("/api/report/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private static final String CACHE_PREFIX = "water:dashboard:";
    private static final long CACHE_TTL_SECONDS = 120;

    private final MeterReadRecordMapper meterReadRecordMapper;
    private final BillMapper billMapper;
    private final PaymentOrderMapper paymentOrderMapper;
    private final IcCardMapper icCardMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    /**
     * 通用短缓存包装：命中返回缓存值，未命中执行 loader 并写缓存；Redis 异常降级直查。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> cached(String name, Supplier<Map<String, Object>> loader) {
        String key = CACHE_PREFIX + name;
        try {
            String json = stringRedisTemplate.opsForValue().get(key);
            if (json != null) {
                return objectMapper.readValue(json, HashMap.class);
            }
        } catch (Exception e) {
            log.debug("Dashboard 缓存读取失败，降级直查: key={}, err={}", key, e.getMessage());
        }
        Map<String, Object> result = loader.get();
        try {
            stringRedisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(result),
                    CACHE_TTL_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.debug("Dashboard 缓存写入失败: key={}, err={}", key, e.getMessage());
        }
        return result;
    }

    /**
     * 获取 Dashboard 统计数据
     */
    @PreAuthorize("@ss.hasPermi('report:dashboard:stats')")
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        // key 含 userId，避免不同用户串到彼此的 currentUserId
        Long userId = currentUserId();
        Map<String, Object> data = cached("stats:" + (userId != null ? userId : "anon"), () -> {
            Map<String, Object> d = new LinkedHashMap<>();

            // 1. 设备数量（仪表总数）
            d.put("meterCount", meterReadRecordMapper.selectCount(null));

            // 2. 账单数量 + 总金额（SQL 聚合）
            CountAmountDTO bill = toCountAmount(billMapper.selectMaps(new QueryWrapper<Bill>()
                    .select("COUNT(*) AS cnt", "IFNULL(SUM(total_amount),0) AS amt")));
            d.put("billCount", bill.count());
            d.put("totalBillAmount", bill.amount());

            // 3. 支付成功笔数 + 金额（SQL 聚合）
            CountAmountDTO pay = toCountAmount(paymentOrderMapper.selectMaps(new QueryWrapper<PaymentOrder>()
                    .select("COUNT(*) AS cnt", "IFNULL(SUM(pay_amount),0) AS amt")
                    .eq("pay_status", 2)));
            d.put("paidCount", pay.count());
            d.put("totalPaidAmount", pay.amount());

            // 4. IC 卡数量
            d.put("icCardCount", icCardMapper.selectCount(null));

            // 5. 异常抄表记录数量
            d.put("anomalyCount", meterReadRecordMapper.selectCount(
                    new LambdaQueryWrapper<MeterReadRecord>().eq(MeterReadRecord::getStatus, 2)));

            // 6. 当前登录用户
            d.put("currentUserId", userId);
            return d;
        });
        return Result.success(data);
    }

    /**
     * 获取最近账单（最近10条）
     */
    @PreAuthorize("@ss.hasPermi('report:dashboard:recent-bills')")
    @GetMapping("/recent-bills")
    public Result<List<Bill>> recentBills() {
        List<Bill> bills = billMapper.selectList(
                new LambdaQueryWrapper<Bill>()
                        .orderByDesc(Bill::getCreateTime)
                        .last("LIMIT 10")
        );
        return Result.success(bills);
    }

    /**
     * 获取最近支付记录（最近10条）
     */
    @PreAuthorize("@ss.hasPermi('report:dashboard:recent-payments')")
    @GetMapping("/recent-payments")
    public Result<List<PaymentOrder>> recentPayments() {
        List<PaymentOrder> payments = paymentOrderMapper.selectList(
                new LambdaQueryWrapper<PaymentOrder>()
                        .orderByDesc(PaymentOrder::getCreateTime)
                        .last("LIMIT 10")
        );
        return Result.success(payments);
    }

    /**
     * 近7日抄表用量与账单金额趋势
     */
    @PreAuthorize("@ss.hasPermi('report:dashboard:trend')")
    @GetMapping("/trend")
    public Result<Map<String, Object>> trend() {
        Map<String, Object> data = cached("trend", this::loadTrend);
        return Result.success(data);
    }

    private Map<String, Object> loadTrend() {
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
        return data;
    }

    /**
     * 账单状态分布：0未缴 1已缴 2逾期 3作废
     */
    @PreAuthorize("@ss.hasPermi('report:dashboard:bill-status')")
    @GetMapping("/bill-status")
    public Result<Map<String, Object>> billStatus() {
        Map<String, Object> data = cached("bill-status", this::loadBillStatus);
        return Result.success(data);
    }

    private Map<String, Object> loadBillStatus() {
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
        List<Map<String, Object>> list = new ArrayList<>();
        String[] names = {"未缴", "已缴", "逾期", "作废"};
        for (int s = 0; s < 4; s++) {
            GroupCountDTO g = byStatus.getOrDefault(s, new GroupCountDTO(s, 0L, BigDecimal.ZERO));
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("status", s);
            item.put("name", names[s]);
            item.put("count", g.count());
            item.put("amount", g.amount());
            list.add(item);
        }
        return Map.of("items", list);
    }

    /**
     * 各公司用水量 TOP（按抄表记录 companyCode 汇总）
     */
    @PreAuthorize("@ss.hasPermi('report:dashboard:company-usage')")
    @GetMapping("/company-usage")
    public Result<Map<String, Object>> companyUsage() {
        // 缓存 payload 统一为 Map，list 包在 items 键下，反序列化类型稳定
        // 备案（plan Task 7 Step 1 测试块唯一口径，块与旧源冲突最小修正）：旧源 unwrap items
        // 返回 Result<List<Map>>——测试块断言 payload=缓存 wrapper Map（getData().get("items")），
        // 按块返回 wrapper 本体（TOP10/缓存语义不变）。
        Map<String, Object> wrapper = cached("company-usage", this::loadCompanyUsage);
        return Result.success(wrapper);
    }

    private Map<String, Object> loadCompanyUsage() {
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
        return Map.of("items", list);
    }

    /**
     * 产销差(NRW)：当月供水量(抄表合计) vs 售水量(账单用水量合计)。
     * 限定当月时间范围，避免全历史聚合随数据量线性劣化。
     */
    @PreAuthorize("@ss.hasPermi('report:dashboard:nrw')")
    @GetMapping("/nrw")
    public Result<Map<String, Object>> nrw() {
        Map<String, Object> data = cached("nrw", this::loadNrw);
        return Result.success(data);
    }

    private Map<String, Object> loadNrw() {
        LocalDate monthStart = LocalDate.now().withDayOfMonth(1);
        LocalDateTime start = monthStart.atStartOfDay();
        LocalDateTime end = monthStart.plusMonths(1).atStartOfDay();
        BigDecimal supply = Aggregates.asDecimal(Aggregates.first(meterReadRecordMapper.selectMaps(
                new QueryWrapper<MeterReadRecord>()
                        .select("IFNULL(SUM(usage_amount),0) AS v")
                        .ge("read_time", start).lt("read_time", end)
                        .eq("deleted", 0))).get("v"));
        BigDecimal billed = Aggregates.asDecimal(Aggregates.first(billMapper.selectMaps(
                new QueryWrapper<Bill>()
                        .select("IFNULL(SUM(usage_amount),0) AS v")
                        .ge("generate_time", start).lt("generate_time", end)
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
        return data;
    }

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

    /**
     * 当前登录 userId：principal=userId（spec §6 备案：旧 StpUtil.isLogin()?getLoginIdAsLong():null 适配）；
     * 匿名/异常回 null（stats 缓存键 stats:{id|anon} 语义保留；try/catch warn 同 IcCardServiceImpl
     * 先例款）。
     * <p>P4-B3 备案：不走 CurrentUser.userId() 收敛——此处 currentUserId 匿名→null 语义
     * （缓存键 anon 分支）与 CurrentUser.userId() 的 cast 抛出不合并非等价，保留本地实现。
     */
    private Long currentUserId() {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof Long id) {
                return id;
            }
        } catch (Exception e) {
            log.warn("获取当前登录用户失败: {}", e.getMessage());
        }
        return null;
    }
}
