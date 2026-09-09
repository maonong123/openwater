package com.water.supply.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.water.supply.dto.CompanyDataDTO;
import com.water.supply.entity.DataSyncRecord;
import com.water.supply.annotation.SysLog;
import com.water.supply.kafka.CompanyDataConsumer;
import com.water.supply.kafka.CompanyDataProducer;
import com.water.supply.result.Result;
import com.water.supply.service.DataSyncService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 数据接入接口：二级/三级供水公司上报数据，接入中心转发并记录
 */
@RestController
@RequestMapping("/data-access")
@RequiredArgsConstructor
public class DataAccessController {

    private final CompanyDataProducer companyDataProducer;
    private final DataSyncService dataSyncService;
    private final CompanyDataConsumer companyDataConsumer;

    @SysLog(module = "数据接入", operation = "上报数据")
    @Operation(summary = "上报数据（走 Kafka 异步接入）")
    @PostMapping("/report")
    public Result<String> report(@RequestBody CompanyDataDTO dto) {
        companyDataProducer.send(dto);
        return Result.success("已受理，批号：" + dto.getBatchNo());
    }

    @SysLog(module = "数据接入", operation = "直接落库")
    @Operation(summary = "直接落库接入（同步）")
    @PostMapping("/save")
    public Result<Long> save(@RequestBody CompanyDataDTO dto) {
        DataSyncRecord record = dataSyncService.saveSyncRecord(dto);
        CompanyDataConsumer.DispatchStat stat = companyDataConsumer.dispatch(record, dto);
        dataSyncService.markResult(record.getId(), stat.getStatus(), stat.getFailReason());
        return Result.success(record.getId());
    }

    @SysLog(module = "数据接入", operation = "CSV上传接入")
    @Operation(summary = "CSV 上传接入（同步，走同一协议适配/映射/血缘链路）")
    @PostMapping("/csv")
    public Result<Long> csvUpload(@RequestParam String batchNo,
                                  @RequestParam String companyCode,
                                  @RequestParam(required = false) Integer companyLevel,
                                  @RequestParam String dataType,
                                  @RequestParam("file") MultipartFile file) throws Exception {
        List<String> dataList = new ArrayList<>();
        dataList.add(new String(file.getBytes(), StandardCharsets.UTF_8));
        CompanyDataDTO dto = new CompanyDataDTO();
        dto.setBatchNo(batchNo);
        dto.setCompanyCode(companyCode);
        dto.setCompanyLevel(companyLevel);
        dto.setDataType(dataType);
        dto.setProtocol("csv");
        dto.setDataList(dataList);
        DataSyncRecord record = dataSyncService.saveSyncRecord(dto);
        CompanyDataConsumer.DispatchStat stat = companyDataConsumer.dispatch(record, dto);
        dataSyncService.markResult(record.getId(), stat.getStatus(), stat.getFailReason());
        return Result.success(record.getId());
    }

    @SysLog(module = "数据接入", operation = "查询接入记录")
    @Operation(summary = "分页查询接入记录")
    @GetMapping("/page")
    public Result<Page<DataSyncRecord>> page(@RequestParam(defaultValue = "1") long current,
                                             @RequestParam(defaultValue = "10") long size,
                                             @RequestParam(required = false) String companyCode,
                                             @RequestParam(required = false) Integer status,
                                             @RequestParam(required = false) String dataType) {
        return Result.success(dataSyncService.lambdaQuery()
                .eq(companyCode != null && !companyCode.isBlank(),
                        DataSyncRecord::getCompanyCode, companyCode)
                .eq(status != null, DataSyncRecord::getStatus, status)
                .eq(dataType != null && !dataType.isBlank(),
                        DataSyncRecord::getDataType, dataType)
                .orderByDesc(DataSyncRecord::getCreateTime)
                .page(new Page<>(current, size)));
    }

