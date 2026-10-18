package org.openwater.asset.dto;

/**
 * 客户新建请求。
 */
public record CustomerSaveRequest(String customerNo, String customerName, String phone,
        String address, Integer customerType, Integer waterUseType, String companyCode, String remark) { }
