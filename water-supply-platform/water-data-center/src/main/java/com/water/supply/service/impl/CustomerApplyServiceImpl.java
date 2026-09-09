package com.water.supply.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.water.supply.entity.Customer;
import com.water.supply.entity.CustomerApply;
import com.water.supply.exception.BusinessException;
import com.water.supply.mapper.CustomerApplyMapper;
import com.water.supply.result.ResultCode;
import com.water.supply.service.CustomerApplyService;
import com.water.supply.service.CustomerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 客户档案变更申请服务实现。
 * 审核通过自动执行：过户→更新户名/电话；销户→客户状态置销户。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CustomerApplyServiceImpl extends ServiceImpl<CustomerApplyMapper, CustomerApply>
        implements CustomerApplyService {

    private static final AtomicLong SEQ = new AtomicLong(System.currentTimeMillis() % 100000);
    private final CustomerService customerService;

    private static String nextApplyNo() {
        return "CA-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
                + String.format("%05d", SEQ.incrementAndGet() % 100000);
    }

    @Override
    public Page<CustomerApply> page(long current, long size, Integer status, Integer applyType) {
        LambdaQueryWrapper<CustomerApply> w = new LambdaQueryWrapper<>();
        w.eq(CustomerApply::getDeleted, 0)
                .eq(status != null, CustomerApply::getStatus, status)
                .eq(applyType != null, CustomerApply::getApplyType, applyType)
                .orderByAsc(CustomerApply::getStatus)
                .orderByDesc(CustomerApply::getCreateTime);
        return this.page(new Page<>(current, size), w);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerApply create(CustomerApply apply, String applicant) {
        if (apply.getCustomerId() == null || !StringUtils.hasText(apply.getCustomerNo())) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "客户信息不能为空");
        }
        if (apply.getApplyType() == null || apply.getApplyType() < 1 || apply.getApplyType() > 2) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "申请类型非法");
        }
        if (apply.getApplyType() == CustomerApply.TYPE_TRANSFER && !StringUtils.hasText(apply.getNewOwner())) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "过户必须填写新户名");
        }
        Long pending = this.lambdaQuery()
                .eq(CustomerApply::getCustomerId, apply.getCustomerId())
                .eq(CustomerApply::getStatus, CustomerApply.ST_PENDING)
                .count();
        if (pending > 0) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "该客户已有待审核的变更申请");
        }
        Customer customer = customerService.getById(apply.getCustomerId());
        if (customer == null || customer.getDeleted() == 1) {
            throw new BusinessException(ResultCode.NOT_FOUND, "客户不存在");
        }
        apply.setId(null);
        apply.setApplyNo(nextApplyNo());
        apply.setOldOwner(customer.getCustomerName());
        apply.setStatus(CustomerApply.ST_PENDING);
        apply.setApplicant(StringUtils.hasText(applicant) ? applicant : "系统");
        apply.setDeleted(0);
        this.save(apply);
        log.info("客户变更申请提交: applyNo={}, customer={}, type={}",
                apply.getApplyNo(), apply.getCustomerNo(), apply.getApplyType());
        return apply;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CustomerApply audit(Long id, boolean pass, String remark, String auditor) {
        CustomerApply apply = this.getById(id);
        if (apply == null || apply.getDeleted() == 1) {
            throw new BusinessException(ResultCode.NOT_FOUND, "申请不存在：" + id);
        }
        if (apply.getStatus() != CustomerApply.ST_PENDING) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "该申请已审核");
        }
        if (pass) {
            // 自动执行变更
            if (apply.getApplyType() == CustomerApply.TYPE_TRANSFER) {
                Customer update = new Customer();
                update.setId(apply.getCustomerId());
                update.setCustomerName(apply.getNewOwner());
                update.setPhone(apply.getNewPhone());
                customerService.updateById(update);
            } else {
                customerService.updateStatus(apply.getCustomerId(), Customer.STATUS_CLOSED);
            }
            apply.setStatus(CustomerApply.ST_APPROVED);
        } else {
            apply.setStatus(CustomerApply.ST_REJECTED);
        }
        apply.setAuditor(StringUtils.hasText(auditor) ? auditor : "系统");
        apply.setAuditRemark(remark);
        apply.setAuditTime(LocalDateTime.now());
        this.updateById(apply);
        log.info("客户变更审核完成: applyNo={}, pass={}", apply.getApplyNo(), pass);
        return apply;
    }
}
