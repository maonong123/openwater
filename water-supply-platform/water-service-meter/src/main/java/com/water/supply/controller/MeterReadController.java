package com.water.supply.controller;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.water.supply.excel.MeterExcelVO;
import com.water.supply.annotation.SysLog;
import com.water.supply.entity.MeterReadRecord;
import com.water.supply.exception.BusinessException;
import com.water.supply.result.Result;
import com.water.supply.result.ResultCode;
import com.water.supply.security.InternalApi;
import com.water.supply.service.MeterReadService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 抄表业务接口
 */
@RestController
@RequestMapping("/meter")
@RequiredArgsConstructor
public class MeterReadController {

    private final MeterReadService meterReadService;

    @SysLog(module = "抄表管理", operation = "提交抄表")
    @Operation(summary = "提交抄表记录")
    @PostMapping("/submit")
    @InternalApi
    public Result<MeterReadRecord> submit(@RequestBody MeterReadRecord record) {
        return Result.success(meterReadService.submitMeterRead(record));
    }

    @SysLog(module = "抄表管理", operation = "查询抄表")
    @Operation(summary = "分页查询抄表记录")
    @GetMapping("/page")
    public Result<Page<MeterReadRecord>> page(@RequestParam(name = "current", defaultValue = "1") long current,
                                              @RequestParam(name = "size", defaultValue = "10") long size,
                                              @RequestParam(name = "companyCode", required = false) String companyCode,
                                              @RequestParam(name = "status", required = false) Integer status) {
        return Result.success(meterReadService.lambdaQuery()
                .eq(companyCode != null && !companyCode.isBlank(),
                        MeterReadRecord::getCompanyCode, companyCode)
                .eq(status != null, MeterReadRecord::getStatus, status)
                .orderByDesc(MeterReadRecord::getReadTime)
                .page(new Page<>(current, size)));
    }

    @SysLog(module = "抄表管理", operation = "异常标记正常")
    @Operation(summary = "异常记录标记为正常（待出账）")
    @PostMapping("/mark-normal/{id}")
    public Result<Boolean> markNormal(@PathVariable("id") Long id) {
        MeterReadRecord record = meterReadService.getById(id);
        if (record == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "抄表记录不存在");
        }
        if (record.getStatus() == null || record.getStatus() != 2) {
            throw new BusinessException(ResultCode.METER_READ_FAILED, "仅异常记录可标记");
        }
        MeterReadRecord update = new MeterReadRecord();
        update.setId(id);
        update.setStatus(0);
        meterReadService.updateById(update);
        return Result.success(true);
    }

    @Operation(summary = "异常抄表记录数量（供前端角标）")
    @GetMapping("/anomaly-count")
    public Result<Long> anomalyCount() {
        return Result.success(meterReadService.lambdaQuery()
                .eq(MeterReadRecord::getStatus, 2)
                .count());
    }

    @SysLog(module = "抄表管理", operation = "导出抄表")
    @Operation(summary = "导出抄表记录为 Excel")
    @GetMapping("/export")
    public void export(HttpServletResponse response) throws Exception {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("meter-records", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");
        List<MeterExcelVO> data = meterReadService.listForExport();
        EasyExcel.write(response.getOutputStream(), MeterExcelVO.class).sheet("抄表记录").doWrite(data);
    }

    @SysLog(module = "抄表管理", operation = "导入抄表")
    @Operation(summary = "从 Excel 导入抄表记录")
    @PostMapping("/import")
    public Result<Integer> importExcel(@RequestParam("file") MultipartFile file) throws Exception {
        java.io.InputStream inputStream = file.getInputStream();
        java.util.List<MeterExcelVO> list = EasyExcel.read(inputStream, MeterExcelVO.class, null)
                .sheet()
                .doReadSync();
        int count = meterReadService.importFromExcel(list);
        return Result.success(count);
    }

    @Operation(summary = "下载导入模板（空 Excel，含表头和示例行）")
    @GetMapping("/template")
    public void template(HttpServletResponse response) throws Exception {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("meter-import-template", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");
        // 一行示例数据，方便用户对照填写
        MeterExcelVO sample = new MeterExcelVO();
        sample.setCustomerNo("CUST-001");
        sample.setCustomerName("张三");
        sample.setCompanyCode("HQ001");
        sample.setMeterNo("METER-A001");
        sample.setLastRead(java.math.BigDecimal.ZERO);
        sample.setCurrentRead(java.math.BigDecimal.valueOf(100));
        sample.setUsageAmount(java.math.BigDecimal.valueOf(100));
        EasyExcel.write(response.getOutputStream(), MeterExcelVO.class)
                .sheet("抄表记录")
                .doWrite(java.util.List.of(sample));
    }
}
