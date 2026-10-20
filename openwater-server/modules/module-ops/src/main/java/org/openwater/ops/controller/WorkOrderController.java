package org.openwater.ops.controller;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.openwater.billing.util.Aggregates;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.Result;
import org.openwater.ops.entity.RepairOrder;
import org.openwater.ops.excel.WorkOrderExcelVO;
import org.openwater.ops.service.RepairOrderService;
import org.openwater.system.log.OperLog;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 维修工单接口（报警联动派单→处置→闭环）。
 *
 * <p>port 自 water-supply-platform/water-data-center WorkOrderController（172 行逐字保真）。
 * 归属备案（orchestrator 编排裁定）：plan Task 6 漏列本控制器——spec §5 端点矩阵（35 端）
 * 含 WorkOrderController 8 端，归入本任务自建，差异照 plan Task 7 ReportController 同款
 * 差异表：换源/@SysLog→权限码八端（ops:workorder:page|stats|timeliness|trend|export|
 * create|dispatch|finish）+@OperLog 四写端（action 名照 spec §5 矩阵：create-workorder/
 * dispatch-workorder/finish-workorder/export-workorder）/路由 /api/ops/workorder/
 * create 端 operator 取 SecurityContext credentials+「系统」回退（旧传 null 占位修正，
 * spec §6 备案；dispatch 的 dispatcher 槽传值同款——旧 null 由 impl 落「系统」）/finish
 * 无 operator 槽位逐字保留/page 返回 {@code Result<PageResult<RepairOrder>>}
 * （PageResult.of 收敛，impl 契约 IPage）/page/stats/timeliness/trend/export 逻辑体逐字
 * （trend days clamp 7..60+补零行；无单测——controller 无单测先例 Billing/Payment/
 * MeterRead 同款，trend 内联逻辑归 T9 Gate 冒烟覆盖）。
 */
@RestController
@RequestMapping("/api/ops/workorder")
@RequiredArgsConstructor
public class WorkOrderController {

    private final RepairOrderService repairOrderService;

    @PreAuthorize("@ss.hasPermi('ops:workorder:page')")
    @GetMapping("/page")
    public Result<PageResult<RepairOrder>> page(
            @RequestParam(name = "current", defaultValue = "1") long current,
            @RequestParam(name = "size", defaultValue = "10") long size,
            @RequestParam(name = "status", required = false) Integer status,
            @RequestParam(name = "orderType", required = false) Integer orderType,
            @RequestParam(name = "keyword", required = false) String keyword) {
        IPage<RepairOrder> p = repairOrderService.page(current, size, status, orderType, keyword);
        return Result.success(PageResult.of(p.getTotal(), current, size, p.getRecords()));
    }

    @PreAuthorize("@ss.hasPermi('ops:workorder:export')")
    @OperLog(module = "ops", action = "export-workorder")
    @GetMapping("/export")
    public void export(@RequestParam(name = "status", required = false) Integer status,
                       @RequestParam(name = "orderType", required = false) Integer orderType,
                       @RequestParam(name = "keyword", required = false) String keyword,
                       HttpServletResponse response) throws Exception {
        IPage<RepairOrder> page = repairOrderService.page(1, 100000, status, orderType, keyword);
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("work-orders", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");
        List<WorkOrderExcelVO> rows = new ArrayList<>();
        var fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        for (RepairOrder o : page.getRecords()) {
            WorkOrderExcelVO vo = new WorkOrderExcelVO();
            vo.setOrderNo(o.getOrderNo());
            vo.setOrderType(o.getOrderType() == null ? "-" : (o.getOrderType() == 2 ? "现场复核" : o.getOrderType() == 3 ? "催缴协办" : "故障维修"));
            vo.setTitle(o.getTitle());
            vo.setPriority(o.getPriority() == null ? "-" : (o.getPriority() == 3 ? "紧急" : o.getPriority() == 2 ? "重要" : "一般"));
            vo.setStatus(o.getStatus() == null ? "-" : (o.getStatus() == 1 ? "处理中" : o.getStatus() == 2 ? "已完成" : "待派单"));
            vo.setHandler(o.getHandler());
            vo.setDispatcher(o.getDispatcher());
            vo.setResult(o.getResult());
            vo.setCreateTime(o.getCreateTime() == null ? "-" : o.getCreateTime().format(fmt));
            vo.setFinishTime(o.getFinishTime() == null ? "-" : o.getFinishTime().format(fmt));
            rows.add(vo);
        }
        EasyExcel.write(response.getOutputStream(), WorkOrderExcelVO.class).sheet("维修工单").doWrite(rows);
    }

    @PreAuthorize("@ss.hasPermi('ops:workorder:create')")
    @OperLog(module = "ops", action = "create-workorder")
    @PostMapping("/create")
    public Result<RepairOrder> create(@RequestBody RepairOrder order) {
        // 备案（spec §6）：旧传 null 占位——SecurityContext credentials+「系统」回退修正
        return Result.success(repairOrderService.create(order, currentOperator()));
    }

    @PreAuthorize("@ss.hasPermi('ops:workorder:dispatch')")
    @OperLog(module = "ops", action = "dispatch-workorder")
    @PostMapping("/dispatch/{id}")
    public Result<RepairOrder> dispatch(@PathVariable("id") Long id,
                                        @RequestParam("handler") String handler) {
        // 备案（spec §6 dispatch 传值同款）：旧传 null dispatcher（impl 落「系统」）——credentials 修正
        return Result.success(repairOrderService.dispatch(id, handler, currentOperator()));
    }

    @PreAuthorize("@ss.hasPermi('ops:workorder:finish')")
    @OperLog(module = "ops", action = "finish-workorder")
    @PostMapping("/finish/{id}")
    public Result<RepairOrder> finish(@PathVariable("id") Long id,
                                      @RequestParam(name = "result", required = false) String result) {
        return Result.success(repairOrderService.finish(id, result));
    }

    @PreAuthorize("@ss.hasPermi('ops:workorder:stats')")
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        return Result.success(repairOrderService.stats());
    }

    @PreAuthorize("@ss.hasPermi('ops:workorder:timeliness')")
    @GetMapping("/timeliness")
    public Result<Map<String, Object>> timeliness() {
        return Result.success(repairOrderService.timeliness());
    }

    /**
     * 按日时效趋势（近 N 天）：每日新建/完成数量 + 当日完成工单的平均完成时长。
     */
    @PreAuthorize("@ss.hasPermi('ops:workorder:trend')")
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

    /**
     * 当前操作者 username：principal=userId / credentials=username（AuthController#profile
     * 同款读取，spec §1）；取不到回退「系统」（create/dispatch 传值备案，asset 先例同款三行款）。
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
