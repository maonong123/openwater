package com.water.supply.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.water.supply.entity.Bill;
import com.water.supply.entity.IcCard;
import com.water.supply.entity.MeterReadRecord;
import com.water.supply.entity.PaymentOrder;
import com.water.supply.mapper.BillMapper;
import com.water.supply.mapper.IcCardMapper;
import com.water.supply.mapper.MeterReadRecordMapper;
import com.water.supply.mapper.PaymentOrderMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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

        // 1. 供水公司数量（后续可扩展具体统计）
        // 2. 设备数量（仪表总数）
        data.put("meterCount", meterReadRecordMapper.selectCount(null));

        // 3. 账单数量 + 总金额
        List<Bill> bills = billMapper.selectList(null);
        data.put("billCount", bills.size());
        BigDecimal totalBillAmount = bills.stream()
                .map(Bill::getTotalAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        data.put("totalBillAmount", totalBillAmount);

        // 4. 支付成功笔数 + 金额
        List<PaymentOrder> payments = paymentOrderMapper.selectList(null);
        long paidCount = payments.stream()
                .filter(p -> p.getPayStatus() != null && p.getPayStatus() == 2)
                .count();
        BigDecimal totalPaidAmount = payments.stream()
                .filter(p -> p.getPayStatus() != null && p.getPayStatus() == 2)
                .map(PaymentOrder::getPayAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        data.put("paidCount", paidCount);
        data.put("totalPaidAmount", totalPaidAmount);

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
        List<String> dates = new ArrayList<>();
        List<BigDecimal> usageList = new ArrayList<>();
        List<BigDecimal> billList = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            LocalDateTime start = day.atStartOfDay();
            LocalDateTime end = day.plusDays(1).atStartOfDay();
            dates.add(day.toString());
            // 当日抄表用量合计
            List<MeterReadRecord> meters = meterReadRecordMapper.selectList(
                    new LambdaQueryWrapper<MeterReadRecord>()
                            .ge(MeterReadRecord::getReadTime, start)
                            .lt(MeterReadRecord::getReadTime, end));
            usageList.add(meters.stream()
                    .map(MeterReadRecord::getUsageAmount)
                    .filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add));
            // 当日账单应收合计
            List<Bill> bills = billMapper.selectList(
                    new LambdaQueryWrapper<Bill>()
                            .ge(Bill::getCreateTime, start)
                            .lt(Bill::getCreateTime, end));
            billList.add(bills.stream()
                    .map(Bill::getTotalAmount)
                    .filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add));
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
        List<Bill> bills = billMapper.selectList(null);
        Map<String, Object> data = new LinkedHashMap<>();
        Map<Integer, List<Bill>> grouped = bills.stream()
                .filter(b -> b.getStatus() != null)
                .collect(Collectors.groupingBy(Bill::getStatus));
        List<Map<String, Object>> list = new ArrayList<>();
        String[] names = {"未缴", "已缴", "逾期", "作废"};
        for (int s = 0; s < 4; s++) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("status", s);
            item.put("name", names[s]);
            List<Bill> group = grouped.getOrDefault(s, List.of());
            item.put("count", group.size());
            item.put("amount", group.stream().map(Bill::getTotalAmount)
                    .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add));
            list.add(item);
        }
        data.put("items", list);
        return Map.of("code", 200, "data", data);
    }

    /**
     * 各公司用水量 TOP（按抄表记录 companyCode 汇总）
     */
    @GetMapping("/company-usage")
    public Map<String, Object> companyUsage() {
        List<MeterReadRecord> meters = meterReadRecordMapper.selectList(null);
        Map<String, BigDecimal> byCompany = meters.stream()
                .filter(m -> m.getCompanyCode() != null)
                .collect(Collectors.groupingBy(
                        MeterReadRecord::getCompanyCode,
                        Collectors.reducing(BigDecimal.ZERO,
                                m -> m.getUsageAmount() == null ? BigDecimal.ZERO : m.getUsageAmount(),
                                BigDecimal::add)));
        List<Map<String, Object>> list = byCompany.entrySet().stream()
                .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                .limit(10)
                .map(e -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("companyCode", e.getKey());
                    m.put("usage", e.getValue());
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
        List<MeterReadRecord> meters = meterReadRecordMapper.selectList(null);
        BigDecimal supply = meters.stream()
                .map(MeterReadRecord::getUsageAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        List<Bill> bills = billMapper.selectList(null);
        BigDecimal billed = bills.stream()
                .map(Bill::getUsageAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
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
}
