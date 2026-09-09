package com.water.supply.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.water.supply.entity.CustomerApply;

/**
 * 客户档案变更申请服务（过户/销户审批流）
 */
public interface CustomerApplyService extends IService<CustomerApply> {

    /**
     * 分页查询
     */
    Page<CustomerApply> page(long current, long size, Integer status, Integer applyType);

    /**
     * 提交申请（同客户存在待审核申请时拒绝）
     */
    CustomerApply create(CustomerApply apply, String applicant);

    /**
     * 审核：通过则自动执行变更（过户→更新户名/电话；销户→状态置销户）
     */
    CustomerApply audit(Long id, boolean pass, String remark, String auditor);
}
