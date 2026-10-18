package org.openwater.asset.service;

import org.openwater.asset.dto.ApplyAuditRequest;
import org.openwater.asset.dto.CustomerApplyCreateRequest;
import org.openwater.asset.entity.CustomerApply;
import org.openwater.common.result.PageResult;

/**
 * 客户档案变更申请服务（过户/销户审批流；port 自旧 CustomerApplyService，语义逐字；
 * 适配点见 spec §4.3：单号 CA+yyyyMMdd+%05d（当日计数+1）/ applicant·auditor=SecurityContext
 * username / pending 已存在与重复审核=409 / 旧 isAdmin() 权限面不入（Controller D-A3））。
 */
public interface CustomerApplyService {

    /**
     * 分页查询（status/applyType 筛选，status 升序 create_time 倒序）。
     */
    PageResult<CustomerApply> page(long current, long size, Integer status, Integer applyType);

    /**
     * 提交申请（同客户存在待审核申请时 409）。
     */
    CustomerApply create(CustomerApplyCreateRequest req);

    /**
     * 审核：通过则自动执行变更（过户→更新户名/电话；销户→客户状态置销户）。
     */
    CustomerApply audit(Long id, ApplyAuditRequest req);
}
