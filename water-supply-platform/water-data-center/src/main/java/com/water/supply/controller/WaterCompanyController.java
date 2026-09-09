package com.water.supply.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.water.supply.annotation.SysLog;
import com.water.supply.entity.WaterCompany;
import com.water.supply.exception.BusinessException;
import com.water.supply.result.Result;
import com.water.supply.result.ResultCode;
import com.water.supply.service.WaterCompanyService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 供水公司管理接口
 */
@RestController
@RequestMapping("/company")
@RequiredArgsConstructor
public class WaterCompanyController {

    private final WaterCompanyService waterCompanyService;

    @SysLog(module = "供水公司", operation = "查询公司")
    @Operation(summary = "分页查询供水公司")
    @GetMapping("/page")
    public Result<Page<WaterCompany>> page(@RequestParam(name = "current", defaultValue = "1") long current,
                                           @RequestParam(name = "size", defaultValue = "10") long size,
                                           @RequestParam(name = "level", required = false) Integer level) {
        return Result.success(waterCompanyService.lambdaQuery()
                .eq(level != null, WaterCompany::getCompanyLevel, level)
                .orderByAsc(WaterCompany::getCompanyCode)
                .page(new Page<>(current, size)));
    }

    @SysLog(module = "供水公司", operation = "按层级查询")
    @Operation(summary = "按层级查询二级/三级公司")
    @GetMapping("/level/{level}")
    public Result<List<WaterCompany>> listByLevel(@PathVariable Integer level) {
        if (level == null || level < 1 || level > 3) {
            return Result.success(java.util.Collections.emptyList());
        }
        return Result.success(waterCompanyService.listByLevel(level));
    }

    @SysLog(module = "供水公司", operation = "登记公司")
    @Operation(summary = "登记/接入供水公司")
    @PostMapping("/register")
    public Result<Boolean> register(@RequestBody WaterCompany company) {
        if (company == null) {
            throw new BusinessException(ResultCode.WATER_COMPANY_NOT_SUPPORTED, "公司信息不能为空");
        }
        return Result.success(waterCompanyService.registerCompany(company));
    }

    @SysLog(module = "供水公司", operation = "修改公司")
    @Operation(summary = "修改供水公司")
    @PutMapping("/update")
    public Result<Boolean> update(@RequestBody WaterCompany company) {
        if (company == null || company.getId() == null) {
            throw new BusinessException(ResultCode.WATER_COMPANY_NOT_SUPPORTED, "公司信息或主键不能为空");
        }
        if (company.getCompanyCode() == null || company.getCompanyCode().isBlank()) {
            throw new BusinessException(ResultCode.DATA_ALREADY_EXISTS, "公司编码不能为空");
        }
        return Result.success(waterCompanyService.updateCompany(company));
    }

    @SysLog(module = "供水公司", operation = "删除公司")
    @Operation(summary = "删除供水公司（逻辑删除）")
    @PostMapping("/delete/{id}")
    public Result<Boolean> delete(@PathVariable Long id) {
        return Result.success(waterCompanyService.deleteCompany(id));
    }

    @SysLog(module = "供水公司", operation = "修改公司状态")
    @Operation(summary = "修改公司启停状态（0-停用 1-启用）")
    @PostMapping("/status/{id}/{status}")
    public Result<Boolean> updateStatus(@PathVariable Long id, @PathVariable Integer status) {
        return Result.success(waterCompanyService.updateStatus(id, status));
    }
}
