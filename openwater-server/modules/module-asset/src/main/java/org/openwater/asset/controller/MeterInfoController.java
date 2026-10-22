package org.openwater.asset.controller;

import lombok.RequiredArgsConstructor;
import org.openwater.asset.dto.MeterChangeRequest;
import org.openwater.asset.dto.MeterSaveRequest;
import org.openwater.asset.dto.MeterUpdateRequest;
import org.openwater.asset.entity.MeterChange;
import org.openwater.asset.entity.MeterInfo;
import org.openwater.asset.service.MeterInfoService;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.Result;
import org.openwater.system.log.OperLog;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 资产域·表务管理端点（7 端点=spec §5 端点表后 7 行：meter 档案 page/save/update/status
 * + change 表务动作 + changes 台账 + stats 统计；
 * 权限码以 V5__asset_menu_seed 为唯一事实源；写端点 4 处挂 @OperLog）。
 *
 * <p>鉴权/OperLog 样式同 CustomerController（注解/切面单源 module-system）。
 * changeMeter 的 operator 不由请求侧携带——MeterInfoServiceImpl 自取 SecurityContext
 * username（spec §1 操作者身份决策），Controller 零头参；操作面入参=DTO record。
 */
@RestController
@RequestMapping("/api/asset/meter")
@RequiredArgsConstructor
public class MeterInfoController {

    private final MeterInfoService meterInfoService;

    @PreAuthorize("@ss.hasPermi('asset:meter:list')")
    @GetMapping("/page")
    public Result<PageResult<MeterInfo>> page(@RequestParam(name = "current", defaultValue = "1") long current,
                                              @RequestParam(name = "size", defaultValue = "10") long size,
                                              @RequestParam(name = "keyword", required = false) String keyword,
                                              @RequestParam(name = "companyCode", required = false) String companyCode,
                                              @RequestParam(name = "status", required = false) Integer status) {
        return Result.success(meterInfoService.page(current, size, keyword, companyCode, status));
    }

    @PreAuthorize("@ss.hasPermi('asset:meter:save')")
    @OperLog(module = "asset", action = "save-meter")
    @PostMapping("/save")
    public Result<MeterInfo> save(@RequestBody MeterSaveRequest req) {
        return Result.success(meterInfoService.saveMeter(req));
    }

    @PreAuthorize("@ss.hasPermi('asset:meter:update')")
    @OperLog(module = "asset", action = "update-meter")
    @PostMapping("/update")
    public Result<MeterInfo> update(@RequestBody MeterUpdateRequest req) {
        return Result.success(meterInfoService.updateMeter(req));
    }

    /**
     * 状态流转 0在用 1停用 2故障 3已拆除 4已报废（spec §2.3）。
     */
    @PreAuthorize("@ss.hasPermi('asset:meter:status')")
    @OperLog(module = "asset", action = "status-meter")
    @PostMapping("/status/{id}/{status}")
    public Result<Void> updateStatus(@PathVariable Long id, @PathVariable Integer status) {
        meterInfoService.updateStatus(id, status);
        return Result.success();
    }

    /**
     * 表务动作 1换表=新表建档在用+旧表拆除 / 2维修=恢复在用 / 3拆表=报废（operator 服务端取）。
     */
    @PreAuthorize("@ss.hasPermi('asset:meter:change')")
    @OperLog(module = "asset", action = "change-meter")
    @PostMapping("/change")
    public Result<Map<String, Object>> change(@RequestBody MeterChangeRequest req) {
        return Result.success(meterInfoService.changeMeter(req));
    }

    @PreAuthorize("@ss.hasPermi('asset:meter:changes')")
    @GetMapping("/changes")
    // P4-A3 分页化：返回 List→PageResult（R-P4-2 唯一授权例外，唯一消费方=前端 changes.vue 同步改）；
    // current/size 默认 1/20（无参调用行为兼容=默认一页 20 行，size clamp 1..100）
    public Result<PageResult<MeterChange>> changes(@RequestParam(name = "customerNo", required = false) String customerNo,
                                                   @RequestParam(name = "meterNo", required = false) String meterNo,
                                                   @RequestParam(name = "current", defaultValue = "1") long current,
                                                   @RequestParam(name = "size", defaultValue = "20") long size) {
        return Result.success(meterInfoService.changes(customerNo, meterNo, current, size));
    }

    @PreAuthorize("@ss.hasPermi('asset:meter:stats')")
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        return Result.success(meterInfoService.stats());
    }
}
