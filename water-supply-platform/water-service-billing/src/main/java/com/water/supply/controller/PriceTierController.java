package com.water.supply.controller;

import com.water.supply.annotation.SysLog;
import com.water.supply.entity.WaterPriceTier;
import com.water.supply.result.Result;
import com.water.supply.service.PriceTierService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 阶梯水价配置接口
 */
@RestController
@RequestMapping("/price-tier")
@RequiredArgsConstructor
public class PriceTierController {

    private final PriceTierService priceTierService;

    @SysLog(module = "水价管理", operation = "查询档位列表")
    @Operation(summary = "查询启用的阶梯水价档位（按起始水量升序）")
    @GetMapping("/list")
    public Result<List<WaterPriceTier>> list(@RequestParam(name = "companyCode", required = false) String companyCode) {
        List<WaterPriceTier> tiers = priceTierService.lambdaQuery()
                .eq(WaterPriceTier::getStatus, 1)
                .and(companyCode != null && !companyCode.isBlank(),
                        w -> w.isNull(WaterPriceTier::getCompanyCode)
                                .or().eq(WaterPriceTier::getCompanyCode, companyCode))
                .orderByAsc(WaterPriceTier::getMinTon)
                .list();
        return Result.success(tiers);
    }

    @SysLog(module = "水价管理", operation = "保存档位")
    @Operation(summary = "新增/修改阶梯水价档位")
    @PostMapping("/save")
    public Result<Boolean> save(@RequestBody WaterPriceTier tier) {
        return Result.success(priceTierService.saveOrUpdate(tier));
    }

    @SysLog(module = "水价管理", operation = "删除档位")
    @Operation(summary = "删除阶梯水价档位（逻辑删除）")
    @PostMapping("/delete/{id}")
    public Result<Boolean> delete(@PathVariable Long id) {
        return Result.success(priceTierService.removeById(id));
    }
}