    /**
     * 接入质量监控：近 N 天成功率/趋势/分公司分布/失败原因 TOP。
     * 状态口径：0待处理 1处理中 2成功 3失败。
     */
    @Operation(summary = "接入质量统计（近 N 天）")
    @GetMapping("/quality")
    public Result<Map<String, Object>> quality(@RequestParam(name = "days", defaultValue = "7") int days) {
        LocalDateTime start = LocalDate.now().minusDays(days - 1).atStartOfDay();

        Map<String, Object> summary = new LinkedHashMap<>();
        Long total = dataSyncService.lambdaQuery()
                .ge(DataSyncRecord::getSyncStartTime, start).count();
        Long success = dataSyncService.lambdaQuery()
                .ge(DataSyncRecord::getSyncStartTime, start)
                .eq(DataSyncRecord::getStatus, 2).count();
        Long failed = dataSyncService.lambdaQuery()
                .ge(DataSyncRecord::getSyncStartTime, start)
                .eq(DataSyncRecord::getStatus, 3).count();
        summary.put("total", total);
        summary.put("success", success);
        summary.put("failed", failed);
        summary.put("successRate", total == 0 ? null
                : BigDecimal.valueOf(success).divide(BigDecimal.valueOf(total), 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP));

        // 按日趋势
        List<Map<String, Object>> trend = new ArrayList<>();
        for (Map<String, Object> row : dataSyncService.listMaps(new QueryWrapper<DataSyncRecord>()
                .select("DATE_FORMAT(sync_start_time,'%Y-%m-%d') AS d",
                        "COUNT(*) AS t",
                        "SUM(CASE WHEN status=2 THEN 1 ELSE 0 END) AS s",
                        "SUM(CASE WHEN status=3 THEN 1 ELSE 0 END) AS f")
                .ge("sync_start_time", start)
                .groupBy("d")
                .orderByAsc("d"))) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("date", String.valueOf(row.get("d")));
            item.put("total", Long.valueOf(String.valueOf(row.get("t"))));
            item.put("success", Long.valueOf(String.valueOf(row.get("s"))));
            item.put("failed", Long.valueOf(String.valueOf(row.get("f"))));
            trend.add(item);
        }

        // 分公司接入分布
        List<Map<String, Object>> byCompany = new ArrayList<>();
        for (Map<String, Object> row : dataSyncService.listMaps(new QueryWrapper<DataSyncRecord>()
                .select("company_code",
                        "COUNT(*) AS t",
                        "SUM(CASE WHEN status=3 THEN 1 ELSE 0 END) AS f",
                        "IFNULL(SUM(data_count),0) AS records")
                .ge("sync_start_time", start)
                .isNotNull("company_code").ne("company_code", "")
                .groupBy("company_code")
                .orderByDesc("t"))) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("companyCode", String.valueOf(row.get("company_code")));
            item.put("total", Long.valueOf(String.valueOf(row.get("t"))));
            item.put("failed", Long.valueOf(String.valueOf(row.get("f"))));
            item.put("records", new BigDecimal(String.valueOf(row.get("records"))));
            byCompany.add(item);
        }

        // 失败原因 TOP5
        List<Map<String, Object>> failReasons = new ArrayList<>();
        for (Map<String, Object> row : dataSyncService.listMaps(new QueryWrapper<DataSyncRecord>()
                .select("fail_reason AS reason", "COUNT(*) AS c")
                .ge("sync_start_time", start)
                .eq("status", 3)
                .isNotNull("fail_reason").ne("fail_reason", "")
                .groupBy("fail_reason")
                .orderByDesc("c")
                .last("LIMIT 5"))) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("reason", String.valueOf(row.get("reason")));
            item.put("count", Long.valueOf(String.valueOf(row.get("c"))));
            failReasons.add(item);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("days", days);
        result.put("summary", summary);
        result.put("trend", trend);
        result.put("byCompany", byCompany);
        result.put("failReasons", failReasons);
        return Result.success(result);
    }
}
