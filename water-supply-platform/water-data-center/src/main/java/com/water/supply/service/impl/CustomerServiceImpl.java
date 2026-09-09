package com.water.supply.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.water.supply.entity.Bill;
import com.water.supply.entity.Customer;
import com.water.supply.entity.IcCard;
import com.water.supply.entity.IcCardTrans;
import com.water.supply.entity.MeterReadRecord;
import com.water.supply.entity.PaymentOrder;
import com.water.supply.mapper.BillMapper;
import com.water.supply.mapper.CustomerMapper;
import com.water.supply.mapper.IcCardMapper;
import com.water.supply.mapper.IcCardTransMapper;
import com.water.supply.mapper.MeterReadRecordMapper;
import com.water.supply.mapper.PaymentOrderMapper;
import com.water.supply.result.ResultCode;
import com.water.supply.exception.BusinessException;
import com.water.supply.service.CustomerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 客户档案服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CustomerServiceImpl extends ServiceImpl<CustomerMapper, Customer> implements CustomerService {

    private final MeterReadRecordMapper meterReadRecordMapper;
    private final BillMapper billMapper;
    private final PaymentOrderMapper paymentOrderMapper;
    private final IcCardMapper icCardMapper;
    private final IcCardTransMapper icCardTransMapper;

    @Override
    public Page<Customer> page(long current, long size, String keyword, String companyCode, Integer status) {
        LambdaQueryWrapper<Customer> w = new LambdaQueryWrapper<>();
        w.eq(Customer::getDeleted, 0)
                .and(StringUtils.hasText(keyword), wr -> wr
                        .like(Customer::getCustomerNo, keyword)
                        .or().like(Customer::getCustomerName, keyword)
                        .or().like(Customer::getPhone, keyword))
                .eq(StringUtils.hasText(companyCode), Customer::getCompanyCode, companyCode)
                .eq(status != null, Customer::getStatus, status)
                .orderByDesc(Customer::getCreateTime);
        return this.page(new Page<>(current, size), w);
    }

    @Override
    public Customer saveCustomer(Customer customer) {
        checkNoUnique(customer.getCustomerNo(), null);
        customer.setId(null);
        customer.setDeleted(0);
        if (customer.getStatus() == null) customer.setStatus(Customer.STATUS_NORMAL);
        this.save(customer);
        log.info("新增客户档案: {}", customer.getCustomerNo());
        return customer;
    }

    @Override
    public Customer updateCustomer(Customer customer) {
        if (customer.getId() == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "客户ID不能为空");
        }
        if (this.getById(customer.getId()) == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "客户不存在：" + customer.getId());
        }
        checkNoUnique(customer.getCustomerNo(), customer.getId());
        this.updateById(customer);
        return this.getById(customer.getId());
    }

    private void checkNoUnique(String customerNo, Long excludeId) {
        if (!StringUtils.hasText(customerNo)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "客户编号不能为空");
        }
        Long count = this.lambdaQuery()
                .eq(Customer::getCustomerNo, customerNo)
                .ne(excludeId != null, Customer::getId, excludeId)
                .count();
        if (count > 0) {
            throw new BusinessException(ResultCode.DATA_ALREADY_EXISTS, "客户编号已存在：" + customerNo);
        }
    }

    @Override
    public void updateStatus(Long id, Integer status) {
        if (status == null || status < 0 || status > 2) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "状态值非法");
        }
        this.update(new LambdaUpdateWrapper<Customer>()
                .eq(Customer::getId, id)
                .set(Customer::getStatus, status));
    }

    @Override
    public void deleteCustomer(Long id) {
        this.update(new LambdaUpdateWrapper<Customer>()
                .eq(Customer::getId, id)
                .set(Customer::getDeleted, 1));
        log.info("客户档案已删除: id={}", id);
    }

    @Override
    public void upsertFromData(String customerNo, String customerName, String companyCode) {
        if (!StringUtils.hasText(customerNo)) {
            return;
        }
        Customer existed = this.lambdaQuery().eq(Customer::getCustomerNo, customerNo).one();
        if (existed != null) {
            boolean changed = false;
            if (StringUtils.hasText(customerName) && !customerName.equals(existed.getCustomerName())) {
                existed.setCustomerName(customerName);
                changed = true;
            }
            if (StringUtils.hasText(companyCode) && !companyCode.equals(existed.getCompanyCode())) {
                existed.setCompanyCode(companyCode);
                changed = true;
            }
            if (changed) {
                this.updateById(existed);
                log.info("数据接入更新档案: customerNo={}, name={}, company={}",
                        customerNo, existed.getCustomerName(), existed.getCompanyCode());
            }
            return;
        }
        Customer customer = new Customer();
        customer.setCustomerNo(customerNo);
        customer.setCustomerName(StringUtils.hasText(customerName) ? customerName : customerNo);
        customer.setCompanyCode(companyCode);
        customer.setCustomerType(1);
        customer.setWaterUseType(1);
        customer.setStatus(Customer.STATUS_NORMAL);
        customer.setDeleted(0);
        this.save(customer);
        log.info("数据接入自动建档: customerNo={}, name={}", customerNo, customer.getCustomerName());
    }

    @Override
    public Map<String, Object> profile(Long id) {
        Customer customer = this.getById(id);
        if (customer == null || customer.getDeleted() == 1) {
            throw new BusinessException(ResultCode.NOT_FOUND, "客户不存在：" + id);
        }
        String no = customer.getCustomerNo();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("customer", customer);
        result.put("meterReads", meterReadRecordMapper.selectList(
                new LambdaQueryWrapper<MeterReadRecord>()
                        .eq(MeterReadRecord::getCustomerNo, no)
                        .orderByDesc(MeterReadRecord::getCreateTime)
                        .last("LIMIT 10")));
        result.put("bills", billMapper.selectList(
                new LambdaQueryWrapper<Bill>()
                        .eq(Bill::getCustomerNo, no)
                        .orderByDesc(Bill::getGenerateTime)
                        .last("LIMIT 10")));
        result.put("payments", paymentOrderMapper.selectList(
                new LambdaQueryWrapper<PaymentOrder>()
                        .eq(PaymentOrder::getCustomerNo, no)
                        .orderByDesc(PaymentOrder::getCreateTime)
                        .last("LIMIT 10")));
        List<IcCard> cards = icCardMapper.selectList(
                new LambdaQueryWrapper<IcCard>()
                        .eq(IcCard::getCustomerNo, no)
                        .orderByDesc(IcCard::getCreateTime)
                        .last("LIMIT 10"));
        result.put("icCards", cards);
        // 单次 in 查询替代逐卡查询（避免 N+1）
        List<String> cardNos = cards.stream().map(IcCard::getCardNo).toList();
        List<IcCardTrans> trans = cardNos.isEmpty() ? new ArrayList<>()
                : icCardTransMapper.selectList(
                        new LambdaQueryWrapper<IcCardTrans>()
                                .in(IcCardTrans::getCardNo, cardNos)
                                .orderByDesc(IcCardTrans::getCreateTime)
                                .last("LIMIT 10"));
        result.put("icTrans", trans);
        return result;
    }
}
