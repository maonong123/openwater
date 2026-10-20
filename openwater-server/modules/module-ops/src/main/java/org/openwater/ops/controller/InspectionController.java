package org.openwater.ops.controller;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.openwater.billing.util.Aggregates;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.Result;
import org.openwater.common.result.ResultCode;
import org.openwater.ops.entity.Inspection;
import org.openwater.ops.entity.RepairOrder;
import org.openwater.ops.excel.InspectionExcelVO;
import org.openwater.ops.mapper.InspectionMapper;
import org.openwater.ops.service.RepairOrderService;
import org.openwater.system.log.OperLog;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 巡检管理接口。
 * 异常上报联动：巡检发现异常时自动创建「故障维修」工单（待派单），并回写工单号。
 *
 * <p>port 自 water-supply-platform/water-data-center InspectionController（264 行逐字保真），
 * 差异九处见 plan 2026-10-19 Task 6 差异表：换源/@SysLog→权限码七端
 * （ops:inspection:page|create|finish|report-abnormal|stats|trend|export）+@OperLog 四写端
 * （create-inspection/finish-inspection/report-abnormal/inspect-export——export action 取
 * plan Task 6 口径，spec §5 作 export-inspection，备案）/路由 /api/ops/inspection/operator
 * 改 private currentOperator()（SecurityContext credentials+「系统」回退，asset
 * MeterInfoServiceImpl 同款三行款；旧 @RequestHeader X-User-Name 删除备案）/page 返回
 * {@code Result<PageResult<Inspection>>}（PageResult.of 收敛）/create 调用点 currentOperator：
 * body inspector 空时回填 credentials（块锚定 saved.getInspector()=="admin"；旧源信任 body
 * 传入——body 有值保旧语义，备案）/INS- 单号/联动 repairOrderService.create(order,operator)
 * 回填 orderNo/逻辑体逐字。
 */
@Slf4j
@RestController
@RequestMapping("/api/ops/inspection")
@RequiredArgsConstructor
public class InspectionController {

    private static final AtomicLong SEQ = new AtomicLong(System.currentTimeMillis() % 100000);
    private final InspectionMapper inspectionMapper;
    private final RepairOrderService repairOrderService;

    private static String nextInspectNo() {
        return "INS-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
                + String.format("%05d", SEQ.incrementAndGet() % 100000);
    }

    @PreAuthorize("@ss.hasPermi('ops:inspection:page')")
    @GetMapping("/page")
    public Result<PageResult<Inspection>> page(
            @RequestParam(name = "current", defaultValue = "1") long current,
            @RequestParam(name = "size", defaultValue = "10") long size,
            @RequestParam(name = "status", required = false) Integer status,
            @RequestParam(name = "inspectType", required = false) Integer inspectType,
            @RequestParam(name = "keyword", required = false) String keyword) {
        LambdaQueryWrapper<Inspection> w = new LambdaQueryWrapper<>();
        w.eq(Inspection::getDeleted, 0)
                .eq(status != null, Inspection::getStatus, status)
                .eq(inspectType != null, Inspection::getInspectType, inspectType)
                .and(StringUtils.hasText(keyword), wr -> wr
                        .like(Inspection::getInspectNo, keyword)
                        .or().like(Inspection::getInspector, keyword)
                        .or().like(Inspection::getAddress, keyword))
                .orderByAsc(Inspection::getStatus)
                .orderByAsc(Inspection::getPlanDate)
                .orderByDesc(Inspection::getCreateTime);
        Page<Inspection> p = inspectionMapper.selectPage(new Page<>(current, size), w);
        return Result.success(PageResult.of(p.getTotal(), current, size, p.getRecords()));
    }

