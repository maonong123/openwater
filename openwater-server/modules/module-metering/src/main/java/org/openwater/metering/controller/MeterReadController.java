package org.openwater.metering.controller;

import com.alibaba.excel.EasyExcel;
import lombok.RequiredArgsConstructor;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.Result;
import org.openwater.metering.entity.MeterReadRecord;
import org.openwater.metering.excel.MeterExcelVO;
import org.openwater.metering.service.MeterReadService;
import org.openwater.system.log.OperLog;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import jakarta.servlet.http.HttpServletResponse;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 仪表计量·抄表管理端点（7 端点=spec §5 端点矩阵 #1~#7：D-M2 旧 @InternalApi 收编为
 * 登录+权限码；写端点 3+export 1 共 4 处挂 @OperLog(module="metering")）。
 *
 * <p>鉴权：方法级 {@code @PreAuthorize("@ss.hasPermi(...)")}（bean "ss"；admin 直通、
 * 其他人按 PermsLoader 权限码，operator 未授 metering:* → 403 负检查样本）。
 * 权限码唯一事实源=V7__metering_seed.sql BUTTON 行。
 */
@RestController
@RequestMapping("/api/metering/meter")
@RequiredArgsConstructor
public class MeterReadController {

    private final MeterReadService meterReadService;

    @PreAuthorize("@ss.hasPermi('metering:meter:submit')")
    @OperLog(module = "metering", action = "submit-meter-read")
    @PostMapping("/submit")
    public Result<MeterReadRecord> submit(@RequestBody MeterReadRecord record) {
        return Result.success(meterReadService.submitMeterRead(record));
    }

    @PreAuthorize("@ss.hasPermi('metering:meter:query')")
    @GetMapping("/page")
    public Result<PageResult<MeterReadRecord>> page(@RequestParam(name = "current", defaultValue = "1") long current,
                                                    @RequestParam(name = "size", defaultValue = "10") long size,
                                                    @RequestParam(name = "companyCode", required = false) String companyCode,
                                                    @RequestParam(name = "status", required = false) Integer status) {
        return Result.success(meterReadService.page(current, size, companyCode, status));
    }

    @PreAuthorize("@ss.hasPermi('metering:meter:mark-normal')")
    @OperLog(module = "metering", action = "mark-normal")
    @PostMapping("/mark-normal/{id}")
    public Result<Boolean> markNormal(@PathVariable("id") Long id) {
        return Result.success(meterReadService.markNormal(id));
    }

    @PreAuthorize("@ss.hasPermi('metering:meter:anomaly-count')")
    @GetMapping("/anomaly-count")
    public Result<Long> anomalyCount() {
        return Result.success(meterReadService.anomalyCount());
    }

    @PreAuthorize("@ss.hasPermi('metering:meter:export')")
    @OperLog(module = "metering", action = "export-meter-read")
    @GetMapping("/export")
    public void export(HttpServletResponse response) throws Exception {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("meter-records", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");
        List<MeterExcelVO> data = meterReadService.listForExport();
        EasyExcel.write(response.getOutputStream(), MeterExcelVO.class).sheet("抄表记录").doWrite(data);
    }

    @PreAuthorize("@ss.hasPermi('metering:meter:import')")
    @OperLog(module = "metering", action = "import-meter-read")
    @PostMapping("/import")
    public Result<Integer> importExcel(@RequestParam("file") MultipartFile file) throws Exception {
        java.io.InputStream inputStream = file.getInputStream();
        java.util.List<MeterExcelVO> list = EasyExcel.read(inputStream, MeterExcelVO.class, null)
                .sheet()
                .doReadSync();
        int count = meterReadService.importFromExcel(list);
        return Result.success(count);
    }

    @PreAuthorize("@ss.hasPermi('metering:meter:template')")
    @GetMapping("/template")
    public void template(HttpServletResponse response) throws Exception {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("meter-import-template", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");
        // 一行示例数据，方便用户对照填写（旧源逐字）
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
