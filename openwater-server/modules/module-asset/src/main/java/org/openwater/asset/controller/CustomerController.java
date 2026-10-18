package org.openwater.asset.controller;

import lombok.RequiredArgsConstructor;
import org.openwater.asset.dto.ApplyAuditRequest;
import org.openwater.asset.dto.CustomerApplyCreateRequest;
import org.openwater.asset.dto.CustomerSaveRequest;
import org.openwater.asset.dto.CustomerUpdateRequest;
import org.openwater.asset.entity.Customer;
import org.openwater.asset.entity.CustomerApply;
import org.openwater.asset.service.CustomerApplyService;
import org.openwater.asset.service.CustomerService;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.Result;
import org.openwater.system.log.OperLog;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 资产域·客户档案管理端点（9 端点=spec §5 端点表前 9 行：customer 六端
 * page/save/update/status/delete/profile + apply 三端 create/page/audit；
 * 权限码以 V5__asset_menu_seed 为唯一事实源；写端点 5 处+audit 共 6 处挂 @OperLog）。
 *
 * <p>鉴权：方法级 {@code @PreAuthorize("@ss.hasPermi(...)")}（PermissionService bean "ss"；
 * admin 直通、他人按 PermsLoader 权限码）。写端点 {@code @OperLog(module="asset", action=…)}
 * 过 OperLogAspect（注解/切面单源 module-system）落 t_sys_oper_log。
 *
 * <p>apply:* 三权限码（asset:apply:create/page/audit，种子 4531~4533 挂 4530 表务台账桶）
 * 的路由桶在本 Controller `/api/asset/customer/apply/**`——申请域随客户域单 Controller
 * 承载（旧 port 形态），菜单桶与路由桶按 spec §5/§6 对账。
 */
@RestController
@RequestMapping("/api/asset/customer")
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerService customerService;

    private final CustomerApplyService customerApplyService;

    @PreAuthorize("@ss.hasPermi('asset:customer:list')")
    @GetMapping("/page")
    public Result<PageResult<Customer>> page(@RequestParam(name = "current", defaultValue = "1") long current,
                                             @RequestParam(name = "size", defaultValue = "10") long size,
                                             @RequestParam(name = "keyword", required = false) String keyword,
                                             @RequestParam(name = "companyCode", required = false) String companyCode,
                                             @RequestParam(name = "status", required = false) Integer status) {
        return Result.success(customerService.page(current, size, keyword, companyCode, status));
    }

    @PreAuthorize("@ss.hasPermi('asset:customer:save')")
    @OperLog(module = "asset", action = "save-customer")
    @PostMapping("/save")
    public Result<Customer> save(@RequestBody CustomerSaveRequest req) {
        return Result.success(customerService.saveCustomer(req));
    }

    @PreAuthorize("@ss.hasPermi('asset:customer:update')")
    @OperLog(module = "asset", action = "update-customer")
    @PostMapping("/update")
    public Result<Customer> update(@RequestBody CustomerUpdateRequest req) {
        return Result.success(customerService.updateCustomer(req));
    }

    /**
     * 状态流转 0正常 1暂停 2销户（忠实旧口径，与 sys 域 1启用/0停用反差，spec §2.2）。
     */
    @PreAuthorize("@ss.hasPermi('asset:customer:status')")
    @OperLog(module = "asset", action = "status-customer")
    @PostMapping("/status/{id}/{status}")
    public Result<Void> updateStatus(@PathVariable Long id, @PathVariable Integer status) {
        customerService.updateStatus(id, status);
        return Result.success();
    }

    @PreAuthorize("@ss.hasPermi('asset:customer:delete')")
    @OperLog(module = "asset", action = "delete-customer")
    @DeleteMapping("/delete/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        customerService.deleteCustomer(id);
        return Result.success();
    }

    /**
     * 客户360 资产域段（D-A2：customer/meters/changes/applies 四段；跨域段 step 2~4 渐补）。
     */
    @PreAuthorize("@ss.hasPermi('asset:customer:profile')")
    @GetMapping("/profile/{id}")
    public Result<Map<String, Object>> profile(@PathVariable Long id) {
        return Result.success(customerService.profile(id));
    }

    /* ---------- 档案变更申请审批流（过户/销户；D-A3 权限面替代旧 isAdmin()） ---------- */

    @PreAuthorize("@ss.hasPermi('asset:apply:create')")
    @OperLog(module = "asset", action = "create-apply")
    @PostMapping("/apply/create")
    public Result<CustomerApply> applyCreate(@RequestBody CustomerApplyCreateRequest req) {
        return Result.success(customerApplyService.create(req));
    }

    @PreAuthorize("@ss.hasPermi('asset:apply:page')")
    @GetMapping("/apply/page")
    public Result<PageResult<CustomerApply>> applyPage(@RequestParam(name = "current", defaultValue = "1") long current,
                                                       @RequestParam(name = "size", defaultValue = "10") long size,
                                                       @RequestParam(name = "status", required = false) Integer status,
                                                       @RequestParam(name = "applyType", required = false) Integer applyType) {
        return Result.success(customerApplyService.page(current, size, status, applyType));
    }

    @PreAuthorize("@ss.hasPermi('asset:apply:audit')")
    @OperLog(module = "asset", action = "audit-apply")
    @PostMapping("/apply/audit/{id}")
    public Result<CustomerApply> applyAudit(@PathVariable Long id, @RequestBody ApplyAuditRequest req) {
        return Result.success(customerApplyService.audit(id, req));
    }
}
