package com.water.supply.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.water.supply.annotation.SysLog;
import com.water.supply.entity.Bill;
import com.water.supply.entity.MeterReadRecord;
import com.water.supply.entity.WaterCompany;
import com.water.supply.excel.ReportExcelVO;
import com.water.supply.mapper.BillMapper;
import com.water.supply.mapper.MeterReadRecordMapper;
import com.water.supply.mapper.WaterCompanyMapper;
import com.water.supply.result.Result;
import com.water.supply.service.RepairOrderService;
import com.alibaba.excel.EasyExcel;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 统计报表中心：
 * 月度供水量/售水量、产销差率(NRW)、应收/实收、水费回收率，同比环比。
 * 口径参照 CJJ92-2016：产销差率 =（供水总量-售水量）/供水总量×100%；
 * 水费回收率 = 实收水费/应收水费×100%。
 */
@Slf4j
@RestController
@RequestMapping("/report")
@RequiredArgsConstructor
public class ReportController {

    private final MeterReadRecordMapper meterReadRecordMapper;
    private final BillMapper billMapper;
    private final WaterCompanyMapper waterCompanyMapper;
    private final RepairOrderService repairOrderService;

    @SysLog(module = "统计报表", operation = "查询月度报表")
    @Operation(summary = "年度月度水量/营收/产销差报表")
    @GetMapping("/monthly")
    public Result<Map<String, Object>> monthly(@RequestParam(name = "year") int year) {
        LocalDate prevYearStart = LocalDate.of(year - 1, 1, 1);
        LocalDate nextYearStart = LocalDate.of(year + 1, 1, 1);
        LocalDateTime start = prevYearStart.atStartOfDay();
        LocalDateTime end = nextYearStart.atStartOfDay();

        // 供水量（按抄表时间，剔除异常读数 status=2）
        Map<String, BigDecimal> supplyByMonth = new HashMap<>();
        for (Map<String, Object> row : meterReadRecordMapper.selectMaps(new QueryWrapper<MeterReadRecord>()
                .select("DATE_FORMAT(COALESCE(read_time, create_time),'%Y-%m') AS ym",
                        "IFNULL(SUM(usage_amount),0) AS v")
                .apply("COALESCE(read_time, create_time) >= {0}", start)
                .apply("COALESCE(read_time, create_time) < {0}", end)
                .ne("status", 2)
                .eq("deleted", 0)
                .groupBy("ym"))) {
            supplyByMonth.put(String.valueOf(row.get("ym")), toBigDecimal(row.get("v")));
        }

        // 售水量/应收/实收（按出账时间，剔除作废账单 status=3）
        Map<String, Map<String, BigDecimal>> billByMonth = new HashMap<>();
        for (Map<String, Object> row : billMapper.selectMaps(new QueryWrapper<Bill>()
                .select("DATE_FORMAT(generate_time,'%Y-%m') AS ym",
                        "IFNULL(SUM(usage_amount),0) AS sold",
                        "IFNULL(SUM(total_amount),0) AS receivable",
                        "IFNULL(SUM(paid_amount),0) AS received")
                .ge("generate_time", start)
                .lt("generate_time", end)
                .ne("status", 3)
                .eq("deleted", 0)
                .groupBy("ym"))) {
            Map<String, BigDecimal> m = new HashMap<>();
            m.put("sold", toBigDecimal(row.get("sold")));
            m.put("receivable", toBigDecimal(row.get("receivable")));
            m.put("received", toBigDecimal(row.get("received")));
            billByMonth.put(String.valueOf(row.get("ym")), m);
        }

        // 组装 12 个月（含同比环比：同比=去年同月，环比=上月）
        List<Map<String, Object>> rows = new ArrayList<>(12);
        BigDecimal totalSupply = BigDecimal.ZERO;
        BigDecimal totalSold = BigDecimal.ZERO;
        BigDecimal totalReceivable = BigDecimal.ZERO;
        BigDecimal totalReceived = BigDecimal.ZERO;
        for (int month = 1; month <= 12; month++) {
            String ym = String.format("%d-%02d", year, month);
            String prevYm = month == 1
                    ? String.format("%d-12", year - 1)
                    : String.format("%d-%02d", year, month - 1);
            String yoyYm = String.format("%d-%02d", year - 1, month);

            BigDecimal supply = supplyByMonth.getOrDefault(ym, BigDecimal.ZERO);
            BigDecimal supplyYoY = supplyByMonth.getOrDefault(yoyYm, BigDecimal.ZERO);
            BigDecimal supplyMoM = supplyByMonth.getOrDefault(prevYm, BigDecimal.ZERO);
            Map<String, BigDecimal> bill = billByMonth.getOrDefault(ym, Map.of());
            Map<String, BigDecimal> billYoY = billByMonth.getOrDefault(yoyYm, Map.of());
            Map<String, BigDecimal> billMoM = billByMonth.getOrDefault(prevYm, Map.of());

            BigDecimal sold = bill.getOrDefault("sold", BigDecimal.ZERO);
            BigDecimal receivable = bill.getOrDefault("receivable", BigDecimal.ZERO);
            BigDecimal received = bill.getOrDefault("received", BigDecimal.ZERO);
            BigDecimal soldYoY = billYoY.getOrDefault("sold", BigDecimal.ZERO);
            BigDecimal soldMoM = billMoM.getOrDefault("sold", BigDecimal.ZERO);

            Map<String, Object> r = new LinkedHashMap<>();
            r.put("month", ym);
            r.put("supply", scale(supply));
            r.put("sold", scale(sold));
            r.put("nrw", nrw(supply, sold));
            r.put("receivable", scale(receivable));
            r.put("received", scale(received));
            r.put("recovery", percent(received, receivable));
            r.put("supplyYoY", percentChange(supply, supplyYoY));
            r.put("supplyMoM", percentChange(supply, supplyMoM));
            r.put("soldYoY", percentChange(sold, soldYoY));
            r.put("soldMoM", percentChange(sold, soldMoM));
            rows.add(r);

            totalSupply = totalSupply.add(supply);
            totalSold = totalSold.add(sold);
            totalReceivable = totalReceivable.add(receivable);
            totalReceived = totalReceived.add(received);
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalSupply", scale(totalSupply));
        summary.put("totalSold", scale(totalSold));
        summary.put("nrw", nrw(totalSupply, totalSold));
        summary.put("totalReceivable", scale(totalReceivable));
        summary.put("totalReceived", scale(totalReceived));
        summary.put("recovery", percent(totalReceived, totalReceivable));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("year", year);
        result.put("rows", rows);
        result.put("summary", summary);
        return Result.success(result);
    }

    @SysLog(module = "统计报表", operation = "导出月度报表")
    @Operation(summary = "导出年度月度报表 Excel")
    @GetMapping("/monthly/export")
    public void export(@RequestParam(name = "year") int year, HttpServletResponse response) throws Exception {
        Map<String, Object> data = monthly(year).getData();
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("monthly-report-" + year, StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");

        List<ReportExcelVO> rows = new ArrayList<>();
        for (Object o : (List<?>) data.get("rows")) {
            @SuppressWarnings("unchecked")
            Map<String, Object> r = (Map<String, Object>) o;
            ReportExcelVO vo = new ReportExcelVO();
            vo.setMonth(String.valueOf(r.get("month")));
            vo.setSupply(asString(r.get("supply")));
            vo.setSold(asString(r.get("sold")));
            vo.setNrw(asString(r.get("nrw")) + "%");
            vo.setReceivable(asString(r.get("receivable")));
            vo.setReceived(asString(r.get("received")));
            vo.setRecovery(asString(r.get("recovery")) + "%");
            vo.setSupplyYoY(pctText(r.get("supplyYoY")));
            vo.setSoldYoY(pctText(r.get("soldYoY")));
            rows.add(vo);
        }
        EasyExcel.write(response.getOutputStream(), ReportExcelVO.class).sheet("月度报表").doWrite(rows);
    }

    /**
     * DMA 分区水量平衡（简化 IWA 口径，按供水公司分区）：
     * 分区供水量 = 该公司当期抄表用量合计；售水量 = 该公司当期出账用量合计；
     * 漏损水量 = 供水量 - 售水量；漏损率 = 漏损/供水×100%。
     */
    @SysLog(module = "统计报表", operation = "查询分区水量平衡")
    @Operation(summary = "DMA 分区水量平衡（按公司）")
    @GetMapping("/dma-balance")
    public Result<Map<String, Object>> dmaBalance(
            @RequestParam(name = "year", required = false) Integer year,
            @RequestParam(name = "month", required = false) Integer month) {
        LocalDate now = LocalDate.now();
        int y = year == null ? now.getYear() : year;
        int m = month == null ? now.getMonthValue() : month;
        LocalDate monthStart = LocalDate.of(y, m, 1);
        LocalDateTime start = monthStart.atStartOfDay();
        LocalDateTime end = monthStart.plusMonths(1).atStartOfDay();
        String ym = String.format("%d-%02d", y, m);

        // 分区供水量（剔除异常读数）
        Map<String, BigDecimal> supplyByCompany = new HashMap<>();
        for (Map<String, Object> row : meterReadRecordMapper.selectMaps(new QueryWrapper<MeterReadRecord>()
                .select("company_code", "IFNULL(SUM(usage_amount),0) AS v")
                .apply("COALESCE(read_time, create_time) >= {0}", start)
                .apply("COALESCE(read_time, create_time) < {0}", end)
                .ne("status", 2)
                .eq("deleted", 0)
                .isNotNull("company_code").ne("company_code", "")
                .groupBy("company_code"))) {
            supplyByCompany.put(String.valueOf(row.get("company_code")), toBigDecimal(row.get("v")));
        }

        // 分区售水量（剔除作废账单）
        Map<String, BigDecimal> billedByCompany = new HashMap<>();
        for (Map<String, Object> row : billMapper.selectMaps(new QueryWrapper<Bill>()
                .select("company_code", "IFNULL(SUM(usage_amount),0) AS v")
                .ge("generate_time", start)
                .lt("generate_time", end)
                .ne("status", 3)
                .eq("deleted", 0)
                .isNotNull("company_code").ne("company_code", "")
                .groupBy("company_code"))) {
            billedByCompany.put(String.valueOf(row.get("company_code")), toBigDecimal(row.get("v")));
        }

        // 公司名称映射
        Map<String, String> nameByCode = waterCompanyMapper.selectList(
                new QueryWrapper<WaterCompany>().eq("deleted", 0)).stream()
                .collect(java.util.stream.Collectors.toMap(WaterCompany::getCompanyCode,
                        c -> c.getCompanyName() == null ? c.getCompanyCode() : c.getCompanyName(), (a, b) -> a));

        // 合并分区（供/售任一非空即参与）
        java.util.TreeSet<String> codes = new java.util.TreeSet<>();
        codes.addAll(supplyByCompany.keySet());
        codes.addAll(billedByCompany.keySet());

        BigDecimal totalSupply = BigDecimal.ZERO;
        BigDecimal totalBilled = BigDecimal.ZERO;
        List<Map<String, Object>> items = new ArrayList<>();
        for (String code : codes) {
            BigDecimal supply = supplyByCompany.getOrDefault(code, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            BigDecimal billed = billedByCompany.getOrDefault(code, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            BigDecimal loss = supply.subtract(billed).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            // 漏损率不可能为负：售水量>供水量说明分区计量口径不齐（未抄表先出账），按0展示
            BigDecimal rate = nrw(supply, billed);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("companyCode", code);
            item.put("companyName", nameByCode.getOrDefault(code, code));
            item.put("supply", supply);
            item.put("billed", billed);
            item.put("loss", loss);
            item.put("lossRate", rate == null ? null : rate.max(BigDecimal.ZERO));
            items.add(item);
            totalSupply = totalSupply.add(supply);
            totalBilled = totalBilled.add(billed);
        }
        // 漏损率降序
        items.sort((a, b) -> {
            BigDecimal ra = a.get("lossRate") == null ? BigDecimal.valueOf(-1) : (BigDecimal) a.get("lossRate");
            BigDecimal rb = b.get("lossRate") == null ? BigDecimal.valueOf(-1) : (BigDecimal) b.get("lossRate");
            return rb.compareTo(ra);
        });

        Map<String, Object> balance = new LinkedHashMap<>();
        balance.put("supply", totalSupply.setScale(2, RoundingMode.HALF_UP));
        balance.put("billed", totalBilled.setScale(2, RoundingMode.HALF_UP));
        balance.put("loss", totalSupply.subtract(totalBilled).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP));
        balance.put("lossRate", nrw(totalSupply, totalBilled));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("month", ym);
        result.put("items", items);
        result.put("balance", balance);
        return Result.success(result);
    }

    private static BigDecimal toBigDecimal(Object v) {
        if (v == null) return BigDecimal.ZERO;
        return new BigDecimal(String.valueOf(v));
    }

    @SysLog(module = "统计报表", operation = "查询工单统计")
    @Operation(summary = "年度工单统计（月度量/完成率/类型/来源分布）")
    @GetMapping("/workorder-report")
    public Result<Map<String, Object>> workorderReport(@RequestParam(name = "year") int year) {
        java.time.LocalDateTime start = java.time.LocalDate.of(year, 1, 1).atStartOfDay();
        java.time.LocalDateTime end = java.time.LocalDate.of(year + 1, 1, 1).atStartOfDay();
        List<com.water.supply.entity.RepairOrder> all = repairOrderService.lambdaQuery()
                .ge(com.water.supply.entity.RepairOrder::getCreateTime, start)
                .lt(com.water.supply.entity.RepairOrder::getCreateTime, end)
                .eq(com.water.supply.entity.RepairOrder::getDeleted, 0)
                .list();

        // 月度行：新增/完成/完成率
        List<Map<String, Object>> rows = new ArrayList<>(12);
        for (int m = 1; m <= 12; m++) {
            java.time.LocalDate monthStart = java.time.LocalDate.of(year, m, 1);
            java.time.LocalDate monthEnd = monthStart.plusMonths(1);
            List<com.water.supply.entity.RepairOrder> created = all.stream()
                    .filter(o -> o.getCreateTime() != null
                            && !o.getCreateTime().isBefore(monthStart.atStartOfDay())
                            && o.getCreateTime().isBefore(monthEnd.atStartOfDay())).toList();
            long finished = created.stream()
                    .filter(o -> o.getStatus() != null && o.getStatus() == 2).count();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("month", String.format("%d-%02d", year, m));
            row.put("created", created.size());
            row.put("finished", finished);
            row.put("finishRate", created.isEmpty() ? null
                    : BigDecimal.valueOf(finished).divide(BigDecimal.valueOf(created.size()), 4, RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP));
            rows.add(row);
        }

        // 类型分布
        Map<String, Long> byType = new HashMap<>();
        Map<String, Long> bySource = new HashMap<>();
        long total = all.size();
        long finishedAll = all.stream().filter(o -> o.getStatus() != null && o.getStatus() == 2).count();
        for (com.water.supply.entity.RepairOrder o : all) {
            int type = o.getOrderType() == null ? 1 : o.getOrderType();
            byType.merge(type == 2 ? "现场复核" : type == 3 ? "催缴协办" : "故障维修", 1L, Long::sum);
            if (o.getAlarmId() != null) {
                bySource.merge("报警转工单", 1L, Long::sum);
            } else if (o.getTitle() != null && o.getTitle().startsWith("巡检异常")) {
                bySource.merge("巡检转工单", 1L, Long::sum);
            } else {
                bySource.merge("手工创建", 1L, Long::sum);
            }
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("total", total);
        summary.put("finished", finishedAll);
        summary.put("finishRate", total == 0 ? null
                : BigDecimal.valueOf(finishedAll).divide(BigDecimal.valueOf(total), 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("year", year);
        result.put("rows", rows);
        result.put("summary", summary);
        result.put("byType", byType);
        result.put("bySource", bySource);
        return Result.success(result);
    }

    private static BigDecimal scale(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    /** 产销差率 NRW =（供水-售水）/供水×100%，供水为0时返回 null */
    private static BigDecimal nrw(BigDecimal supply, BigDecimal sold) {
        if (supply.compareTo(BigDecimal.ZERO) <= 0) return null;
        return supply.subtract(sold).divide(supply, 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_UP);
    }

    /** 水费回收率 = 实收/应收×100%，应收为0时返回 null */
    private static BigDecimal percent(BigDecimal received, BigDecimal receivable) {
        if (receivable.compareTo(BigDecimal.ZERO) <= 0) return null;
        return received.divide(receivable, 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_UP);
    }

    /** 同比/环比增长率（%），基期为0时返回 null */
    private static BigDecimal percentChange(BigDecimal cur, BigDecimal base) {
        if (base.compareTo(BigDecimal.ZERO) <= 0) return null;
        return cur.subtract(base).divide(base, 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP);
    }

    private static String asString(Object v) {
        return v == null ? "-" : String.valueOf(v);
    }

    private static String pctText(Object v) {
        return v == null ? "-" : v + "%";
    }
}
