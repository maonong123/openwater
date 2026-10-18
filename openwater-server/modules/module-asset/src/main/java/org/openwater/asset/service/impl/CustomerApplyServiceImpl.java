package org.openwater.asset.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.openwater.asset.dto.ApplyAuditRequest;
import org.openwater.asset.dto.CustomerApplyCreateRequest;
import org.openwater.asset.entity.Customer;
import org.openwater.asset.entity.CustomerApply;
import org.openwater.asset.mapper.CustomerApplyMapper;
import org.openwater.asset.mapper.CustomerMapper;
import org.openwater.asset.service.CustomerApplyService;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.ResultCode;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 客户档案变更申请服务实现（port 自 water-supply-platform/water-data-center 的
 * CustomerApplyServiceImpl，业务逻辑逐字；适配点见 spec §4.3）：
 * <ul>
 *   <li>异常换 BusinessException+ResultCode（既有枚举，禁新增）；pending 已存在与
 *       重复审核按 spec 升 409（DATA_ALREADY_EXISTS），文案保旧；</li>
 *   <li>单号生成换「当日计数+1」口径：selectCount likeRight("CA"+yyyyMMdd)+1（%05d 格式，
 *       并发窗口低风险登记，spec §8）；</li>
 *   <li>applicant/auditor 取 SecurityContext username（AuthController credentials 同款
 *       读取；空值回退"系统"保旧文案）；</li>
 *   <li>旧 isAdmin() 审核权限校验不入——Controller 层 @ss.hasPermi('asset:apply:audit')
 *       承担（D-A3）；</li>
 *   <li>分页骨架 MP Page + PageResult 出口；旧 eq(deleted,0) 由 @TableLogic 自动追加，
 *       不再手写；customer/apply 的 deleted==1 判死码同理不保留（selectById 已滤逻辑删行）；</li>
 *   <li>入参换 DTO record；customer_no 不再请求携带、改取库值（plan §Task 5 DTO 无该字段）。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CustomerApplyServiceImpl implements CustomerApplyService {

    private final CustomerApplyMapper customerApplyMapper;
    private final CustomerMapper customerMapper;

    @Override
    public PageResult<CustomerApply> page(long current, long size, Integer status, Integer applyType) {
        Page<CustomerApply> p = customerApplyMapper.selectPage(new Page<>(current, size),
                Wrappers.<CustomerApply>lambdaQuery()
                        .eq(status != null, CustomerApply::getStatus, status)
                        .eq(applyType != null, CustomerApply::getApplyType, applyType)
                        .orderByAsc(CustomerApply::getStatus)
                        .orderByDesc(CustomerApply::getCreateTime));
        return PageResult.of(p.getTotal(), p.getCurrent(), p.getSize(), p.getRecords());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerApply create(CustomerApplyCreateRequest req) {
        if (req.customerId() == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "客户信息不能为空");
        }
        // 类型:1过户 2销户
        if (req.applyType() == null || req.applyType() < 1 || req.applyType() > 2) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "申请类型非法");
        }
        if (req.applyType() == CustomerApply.TYPE_TRANSFER && !StringUtils.hasText(req.newOwner())) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "过户必须填写新户名");
        }
        Long pending = customerApplyMapper.selectCount(Wrappers.<CustomerApply>lambdaQuery()
                .eq(CustomerApply::getCustomerId, req.customerId())
                .eq(CustomerApply::getStatus, CustomerApply.ST_PENDING));
        if (pending > 0) {
            throw new BusinessException(ResultCode.DATA_ALREADY_EXISTS, "该客户已有待审核的变更申请");
        }
        Customer customer = customerMapper.selectById(req.customerId());
        if (customer == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "客户不存在");
        }
        CustomerApply apply = new CustomerApply();
        apply.setCustomerId(req.customerId());
        apply.setCustomerNo(customer.getCustomerNo());
        apply.setApplyType(req.applyType());
        apply.setNewOwner(req.newOwner());
        apply.setNewPhone(req.newPhone());
        apply.setReason(req.reason());
        apply.setApplyNo(nextApplyNo());
        apply.setOldOwner(customer.getCustomerName());
        apply.setStatus(CustomerApply.ST_PENDING);
        apply.setApplicant(currentUsername("系统"));
        customerApplyMapper.insert(apply);
        log.info("客户变更申请提交: applyNo={}, customer={}, type={}",
                apply.getApplyNo(), apply.getCustomerNo(), apply.getApplyType());
        return apply;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerApply audit(Long id, ApplyAuditRequest req) {
        CustomerApply apply = customerApplyMapper.selectById(id);
        if (apply == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "申请不存在：" + id);
        }
        if (apply.getStatus() != CustomerApply.ST_PENDING) {
            throw new BusinessException(ResultCode.DATA_ALREADY_EXISTS, "该申请已审核");
        }
        boolean pass = Boolean.TRUE.equals(req.approved());
        if (pass) {
            // 自动执行变更
            if (apply.getApplyType() == CustomerApply.TYPE_TRANSFER) {
                Customer update = new Customer();
                update.setId(apply.getCustomerId());
                update.setCustomerName(apply.getNewOwner());
                update.setPhone(apply.getNewPhone());
                customerMapper.updateById(update);
            } else {
                closeCustomer(apply.getCustomerId());
            }
            apply.setStatus(CustomerApply.ST_APPROVED);
        } else {
            apply.setStatus(CustomerApply.ST_REJECTED);
        }
        apply.setAuditor(currentUsername("系统"));
        apply.setAuditRemark(req.auditRemark());
        // audit_time 保旧 LocalDateTime 口径（出处勘正：plan §Task 5 Step 4 ⑤）
        apply.setAuditTime(LocalDateTime.now());
        customerApplyMapper.updateById(apply);
        log.info("客户变更审核完成: applyNo={}, pass={}", apply.getApplyNo(), pass);
        return apply;
    }

    /**
     * 销户：customer.status→STATUS_CLOSED(2)——旧经 customerService.updateStatus 的
     * load-update 语义原样内联（载实体再 updateById，乐观锁前提同 module-system 先例）。
     */
    private void closeCustomer(Long customerId) {
        Customer customer = customerMapper.selectById(customerId);
        if (customer == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "客户不存在：" + customerId);
        }
        customer.setStatus(Customer.STATUS_CLOSED);
        customerMapper.updateById(customer);
    }

    /**
     * 当前操作者 username：principal=userId / credentials=username（AuthController#profile
     * 同款读取，spec §1）；空回退 fallback（保旧"系统"文案）。
     */
    private String currentUsername(String fallback) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return fallback;
        }
        String username = String.valueOf(auth.getCredentials());
        return StringUtils.hasText(username) ? username : fallback;
    }

    /** 单号 CA+yyyyMMdd+%05d：当日 likeRight 前缀计数+1（并发窗口低风险登记，spec §8）。 */
    private String nextApplyNo() {
        String prefix = "CA" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        Long count = customerApplyMapper.selectCount(Wrappers.<CustomerApply>lambdaQuery()
                .likeRight(CustomerApply::getApplyNo, prefix));
        return prefix + String.format("%05d", count + 1);
    }
}
