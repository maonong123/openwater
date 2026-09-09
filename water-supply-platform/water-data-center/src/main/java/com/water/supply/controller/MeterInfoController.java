package com.water.supply.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.water.supply.annotation.SysLog;
import com.water.supply.entity.MeterChange;
import com.water.supply.entity.MeterInfo;
import com.water.supply.result.Result;
import com.water.supply.service.MeterInfoService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 表务管理接口（水表档案全生命周期）
 */
@RestController
@RequestMapping("/meterinfo")
@RequiredArgsConstructor
public class MeterInfoController {

    private final MeterInfoService meterInfoService;

    @SysLog(module = "表务管理", operation = "查询水表")
    @Operation(summary = "分页查询水表档案")
    @GetMapping("/page")
    public Result<Page<MeterInfo>> page(
            @RequestParam(name = "current", defaultValue = "1") long current,
            @RequestParam(name = "size", defaultValue = "10") long size,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "companyCode", required = false) String companyCode,
            @RequestParam(name = "status", required = false) Integer status) {
        return Result.success(meterInfoService.page(current, size, keyword, companyCode, status));
    }

    @SysLog(module = "表务管理", operation = "新增水表")
    @Operation(summary = "新增水表档案")
    @PostMapping("/save")
    public Result<MeterInfo> save(@RequestBody MeterInfo meter) {
        return Result.success(meterInfoService.saveMeter(meter));
    }

    @SysLog(module = "表务管理", operation = "更新水表")
    @Operation(summary = "更新水表档案")
    @PostMapping("/update")
    public Result<MeterInfo> update(@RequestBody MeterInfo meter) {
        return Result.success(meterInfoService.updateMeter(meter));
    }

    @SysLog(module = "表务管理", operation = "水表状态流转")
    @Operation(summary = "水表状态流转（0在用 1停用 2故障 3已拆除 4已报废）")
    @PostMapping("/status/{id}/{status}")
    public Result<Boolean> updateStatus(@PathVariable("id") Long id, @PathVariable("status") Integer status) {
        meterInfoService.updateStatus(id, status);
        return Result.success(true);
    }

    @SysLog(module = "表务管理", operation = "表务流转")
    @Operation(summary = "表务流转（1换表 2维修 3拆表）")
    @PostMapping("/change")
    public Result<Map<String, Object>> change(@RequestBody MeterChange change,
                                              @RequestHeader(value = "X-User-Name", required = false) String operator) {
        return Result.success(meterInfoService.changeMeter(change, operator));
    }

    @Operation(summary = "流转记录（按客户或表号）")
    @GetMapping("/changes")
    public Result<List<MeterChange>> changes(
            @RequestParam(name = "customerNo", required = false) String customerNo,
            @RequestParam(name = "meterNo", required = false) String meterNo) {
        return Result.success(meterInfoService.changes(customerNo, meterNo));
    }

    @Operation(summary = "表务统计（总量/各状态/故障率）")
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        return Result.success(meterInfoService.stats());
    }
}
