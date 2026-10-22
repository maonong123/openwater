package org.openwater.metering.controller;

import lombok.RequiredArgsConstructor;
import org.openwater.common.result.Result;
import org.openwater.metering.entity.WaterPriceTier;
import org.openwater.metering.service.PriceTierService;
import org.openwater.system.log.OperLog;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 仪表计量·水价管理端点（3 端点=spec §5 端点矩阵 #8~#10；写端点 2 处挂 @OperLog。
 * save 得益于 PriceTierServiceImpl.saveOrUpdate override+validateTier 全校验（区间重叠 400））。
 */
@RestController
@RequestMapping("/api/metering/price-tier")
@RequiredArgsConstructor
public class PriceTierController {

    private final PriceTierService priceTierService;

    @PreAuthorize("@ss.hasPermi('metering:price:list')")
    @GetMapping("/list")
    // P4-A2 读扩展：status 可空——null/缺省=仅启用（兼容现行为）；0=停用档；1=启用档
    public Result<List<WaterPriceTier>> list(@RequestParam(name = "companyCode", required = false) String companyCode,
                                             @RequestParam(name = "status", required = false) Integer status) {
        return Result.success(priceTierService.listEnabled(companyCode, status));
    }

    @PreAuthorize("@ss.hasPermi('metering:price:save')")
    @OperLog(module = "metering", action = "save-price-tier")
    @PostMapping("/save")
    public Result<Boolean> save(@RequestBody WaterPriceTier tier) {
        return Result.success(priceTierService.saveOrUpdate(tier));
    }

    @PreAuthorize("@ss.hasPermi('metering:price:delete')")
    @OperLog(module = "metering", action = "delete-price-tier")
    @PostMapping("/delete/{id}")
    public Result<Boolean> delete(@PathVariable Long id) {
        return Result.success(priceTierService.deleteById(id));
    }
}
