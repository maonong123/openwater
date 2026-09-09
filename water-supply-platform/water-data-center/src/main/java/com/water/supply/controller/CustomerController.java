package com.water.supply.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.water.supply.annotation.SysLog;
import com.water.supply.entity.Customer;
import com.water.supply.entity.CustomerApply;
import com.water.supply.entity.SysUser;
import com.water.supply.mapper.SysUserMapper;
import com.water.supply.result.Result;
import com.water.supply.service.CustomerApplyService;
import com.water.supply.service.CustomerService;
import com.water.supply.service.UserRoleService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 客户档案接口（含档案变更申请审批流）
 */
@RestController
@RequestMapping("/customer")
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerService customerService;
    private final CustomerApplyService customerApplyService;
    private final SysUserMapper sysUserMapper;
    private final UserRoleService userRoleService;

    @SysLog(module = "客户档案", operation = "查询客户")
    @Operation(summary = "分页查询客户档案")
    @GetMapping("/page")
    public Result<Page<Customer>> page(
            @RequestParam(name = "current", defaultValue = "1") long current,
            @RequestParam(name = "size", defaultValue = "10") long size,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "companyCode", required = false) String companyCode,
            @RequestParam(name = "status", required = false) Integer status) {
        return Result.success(customerService.page(current, size, keyword, companyCode, status));
    }

    @SysLog(module = "客户档案", operation = "新增客户")
    @Operation(summary = "新增客户档案")
    @PostMapping("/save")
    public Result<Customer> save(@RequestBody Customer customer) {
        return Result.success(customerService.saveCustomer(customer));
    }

    @SysLog(module = "客户档案", operation = "更新客户")
    @Operation(summary = "更新客户档案")
    @PostMapping("/update")
    public Result<Customer> update(@RequestBody Customer customer) {
        return Result.success(customerService.updateCustomer(customer));
    }

    @SysLog(module = "客户档案", operation = "变更客户状态")
    @Operation(summary = "变更客户状态（0正常 1暂停 2销户）")
    @PostMapping("/status/{id}/{status}")
    public Result<Boolean> updateStatus(@PathVariable("id") Long id, @PathVariable("status") Integer status) {
        customerService.updateStatus(id, status);
        return Result.success(true);
    }

    @SysLog(module = "客户档案", operation = "删除客户")
    @Operation(summary = "删除客户档案（逻辑删除）")
    @PostMapping("/delete/{id}")
    public Result<Boolean> delete(@PathVariable("id") Long id) {
        customerService.deleteCustomer(id);
        return Result.success(true);
    }

    @Operation(summary = "客户360视图（档案+抄表+账单+缴费+IC卡）")
    @GetMapping("/profile/{id}")
    public Result<Map<String, Object>> profile(@PathVariable("id") Long id) {
        return Result.success(customerService.profile(id));
    }

    /* ---------- 档案变更申请审批流（过户/销户） ---------- */

    private String currentUsername() {
        try {
            Long userId = StpUtil.getLoginIdAsLong();
            SysUser user = sysUserMapper.selectById(userId);
            return user == null ? null : user.getUsername();
        } catch (Exception e) {
            return null;
        }
    }

    @SysLog(module = "客户档案", operation = "提交变更申请")
    @Operation(summary = "提交档案变更申请（1过户 2销户）")
    @PostMapping("/apply/create")
    public Result<CustomerApply> applyCreate(@RequestBody CustomerApply apply) {
        return Result.success(customerApplyService.create(apply, currentUsername()));
    }

    @SysLog(module = "客户档案", operation = "查询变更申请")
    @Operation(summary = "分页查询变更申请")
    @GetMapping("/apply/page")
    public Result<Page<CustomerApply>> applyPage(
            @RequestParam(name = "current", defaultValue = "1") long current,
            @RequestParam(name = "size", defaultValue = "10") long size,
            @RequestParam(name = "status", required = false) Integer status,
            @RequestParam(name = "applyType", required = false) Integer applyType) {
        return Result.success(customerApplyService.page(current, size, status, applyType));
    }

    @SysLog(module = "客户档案", operation = "审核变更申请")
    @Operation(summary = "审核变更申请（通过自动执行变更；仅超级管理员）")
    @PostMapping("/apply/audit/{id}")
    public Result<CustomerApply> applyAudit(@PathVariable("id") Long id,
                                            @RequestParam("pass") boolean pass,
                                            @RequestParam(name = "remark", required = false) String remark) {
        String operator = currentUsername();
        if (!userRoleService.isAdmin(operator)) {
            throw new com.water.supply.exception.BusinessException(
                    com.water.supply.result.ResultCode.FORBIDDEN, "仅超级管理员可审核");
        }
        return Result.success(customerApplyService.audit(id, pass, remark, operator));
    }
}
