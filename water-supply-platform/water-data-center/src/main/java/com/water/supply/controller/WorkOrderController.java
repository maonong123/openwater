package com.water.supply.controller;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.water.supply.annotation.SysLog;
import com.water.supply.entity.RepairOrder;
import com.water.supply.excel.WorkOrderExcelVO;
import com.water.supply.result.Result;
import com.water.supply.service.RepairOrderService;
import com.water.supply.util.Aggregates;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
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
 * 维修工单接口（报警联动派单→处置→闭环）
 */
@RestController
@RequestMapping("/workorder")
@RequiredArgsConstructor
public class WorkOrderController {

    private final RepairOrderService repairOrderService;

    @SysLog(module = "工单管理", operation = "查询工单")
    @Operation(summary = "分页查询工单")
    @GetMapping("/page")
    public Result<Page<RepairOrder>> page(
            @RequestParam(name = "current", defaultValue = "1") long current,
            @RequestParam(name = "size", defaultValue = "10") long size,
            @RequestParam(name = "status", required = false) Integer status,
            @RequestParam(name = "orderType", required = false) Integer orderType,
            @RequestParam(name = "keyword", required = false) String keyword) {
        return Result.success(repairOrderService.page(current, size, status, orderType, keyword));
    }

    @SysLog(module = "工单管理", operation = "导出工单")
    @Operation(summary = "导出工单 Excel（同筛选条件）")
    @GetMapping("/export")
    public void export(@RequestParam(name = "status", required = false) Integer status,
                       @RequestParam(name = "orderType", required = false) Integer orderType,
                       @RequestParam(name = "keyword", required = false) String keyword,
                       HttpServletResponse response) throws Exception {
        Page<RepairOrder> page = repairOrderService.page(1, 100000, status, orderType, keyword);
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

    @SysLog(module = "工单管理", operation = "创建工单")
    @Operation(summary = "创建工单（alarmId 非空则联动闭环来源报警）")
    @PostMapping("/create")
    public Result<RepairOrder> create(@RequestBody RepairOrder order) {
        return Result.success(repairOrderService.create(order, null));
    }

    @SysLog(module = "工单管理", operation = "派单")
    @Operation(summary = "派单（指定处理人）")
    @PostMapping("/dispatch/{id}")
    public Result<RepairOrder> dispatch(@PathVariable("id") Long id,
                                        @RequestParam("handler") String handler) {
        return Result.success(repairOrderService.dispatch(id, handler, null));
    }

    @SysLog(module = "工单管理", operation = "完成工单")
    @Operation(summary = "完成工单（填写处理结果）")
    @PostMapping("/finish/{id}")
    public Result<RepairOrder> finish(@PathVariable("id") Long id,
                                      @RequestParam(name = "result", required = false) String result) {
        return Result.success(repairOrderService.finish(id, result));
    }

    @Operation(summary = "工单统计")
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        return Result.success(repairOrderService.stats());
    }

    @Operation(summary = "时效统计（平均派单/完成时长、24h完成率、超时未完成）")
    @GetMapping("/timeliness")
    public Result<Map<String, Object>> timeliness() {
        return Result.success(repairOrderService.timeliness());
    }

    /**
     * 按日时效趋势（近 N 天）：每日新建/完成数量 + 当日完成工单的平均完成时长。
     */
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
}
