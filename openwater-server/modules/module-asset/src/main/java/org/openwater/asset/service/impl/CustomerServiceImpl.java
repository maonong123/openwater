package org.openwater.asset.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.openwater.asset.dto.CustomerSaveRequest;
import org.openwater.asset.dto.CustomerUpdateRequest;
import org.openwater.asset.entity.Customer;
import org.openwater.asset.entity.CustomerApply;
import org.openwater.asset.entity.MeterChange;
import org.openwater.asset.entity.MeterInfo;
import org.openwater.asset.mapper.CustomerApplyMapper;
import org.openwater.asset.mapper.CustomerMapper;
import org.openwater.asset.mapper.MeterChangeMapper;
import org.openwater.asset.mapper.MeterInfoMapper;
import org.openwater.asset.service.CustomerCrossDomainReader;
import org.openwater.asset.service.CustomerService;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.ResultCode;
import org.openwater.metering.entity.MeterReadRecord;
import org.openwater.metering.mapper.MeterReadRecordMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 客户档案服务实现（port 自 water-supply-platform/water-data-center 的
 * CustomerServiceImpl，业务逻辑逐字；适配点见 spec §4.1）：
 * <ul>
 *   <li>异常换 BusinessException+ResultCode（旧 ResultCode 同名映射，禁新增枚举）；</li>
 *   <li>分页骨架换 MP Page + PageResult 出口（module-system 式样 R28）；
 *       旧 eq(deleted,0) 由 @TableLogic 自动追加，不再手写；</li>
 *   <li>入参换 DTO record，setter 平射（字符串 hasText、数值 != null 分型，spec §4.1）；</li>
 *   <li>update/updateStatus 先 selectById 载实体（带 version 乐观锁，module-system 先例）
 *       再 updateById，缺失 404；</li>
 *   <li>profile 返回资产域四段（customer/meters/changes/applies）+ 跨域五段
 *       （meterReads 第一波 + bills/payments/icCards/icTrans 第二波 SPI 渐补，
 *       D-A2：readSections 由 server 启动器实现回装，asset 禁依赖 billing/payment）；</li>
 *   <li>默认值 type 1/1：plan §Task 4 case 2 规定（savePersistsNewCustomer），
 *       语义取旧 upsertFromData 平移，spec 驱动增强。</li>
 * </ul>
 * upsertFromData 不定义（spec §1 决策，step 5）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CustomerServiceImpl implements CustomerService {

    private final CustomerMapper customerMapper;
    private final MeterInfoMapper meterInfoMapper;
    private final MeterChangeMapper meterChangeMapper;
    private final CustomerApplyMapper customerApplyMapper;
    // P4-B1 跨域只读段第一波（D-A2 渐补）：metering 抄表段（metering 单向无环）；
    // 第二波（D-A2 SPI 方案 A）：bills/payments/icCards/icTrans 四段经
    // CustomerCrossDomainReader SPI 由 server 回装（asset 禁依赖 billing/payment，pom 备案同步）
    private final MeterReadRecordMapper meterReadRecordMapper;
    private final CustomerCrossDomainReader crossDomainReader;

    @Override
    public PageResult<Customer> page(long current, long size, String keyword, String companyCode, Integer status) {
        Page<Customer> p = customerMapper.selectPage(new Page<>(current, size),
                Wrappers.<Customer>lambdaQuery()
                        .and(StringUtils.hasText(keyword), wr -> wr
                                .like(Customer::getCustomerNo, keyword)
                                .or().like(Customer::getCustomerName, keyword)
                                .or().like(Customer::getPhone, keyword))
                        .eq(StringUtils.hasText(companyCode), Customer::getCompanyCode, companyCode)
                        .eq(status != null, Customer::getStatus, status)
                        .orderByDesc(Customer::getCreateTime));
        return PageResult.of(p.getTotal(), p.getCurrent(), p.getSize(), p.getRecords());
    }

    @Override
    public Customer saveCustomer(CustomerSaveRequest req) {
        checkNoUnique(req.customerNo(), null);
        Customer customer = new Customer();
        customer.setCustomerNo(req.customerNo());
        customer.setCustomerName(req.customerName());
        customer.setPhone(req.phone());
        customer.setAddress(req.address());
        customer.setCustomerType(req.customerType());
        customer.setWaterUseType(req.waterUseType());
        customer.setCompanyCode(req.companyCode());
        customer.setRemark(req.remark());
        // 类型/状态缺省平移（plan §Task 4 case 2：type 默认 1/1、status=0）
        if (customer.getCustomerType() == null) customer.setCustomerType(1);
        if (customer.getWaterUseType() == null) customer.setWaterUseType(1);
        if (customer.getStatus() == null) customer.setStatus(Customer.STATUS_NORMAL);
        customerMapper.insert(customer);
        log.info("新增客户档案: {}", customer.getCustomerNo());
        return customer;
    }

    @Override
    public Customer updateCustomer(CustomerUpdateRequest req) {
        if (req.id() == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "客户ID不能为空");
        }
        Customer customer = customerMapper.selectById(req.id());
        if (customer == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "客户不存在：" + req.id());
        }
        // 旧 updateCustomer 全字段更新，新面为 patch：字符串 hasText 口径（M-3/Step 0 dict 先例）、数值 != null
        if (StringUtils.hasText(req.customerNo())) {
            checkNoUnique(req.customerNo(), req.id());
            customer.setCustomerNo(req.customerNo());
        }
        if (StringUtils.hasText(req.customerName())) customer.setCustomerName(req.customerName());
        if (StringUtils.hasText(req.phone())) customer.setPhone(req.phone());
        if (StringUtils.hasText(req.address())) customer.setAddress(req.address());
        if (StringUtils.hasText(req.companyCode())) customer.setCompanyCode(req.companyCode());
        if (StringUtils.hasText(req.remark())) customer.setRemark(req.remark());
        if (req.customerType() != null) customer.setCustomerType(req.customerType());
        if (req.waterUseType() != null) customer.setWaterUseType(req.waterUseType());
        customerMapper.updateById(customer);
        return customerMapper.selectById(req.id());
    }

    private void checkNoUnique(String customerNo, Long excludeId) {
        if (!StringUtils.hasText(customerNo)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "客户编号不能为空");
        }
        Long count = customerMapper.selectCount(Wrappers.<Customer>lambdaQuery()
                .eq(Customer::getCustomerNo, customerNo)
                .ne(excludeId != null, Customer::getId, excludeId));
        if (count > 0) {
            throw new BusinessException(ResultCode.DATA_ALREADY_EXISTS, "客户编号已存在：" + customerNo);
        }
    }

    @Override
    public void updateStatus(Long id, Integer status) {
        if (status == null || status < Customer.STATUS_NORMAL || status > Customer.STATUS_CLOSED) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "状态值非法");
        }
        // 旧为 wrapper set 一句话 update；新面载实体 updateById（乐观锁前提），缺失 404
        Customer customer = customerMapper.selectById(id);
        if (customer == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "客户不存在：" + id);
        }
        customer.setStatus(status);
        customerMapper.updateById(customer);
        log.info("客户状态更新: id={}, status={}", id, status);
    }

    @Override
    public void deleteCustomer(Long id) {
        customerMapper.deleteById(id); // 逻辑删除：@TableLogic → UPDATE deleted=1（旧 set deleted=1 同语义）
        log.info("客户档案已删除: id={}", id);
    }

    @Override
    public Map<String, Object> profile(Long id) {
        Customer customer = customerMapper.selectById(id);
        // 旧源另有 deleted==1 判空——@TableLogic 下 selectById 已滤逻辑删行，判死码不保留
        if (customer == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "客户不存在：" + id);
        }
        String no = customer.getCustomerNo();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("customer", customer);
        // D-A2：本步只接资产域三 Mapper（meter/apply/change）+ customer 本体；
        // 各段口径取旧 profile 五域 Wrapper 同款（eq customerNo + create_time 倒序 LIMIT 10）
        result.put("meters", meterInfoMapper.selectList(Wrappers.<MeterInfo>lambdaQuery()
                .eq(MeterInfo::getCustomerNo, no)
                .orderByDesc(MeterInfo::getCreateTime)
                .last("LIMIT 10")));
        result.put("changes", meterChangeMapper.selectList(Wrappers.<MeterChange>lambdaQuery()
                .eq(MeterChange::getCustomerNo, no)
                .orderByDesc(MeterChange::getCreateTime)
                .last("LIMIT 10")));
        result.put("applies", customerApplyMapper.selectList(Wrappers.<CustomerApply>lambdaQuery()
                .eq(CustomerApply::getCustomerNo, no)
                .orderByDesc(CustomerApply::getCreateTime)
                .last("LIMIT 10")));
        // P4-B1 跨域段第一波（D-A2 渐补）：抄表记录一段（LIMIT 10）；
        // 第二波（D-A2 SPI 方案 A）：bills/payments/icCards/icTrans 四段由
        // crossDomainReader.readSections 回装（server impl 承担查询与 LIMIT 10 口径）
        result.put("meterReads", meterReadRecordMapper.selectList(Wrappers.<MeterReadRecord>lambdaQuery()
                .eq(MeterReadRecord::getCustomerNo, no)
                .orderByDesc(MeterReadRecord::getReadTime)
                .last("LIMIT 10")));
        Map<String, Object> cross = crossDomainReader.readSections(no);
        if (cross != null) {
            result.putAll(cross);
        }
        return result;
    }
}