    @PreAuthorize("@ss.hasPermi('ops:inspection:create')")
    @OperLog(module = "ops", action = "create-inspection")
    @PostMapping("/create")
    public Result<Inspection> create(@RequestBody Inspection inspection) {
        if (!StringUtils.hasText(inspection.getAddress()) || inspection.getInspectType() == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "巡检类型与位置不能为空");
        }
        inspection.setId(null);
        inspection.setInspectNo(nextInspectNo());
        inspection.setStatus(Inspection.ST_PENDING);
        inspection.setDeleted(0);
        if (inspection.getPlanDate() == null) inspection.setPlanDate(java.time.LocalDate.now());
        // 备案（差异#5 create 调用点 currentOperator）：旧源信任 body 传入 inspector——
        // 空时以 SecurityContext credentials 回填（块锚定 saved.getInspector()=="admin"），body 有值保旧语义
        if (!StringUtils.hasText(inspection.getInspector())) {
            inspection.setInspector(currentOperator());
        }
        inspectionMapper.insert(inspection);
        log.info("巡检任务创建: {}", inspection.getInspectNo());
        return Result.success(inspection);
    }

    @PreAuthorize("@ss.hasPermi('ops:inspection:finish')")
    @OperLog(module = "ops", action = "finish-inspection")
    @PostMapping("/finish/{id}")
    public Result<Inspection> finish(@PathVariable("id") Long id,
                                     @RequestParam(name = "result", required = false) String result) {
        Inspection inspection = mustGet(id);
        Inspection update = new Inspection();
        update.setId(id);
        update.setStatus(Inspection.ST_FINISHED);
        update.setResult(StringUtils.hasText(result) ? result : "巡检无异常");
        update.setFinishTime(LocalDateTime.now());
        inspectionMapper.updateById(update);
        return Result.success(inspectionMapper.selectById(id));
    }

    @PreAuthorize("@ss.hasPermi('ops:inspection:report-abnormal')")
    @OperLog(module = "ops", action = "report-abnormal")
    @PostMapping("/report-abnormal/{id}")
    public Result<Inspection> reportAbnormal(@PathVariable("id") Long id,
                                             @RequestParam("desc") String desc) {
        Inspection inspection = mustGet(id);
        if (!StringUtils.hasText(desc)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "异常描述不能为空");
        }
        // 联动创建维修工单
        RepairOrder order = new RepairOrder();
        order.setOrderType(RepairOrder.TYPE_REPAIR);
        order.setPriority(Inspection.ST_ABNORMAL == inspection.getStatus() ? 2 : 2);
        order.setTitle("巡检异常：" + typeText(inspection.getInspectType()) + " - " + inspection.getAddress());
        order.setDescription(desc);
        order.setCompanyCode(inspection.getCompanyCode());
        RepairOrder created = repairOrderService.create(order, currentOperator());

        Inspection update = new Inspection();
        update.setId(id);
        update.setStatus(Inspection.ST_ABNORMAL);
        update.setAbnormalDesc(desc);
        update.setOrderNo(created.getOrderNo());
        update.setFinishTime(LocalDateTime.now());
        inspectionMapper.updateById(update);
        log.info("巡检异常上报联动工单: inspectNo={}, orderNo={}", inspection.getInspectNo(), created.getOrderNo());
        return Result.success(inspectionMapper.selectById(id));
    }

    @PreAuthorize("@ss.hasPermi('ops:inspection:stats')")
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        // 按状态分组计数（SQL 聚合；status 为 null 归入 -1 组，不计入三个业务状态）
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

    /**
     * 按日巡检趋势（近 N 天）：每日新建/完成/异常上报数量。
     */
    @PreAuthorize("@ss.hasPermi('ops:inspection:trend')")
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

        var fmt = DateTimeFormatter.ofPattern("MM-dd");
        List<Map<String, Object>> rows = new ArrayList<>();
        for (int i = 0; i < d; i++) {
            java.time.LocalDate day = start.plusDays(i);
            Map<String, Long> v = byDay.getOrDefault(day.toString(),
                    Map.of("total", 0L, "finished", 0L, "abnormal", 0L));
            Map<String, Object> row = new HashMap<>();
            row.put("date", day.format(fmt));
            row.put("created", v.get("total"));
            row.put("finished", v.get("finished"));
            row.put("abnormal", v.get("abnormal"));
            rows.add(row);
        }
        return Result.success(rows);
    }

    @PreAuthorize("@ss.hasPermi('ops:inspection:export')")
    @OperLog(module = "ops", action = "inspect-export")
    @GetMapping("/export")
    public void export(@RequestParam(name = "inspectType", required = false) Integer inspectType,
                       @RequestParam(name = "status", required = false) Integer status,
                       @RequestParam(name = "keyword", required = false) String keyword,
                       HttpServletResponse response) throws Exception {
        LambdaQueryWrapper<Inspection> w = new LambdaQueryWrapper<>();
        w.eq(Inspection::getDeleted, 0)
                .eq(status != null, Inspection::getStatus, status)
                .eq(inspectType != null, Inspection::getInspectType, inspectType)
                .and(StringUtils.hasText(keyword), wr -> wr
                        .like(Inspection::getInspectNo, keyword)
                        .or().like(Inspection::getInspector, keyword)
                        .or().like(Inspection::getAddress, keyword))
                .orderByAsc(Inspection::getStatus)
                .orderByDesc(Inspection::getCreateTime);
        List<Inspection> all = inspectionMapper.selectList(w);
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("inspections", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");
        var fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        List<InspectionExcelVO> rows = new ArrayList<>();
        for (Inspection i : all) {
            InspectionExcelVO vo = new InspectionExcelVO();
            vo.setInspectNo(i.getInspectNo());
            vo.setInspectType(typeText(i.getInspectType()));
            vo.setAddress(i.getAddress());
            vo.setCompanyCode(i.getCompanyCode());
            vo.setInspector(i.getInspector());
            vo.setPlanDate(i.getPlanDate() == null ? "-" : i.getPlanDate().toString());
            vo.setStatus(i.getStatus() == null ? "-" : (i.getStatus() == 1 ? "已完成" : i.getStatus() == 2 ? "异常上报" : "待巡检"));
            vo.setResult(i.getResult());
            vo.setAbnormalDesc(i.getAbnormalDesc());
            vo.setOrderNo(i.getOrderNo());
            vo.setFinishTime(i.getFinishTime() == null ? "-" : i.getFinishTime().format(fmt));
            rows.add(vo);
        }
        EasyExcel.write(response.getOutputStream(), InspectionExcelVO.class).sheet("巡检任务").doWrite(rows);
    }

    private Inspection mustGet(Long id) {
        Inspection inspection = inspectionMapper.selectById(id);
        if (inspection == null || inspection.getDeleted() == 1) {
            throw new BusinessException(ResultCode.NOT_FOUND, "巡检任务不存在：" + id);
        }
        return inspection;
    }

    private static String typeText(Integer t) {
        if (t == null) return "巡检";
        return t == 2 ? "表井巡检" : t == 3 ? "大表核查" : "管网巡检";
    }

    /**
     * 当前操作者 username：principal=userId / credentials=username（AuthController#profile
     * 同款读取，spec §1）；取不到回退「系统」（差异#5，IcCardServiceImpl/asset 先例同款三行款）。
     */
    private String currentOperator() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getCredentials() == null) {
            return "系统";
        }
        String username = String.valueOf(auth.getCredentials());
        return StringUtils.hasText(username) ? username : "系统";
    }
}
