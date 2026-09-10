package com.water.supply.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.water.supply.dto.CompanyUsageDTO;
import com.water.supply.dto.CountAmountDTO;
import com.water.supply.dto.GroupCountDTO;
import com.water.supply.entity.Bill;
import com.water.supply.entity.IcCard;
import com.water.supply.entity.MeterReadRecord;
import com.water.supply.entity.PaymentOrder;
import com.water.supply.mapper.BillMapper;
import com.water.supply.mapper.IcCardMapper;
import com.water.supply.mapper.MeterReadRecordMapper;
import com.water.supply.mapper.PaymentOrderMapper;
import com.water.supply.util.Aggregates;
import lombok.RequiredArgsConstructor;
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
import java.util.stream.Collectors;

/**
 * Dashboard 仪表盘控制器
 */
@RestController
@RequestMapping("/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final MeterReadRecordMapper meterReadRecordMapper;
    private final BillMapper billMapper;
    private final PaymentOrderMapper paymentOrderMapper;
    private final IcCardMapper icCardMapper;

    /**
     * 获取 Dashboard 统计数据
     */
    @GetMapping("/stats")
    public Map<String, Object> stats() {
        Map<String, Object> data = new LinkedHashMap<>();

        // 2. 设备数量（仪表总数）
        data.put("meterCount", meterReadRecordMapper.selectCount(null));

        // 3. 账单数量 + 总金额（SQL 聚合）
        CountAmountDTO bill = toCountAmount(billMapper.selectMaps(new QueryWrapper<Bill>()
                .select("COUNT(*) AS cnt", "IFNULL(SUM(total_amount),0) AS amt")));
        data.put("billCount", bill.count());
        data.put("totalBillAmount", bill.amount());

        // 4. 支付成功笔数 + 金额（SQL 聚合）
        CountAmountDTO pay = toCountAmount(paymentOrderMapper.selectMaps(new QueryWrapper<PaymentOrder>()
                .select("COUNT(*) AS cnt", "IFNULL(SUM(pay_amount),0) AS amt")
                .eq("pay_status", 2)));
        data.put("paidCount", pay.count());
        data.put("totalPaidAmount", pay.amount());

        // 5. IC 卡数量
        data.put("icCardCount", icCardMapper.selectCount(null));

        // 7. 异常抄表记录数量
        data.put("anomalyCount", meterReadRecordMapper.selectCount(
                new LambdaQueryWrapper<MeterReadRecord>().eq(MeterReadRecord::getStatus, 2)));

        // 6. 当前登录用户
        Long userId = StpUtil.isLogin() ? StpUtil.getLoginIdAsLong() : null;
        data.put("currentUserId", userId);

        return Map.of("code", 200, "data", data);
    }

    /**
     * 获取最近账单（最近10条）
     */
    @GetMapping("/recent-bills")
    public Map<String, Object> recentBills() {
        List<Bill> bills = billMapper.selectList(
                new LambdaQueryWrapper<Bill>()
                        .orderByDesc(Bill::getCreateTime)
                        .last("LIMIT 10")
        );
        return Map.of("code", 200, "data", bills);
    }

    /**
     * 获取最近支付记录（最近10条）
     */
    @GetMapping("/recent-payments")
    public Map<String, Object> recentPayments() {
        List<PaymentOrder> payments = paymentOrderMapper.selectList(
                new LambdaQueryWrapper<PaymentOrder>()
                        .orderByDesc(PaymentOrder::getCreateTime)
                        .last("LIMIT 10")
        );
        return Map.of("code", 200, "data", payments);
    }

    /**
     * 近7日抄表用量与账单金额趋势
     */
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

    /**
     * 账单状态分布：0未缴 1已缴 2逾期 3作废
     */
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
        return Map.of("code", 200, "data", Map.of("items", list));
    }

    /**
     * 各公司用水量 TOP（按抄表记录 companyCode 汇总）
     */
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

    /**
     * 产销差(NRW)：供水量(抄表合计) vs 售水量(账单用水量合计)
     */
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
}
