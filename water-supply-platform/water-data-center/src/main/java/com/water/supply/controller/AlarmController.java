package com.water.supply.controller;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.water.supply.annotation.SysLog;
import com.water.supply.entity.Alarm;
import com.water.supply.excel.AlarmExcelVO;
import com.water.supply.result.Result;
import com.water.supply.service.AlarmService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 统一报警中心接口
 */
@RestController
@RequestMapping("/alarm")
@RequiredArgsConstructor
public class AlarmController {

    private final AlarmService alarmService;

    @SysLog(module = "报警中心", operation = "查询报警")
    @Operation(summary = "分页查询报警")
    @GetMapping("/page")
    public Result<Page<Alarm>> page(
            @RequestParam(name = "current", defaultValue = "1") long current,
            @RequestParam(name = "size", defaultValue = "10") long size,
            @RequestParam(name = "alarmType", required = false) String alarmType,
            @RequestParam(name = "level", required = false) Integer level,
            @RequestParam(name = "status", required = false) Integer status) {
        return Result.success(alarmService.page(current, size, alarmType, level, status));
    }

    @Operation(summary = "未处理报警统计（角标用）")
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        return Result.success(alarmService.unhandledStats());
    }

    @Operation(summary = "处理时效统计（平均时长/24h处理率/超时未处理）")
    @GetMapping("/timeliness")
    public Result<Map<String, Object>> timeliness() {
        return Result.success(alarmService.timeliness());
    }

    @SysLog(module = "报警中心", operation = "导出报警")
    @Operation(summary = "导出报警 Excel（同筛选条件）")
    @GetMapping("/export")
    public void export(@RequestParam(name = "alarmType", required = false) String alarmType,
                       @RequestParam(name = "level", required = false) Integer level,
                       @RequestParam(name = "status", required = false) Integer status,
                       HttpServletResponse response) throws Exception {
        Page<Alarm> page = alarmService.page(1, 100000, alarmType, level, status);
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("alarms", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");
        List<AlarmExcelVO> rows = new ArrayList<>();
        for (Alarm a : page.getRecords()) {
            AlarmExcelVO vo = new AlarmExcelVO();
            vo.setLevel(a.getLevel() == null ? "-" : (a.getLevel() == 3 ? "紧急" : a.getLevel() == 2 ? "重要" : "一般"));
            vo.setAlarmType(a.getAlarmType());
            vo.setTitle(a.getTitle());
            vo.setContent(a.getContent());
            vo.setCompanyCode(a.getCompanyCode());
            vo.setStatus(a.getStatus() != null && a.getStatus() == 0 ? "未处理" : "已处理");
            vo.setHandler(a.getHandler());
            vo.setHandleRemark(a.getHandleRemark());
            vo.setCreateTime(a.getCreateTime() == null ? "-"
                    : a.getCreateTime().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
            rows.add(vo);
        }
        EasyExcel.write(response.getOutputStream(), AlarmExcelVO.class).sheet("报警列表").doWrite(rows);
    }

    @SysLog(module = "报警中心", operation = "手动扫描")
    @Operation(summary = "手动触发报警扫描")
    @PostMapping("/scan")
    public Result<Map<String, Integer>> scan() {
        return Result.success(alarmService.scan());
    }

    @SysLog(module = "报警中心", operation = "处理报警")
    @Operation(summary = "处理报警（闭环）")
    @PostMapping("/handle/{id}")
    public Result<Alarm> handle(@PathVariable("id") Long id,
                                @RequestParam(name = "remark", required = false) String remark,
                                @RequestHeader(value = "X-User-Name", required = false) String handler) {
        String operator = (handler == null || handler.isBlank()) ? "系统" : handler;
        return Result.success(alarmService.handle(id, remark, operator));
    }
}
