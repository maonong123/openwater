package org.openwater.billing.controller;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.openwater.asset.entity.Customer;
import org.openwater.asset.mapper.CustomerMapper;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.excel.UrgeExcelVO;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.billing.util.Aggregates;
import org.openwater.common.result.Result;
import org.openwater.system.log.OperLog;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 欠费催缴接口：
 * 欠费本金 = 应收总额 - 已缴金额；
 * 违约金 = 欠费本金 × 日费率 × 逾期天数，封顶不超过欠费本金
 * （《城镇供水价格管理办法》第三十二条 + 《民法典》第585条，默认日千分之一）。
 *
 * <p>逐字 port 自 water-data-center UrgeController（Step 3 spec §6）：controller 层查询
 * 保真（BillMapper/CustomerMapper 直注入）；读端 page 零挂牌（D-M4 同款口径）、export 挂
 * @OperLog（R-B4 违约金口径：行算与 SQL 聚合逐字段一致）。
 */
@Slf4j
@RestController
@RequestMapping("/api/billing/urge")
@RequiredArgsConstructor
public class UrgeController {

    private final BillMapper billMapper;
    private final CustomerMapper customerMapper;

    /** 账单出账多少天后进入催缴 */
    @Value("${water.urge.overdue-days:30}")
    private int overdueDays;

    /** 违约金日费率（默认日千分之一） */
    @Value("${water.urge.late-fee-daily-rate:0.001}")
    private BigDecimal lateFeeDailyRate;

    /** 催缴单缴费宽限期（天） */
    @Value("${water.urge.pay-deadline-days:15}")
    private int payDeadlineDays;

    /** 催缴行视图 */
    @Data
    public static class UrgeRow {
        private Long billId;
        private String billNo;
        private String customerNo;
        private String customerName;
        private String address;
        private String companyCode;
        private LocalDateTime generateTime;
        private BigDecimal usageAmount;
        private BigDecimal totalAmount;
        private BigDecimal paidAmount;
        private BigDecimal unpaidAmount;
        private Long overdueDays;
        private BigDecimal lateFee;
        private BigDecimal totalDue;
    }

