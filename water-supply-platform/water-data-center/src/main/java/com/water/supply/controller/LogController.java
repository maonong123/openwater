package com.water.supply.controller;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.water.supply.entity.SysLog;
import com.water.supply.excel.LogExcelVO;
import com.water.supply.mapper.SysLogMapper;
import com.water.supply.result.Result;
import com.water.supply.service.UserRoleService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/log")
@RequiredArgsConstructor
public class LogController {

    private final SysLogMapper sysLogMapper;
    private final UserRoleService userRoleService;

    @GetMapping("/page")
    public Result<Page<SysLog>> page(
            @RequestParam(name = "current", defaultValue = "1") long current,
            @RequestParam(name = "size", defaultValue = "10") long size,
            @RequestParam(name = "module", required = false) String module,
            @RequestParam(name = "operatorName", required = false) String operatorName,
            @RequestParam(name = "status", required = false) Integer status) {
        Page<SysLog> page = sysLogMapper.selectPage(new Page<>(current, size), buildWrapper(module, operatorName, status));
        return Result.success(page);
    }

    private LambdaQueryWrapper<SysLog> buildWrapper(String module, String operatorName, Integer status) {
        LambdaQueryWrapper<SysLog> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(module)) {
            wrapper.eq(SysLog::getModule, module);
        }
        if (StringUtils.hasText(operatorName)) {
            wrapper.eq(SysLog::getOperatorName, operatorName);
        }
        if (status != null) {
            wrapper.eq(SysLog::getStatus, status);
        }
        wrapper.orderByDesc(SysLog::getCreateTime);
        return wrapper;
    }

    @Operation(summary = "导出操作日志 Excel（同筛选条件）")
    @GetMapping("/export")
    public void export(@RequestParam(name = "module", required = false) String module,
                       @RequestParam(name = "operatorName", required = false) String operatorName,
                       @RequestParam(name = "status", required = false) Integer status,
                       HttpServletResponse response) throws Exception {
        List<SysLog> logs = sysLogMapper.selectList(buildWrapper(module, operatorName, status));
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("operation-logs", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");
        List<LogExcelVO> rows = new ArrayList<>();
        for (SysLog log : logs) {
            LogExcelVO vo = new LogExcelVO();
            vo.setModule(log.getModule());
            vo.setOperation(log.getOperation());
            vo.setOperatorName(log.getOperatorName());
            vo.setIp(log.getIp());
            vo.setStatus(log.getStatus() != null && log.getStatus() == 1 ? "成功" : "失败");
            vo.setCostTime(log.getCostTime() + " ms");
            vo.setErrorMsg(log.getErrorMsg());
            vo.setCreateTime(log.getCreateTime() == null ? "-"
                    : log.getCreateTime().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
            rows.add(vo);
        }
        EasyExcel.write(response.getOutputStream(), LogExcelVO.class).sheet("操作日志").doWrite(rows);
    }

    @GetMapping("/modules")
    public Result<List<String>> getModules() {
        List<String> modules = sysLogMapper.selectObjs(
                new LambdaQueryWrapper<SysLog>()
                        .select(SysLog::getModule)
                        .isNotNull(SysLog::getModule)
                        .ne(SysLog::getModule, "")
                        .groupBy(SysLog::getModule)
        ).stream().map(Object::toString).toList();
        return Result.success(modules);
    }

    @GetMapping("/operators")
    public Result<List<Map<String, Object>>> getOperators() {
        List<SysLog> logs = sysLogMapper.selectList(
                new LambdaQueryWrapper<SysLog>()
                        .select(SysLog::getOperatorId, SysLog::getOperatorName)
                        .isNotNull(SysLog::getOperatorName)
                        .ne(SysLog::getOperatorName, "")
                        .ne(SysLog::getOperatorName, "系统")
                        .groupBy(SysLog::getOperatorId, SysLog::getOperatorName)
        );
        // userId -> 职位（角色名，多角色用「、」连接）
        Map<Long, String> roleNamesByUser = userRoleService.roleNamesByUserId();
        List<Map<String, Object>> result = logs.stream().map(log -> {
            Map<String, Object> m = new HashMap<>();
            m.put("userId", log.getOperatorId());
            m.put("userName", log.getOperatorName());
            m.put("roleName", log.getOperatorId() == null ? null
                    : roleNamesByUser.getOrDefault(log.getOperatorId(), ""));
            return m;
        }).toList();
        return Result.success(result);
    }
}
