package com.water.supply.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.water.supply.entity.Customer;

import java.util.Map;

/**
 * 客户档案服务
 */
public interface CustomerService extends IService<Customer> {

    /**
     * 分页查询（keyword 模糊匹配编号/户名/电话）
     */
    Page<Customer> page(long current, long size, String keyword, String companyCode, Integer status);

    /**
     * 新增（客户编号唯一校验）
     */
    Customer saveCustomer(Customer customer);

    /**
     * 更新（编号不可与其他记录冲突）
     */
    Customer updateCustomer(Customer customer);

    /**
     * 更新状态（0正常 1暂停 2销户）
     */
    void updateStatus(Long id, Integer status);

    /**
     * 逻辑删除
     */
    void deleteCustomer(Long id);

    /**
     * 数据接入时自动建档（已存在则跳过）
     */
    void upsertFromData(String customerNo, String customerName, String companyCode);

    /**
     * 客户 360 视图：档案 + 抄表记录 + 账单 + 缴费记录 + IC卡及流水（各取最近10条）
     */
    Map<String, Object> profile(Long id);
}