    @PreAuthorize("@ss.hasPermi('billing:urge:query')")
    @GetMapping("/page")
    public Result<Map<String, Object>> page(
            @RequestParam(name = "current", defaultValue = "1") long current,
            @RequestParam(name = "size", defaultValue = "10") long size,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "companyCode", required = false) String companyCode) {
        LocalDateTime deadline = LocalDateTime.now().minusDays(overdueDays);
        LambdaQueryWrapper<Bill> w = buildWrapper(deadline, keyword, companyCode);
        Page<Bill> billPage = billMapper.selectPage(new Page<>(current, size), w);

        List<UrgeRow> rows = toUrgeRows(billPage.getRecords());
        Map<String, Object> data = new HashMap<>();
        data.put("records", rows);
        data.put("total", billPage.getTotal());
        // 汇总：当前过滤条件下全部欠费（SQL 聚合，不再全量拉取）
        data.put("summary", summaryOf(deadline, keyword, companyCode));
        data.put("config", Map.of(
                "overdueDays", overdueDays,
                "lateFeeDailyRate", lateFeeDailyRate,
                "payDeadlineDays", payDeadlineDays));
        return Result.success(data);
    }

    @PreAuthorize("@ss.hasPermi('billing:urge:export')")
    @OperLog(module = "billing", action = "export-urge")
    @GetMapping("/export")
    public void export(
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "companyCode", required = false) String companyCode,
            HttpServletResponse response) throws Exception {
        LocalDateTime deadline = LocalDateTime.now().minusDays(overdueDays);
        List<UrgeRow> rows = toUrgeRows(billMapper.selectList(buildWrapper(deadline, keyword, companyCode)));

        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("urge-notice-" + LocalDate.now(), StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");

        String payDeadline = LocalDate.now().plusDays(payDeadlineDays).toString();
        List<UrgeExcelVO> excelRows = new ArrayList<>();
        for (UrgeRow r : rows) {
            UrgeExcelVO vo = new UrgeExcelVO();
            vo.setCustomerNo(r.getCustomerNo());
            vo.setCustomerName(r.getCustomerName());
            vo.setAddress(r.getAddress() == null ? "-" : r.getAddress());
            vo.setBillNo(r.getBillNo());
            vo.setGenerateTime(r.getGenerateTime() == null ? "-" : r.getGenerateTime().toLocalDate().toString());
            vo.setOverdueDays(String.valueOf(r.getOverdueDays()));
            vo.setUsageAmount(r.getUsageAmount() == null ? "0" : r.getUsageAmount().toPlainString());
            vo.setUnpaidAmount(r.getUnpaidAmount().toPlainString());
            vo.setLateFee(r.getLateFee().toPlainString());
            vo.setTotalDue(r.getTotalDue().toPlainString());
            vo.setPayDeadline(payDeadline);
            excelRows.add(vo);
        }
        EasyExcel.write(response.getOutputStream(), UrgeExcelVO.class).sheet("催缴单").doWrite(excelRows);
        log.info("催缴单导出完成: {} 条", excelRows.size());
    }

    private LambdaQueryWrapper<Bill> buildWrapper(LocalDateTime deadline, String keyword, String companyCode) {
        LambdaQueryWrapper<Bill> w = new LambdaQueryWrapper<>();
        // P5-R 收口（审查 I-1）：in(0,2)——0 未缴 + 2 逾期（含 Phase ⑤ 回滚降级产生的「欠费中」态），
        // 与报警扫描 collectBillOverdue（AlarmServiceImpl in(0,2)）口径对齐；此前 eq(status,0)
        // 会漏掉降级 2 的部分缴款欠费单（审查回归路径：settle 40→退 30→status=2 掉出催缴页）
        w.in(Bill::getStatus, 0, 2)
                .lt(Bill::getGenerateTime, deadline)
                .eq(Bill::getDeleted, 0)
                .eq(org.springframework.util.StringUtils.hasText(companyCode), Bill::getCompanyCode, companyCode)
                .and(org.springframework.util.StringUtils.hasText(keyword), wr -> wr
                        .like(Bill::getBillNo, keyword)
                        .or().like(Bill::getCustomerNo, keyword)
                        .or().like(Bill::getCustomerName, keyword))
                .orderByAsc(Bill::getGenerateTime);
        return w;
    }

    /** 当前过滤条件下逾期欠费汇总（SQL 聚合；违约金公式与 toUrgeRows 逐字段一致：unpaid×日费率×逾期天数，封顶本金） */
    private Map<String, Object> summaryOf(LocalDateTime deadline, String keyword, String companyCode) {
        String u = "ROUND(GREATEST(IFNULL(total_amount,0) - IFNULL(paid_amount,0), 0), 2)";
        String days = "DATEDIFF(CURDATE(), DATE(IFNULL(generate_time, NOW())))";
        String fee = "LEAST(ROUND(" + u + " * " + lateFeeDailyRate.toPlainString() + " * " + days + ", 2), " + u + ")";
        QueryWrapper<Bill> w = new QueryWrapper<Bill>()
                .select("COUNT(*) AS cnt",
                        "IFNULL(SUM(" + u + "), 0) AS unpaid",
                        "IFNULL(SUM(" + fee + "), 0) AS late_fee")
                .in("status", 0, 2) // P5-R（审查 I-1）：与 buildWrapper/报警扫描口径对齐（含降级 2 的欠费单）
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

    /** 账单 → 催缴行（含违约金试算），并批量补齐客户地址 */
    private List<UrgeRow> toUrgeRows(List<Bill> bills) {
        List<UrgeRow> rows = new ArrayList<>(bills.size());
        for (Bill b : bills) {
            UrgeRow row = new UrgeRow();
            row.setBillId(b.getId());
            row.setBillNo(b.getBillNo());
            row.setCustomerNo(b.getCustomerNo());
            row.setCustomerName(b.getCustomerName());
            row.setCompanyCode(b.getCompanyCode());
            row.setGenerateTime(b.getGenerateTime());
            row.setUsageAmount(b.getUsageAmount());
            row.setTotalAmount(b.getTotalAmount());
            BigDecimal paid = b.getPaidAmount() == null ? BigDecimal.ZERO : b.getPaidAmount();
            BigDecimal total = b.getTotalAmount() == null ? BigDecimal.ZERO : b.getTotalAmount();
            BigDecimal unpaid = total.subtract(paid).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            row.setPaidAmount(paid);
            row.setUnpaidAmount(unpaid);
            long days = 0;
            if (b.getGenerateTime() != null) {
                days = java.time.temporal.ChronoUnit.DAYS.between(b.getGenerateTime().toLocalDate(), LocalDate.now());
            }
            row.setOverdueDays(days);
            // 违约金 = 本金 × 日费率 × 逾期天数，封顶不超本金
            BigDecimal fee = unpaid.multiply(lateFeeDailyRate)
                    .multiply(BigDecimal.valueOf(days))
                    .setScale(2, RoundingMode.HALF_UP);
            row.setLateFee(fee.min(unpaid));
            row.setTotalDue(unpaid.add(row.getLateFee()));
            rows.add(row);
        }
        // 批量补客户地址
        List<String> nos = rows.stream().map(UrgeRow::getCustomerNo)
                .filter(no -> no != null && !no.isBlank()).distinct().toList();
        if (!nos.isEmpty()) {
            Map<String, Customer> byNo = customerMapper.selectList(
                            new LambdaQueryWrapper<Customer>().in(Customer::getCustomerNo, nos)).stream()
                    .collect(Collectors.toMap(Customer::getCustomerNo, Function.identity(), (a, b) -> a));
            for (UrgeRow row : rows) {
                Customer c = row.getCustomerNo() == null ? null : byNo.get(row.getCustomerNo());
                if (c != null) {
                    row.setAddress(c.getAddress());
                }
            }
        }
        return rows;
    }
}
