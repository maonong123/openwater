package org.openwater.ops.controller;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.Result;
import org.openwater.ops.entity.Alarm;
import org.openwater.ops.excel.AlarmExcelVO;
import org.openwater.ops.service.AlarmService;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 统一报警中心接口。
 *
 * <p>port 自 water-supply-platform/water-data-center AlarmController（108 行逐字保真）。
 * T10 G1 补落盘备案（orchestrator 指令裁定）：plan Task 6 漏列本控制器——spec §5 端点矩阵
 * （35 端）含本六端+spec §6 逐字口径+V13 种子 5011~5016 六码均要求而 plan 无任务创建，
 * 归 T10 自建，WorkOrderController 1dc20cc 先例同款差异表六处：
 * ①路由 /alarm→/api/ops/alarm（spec §5 矩阵）；
 * ②旧 @SysLog+@Operation(swagger)→权限码六端 {@code ops:alarm:page|stats|timeliness|
 * export|scan|handle}（V13 种子逐字）+@OperLog 恰三写端（action=scan-alarm/handle-alarm/
 * export-alarm，spec §5 矩阵注写 3；读三端 page/stats/timeliness 零挂牌）；
 * ③page 返回 {@code Result<Page<Alarm>>}→{@code Result<PageResult<Alarm>>}
 * （PageResult.of 收敛，WorkOrderController/Billing 先例同款）；
 * ④handle 的 @RequestHeader X-User-Name 不迁——currentOperator() 取 SecurityContext
 * credentials+「系统」回退（D-O6/spec §6 备案，三行款）；
 * ⑤export 行源 alarmService.page(1,100000)→listForExport()（plan Task 4 差异表
 * 「listForExport 收敛新增」接口定稿形态，9 列循环逐字保留）；
 * ⑥scan 返回型 {@code Result<Map<String,Integer>>}→{@code Result<Map<String,Object>>}
 * （接口定稿形态，impl 同款备案）；page/stats/timeliness/export 逻辑体逐字。
 */
@RestController
@RequestMapping("/api/ops/alarm")
@RequiredArgsConstructor
public class AlarmController {

    private final AlarmService alarmService;

    @PreAuthorize("@ss.hasPermi('ops:alarm:page')")
    @GetMapping("/page")
    public Result<PageResult<Alarm>> page(
            @RequestParam(name = "current", defaultValue = "1") long current,
            @RequestParam(name = "size", defaultValue = "10") long size,
            @RequestParam(name = "alarmType", required = false) String alarmType,
            @RequestParam(name = "level", required = false) Integer level,
            @RequestParam(name = "status", required = false) Integer status) {
        IPage<Alarm> p = alarmService.page(current, size, alarmType, level, status);
        return Result.success(PageResult.of(p.getTotal(), current, size, p.getRecords())); // 差异③
    }

    @PreAuthorize("@ss.hasPermi('ops:alarm:stats')")
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        return Result.success(alarmService.unhandledStats());
    }

    @PreAuthorize("@ss.hasPermi('ops:alarm:timeliness')")
    @GetMapping("/timeliness")
    public Result<Map<String, Object>> timeliness() {
        return Result.success(alarmService.timeliness());
    }

    @PreAuthorize("@ss.hasPermi('ops:alarm:export')")
    @OperLog(module = "ops", action = "export-alarm")
    @GetMapping("/export")
    public void export(@RequestParam(name = "alarmType", required = false) String alarmType,
                       @RequestParam(name = "level", required = false) Integer level,
                       @RequestParam(name = "status", required = false) Integer status,
                       HttpServletResponse response) throws Exception {
        List<Alarm> records = alarmService.listForExport(alarmType, level, status); // 差异⑤
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("alarms", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");
        List<AlarmExcelVO> rows = new ArrayList<>();
        for (Alarm a : records) {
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

    @PreAuthorize("@ss.hasPermi('ops:alarm:scan')")
    @OperLog(module = "ops", action = "scan-alarm")
    @PostMapping("/scan")
    public Result<Map<String, Object>> scan() { // 差异⑥
        return Result.success(alarmService.scan());
    }

    @PreAuthorize("@ss.hasPermi('ops:alarm:handle')")
    @OperLog(module = "ops", action = "handle-alarm")
    @PostMapping("/handle/{id}")
    public Result<Alarm> handle(@PathVariable("id") Long id,
                                @RequestParam(name = "remark", required = false) String remark) {
        // 差异④：旧 @RequestHeader X-User-Name 不迁——credentials+「系统」回退（spec §6 备案）
        return Result.success(alarmService.handle(id, remark, currentOperator()));
    }

    /**
     * 当前操作者 username：principal=userId / credentials=username（AuthController#profile
     * 同款读取，spec §1）；取不到回退「系统」（差异④，WorkOrderController 先例同款三行款）。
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
