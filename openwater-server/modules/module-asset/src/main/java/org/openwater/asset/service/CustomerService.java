package org.openwater.asset.service;

import org.openwater.asset.dto.CustomerSaveRequest;
import org.openwater.asset.dto.CustomerUpdateRequest;
import org.openwater.asset.entity.Customer;
import org.openwater.common.result.PageResult;

import java.util.Map;

/**
 * 客户档案服务（port 自旧 CustomerService，语义逐字；适配点=BusinessException+
 * ResultCode / MP Page 分页骨架（PageResult 出口，R28 module-system 式样）/
 * DTO record 入参 / profile 资产域四段 D-A2，spec §4.1）。
 * upsertFromData 不定义（spec §1 决策，step 5）。
 */
public interface CustomerService {

    /**
     * 分页查询（keyword 模糊匹配编号/户名/电话，create_time 倒序）。
     */
    PageResult<Customer> page(long current, long size, String keyword, String companyCode, Integer status);

    /**
     * 新增（客户编号唯一校验；重复 409）。
     */
    Customer saveCustomer(CustomerSaveRequest req);

    /**
     * 更新（id 必存 404；编号不可与其他记录冲突；可选字段 hasText 口径）。
     */
    Customer updateCustomer(CustomerUpdateRequest req);

    /**
     * 更新状态（0正常 1暂停 2销户；值域外 400）。
     */
    void updateStatus(Long id, Integer status);

    /**
     * 逻辑删除（@TableLogic 承担）。
     */
    void deleteCustomer(Long id);

    /**
     * 客户 360 视图资产域段：档案 + meters + changes + applies（D-A2；跨域段待补）。
     */
    Map<String, Object> profile(Long id);
}
