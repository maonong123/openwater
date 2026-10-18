package org.openwater.asset.dto;

/**
 * 客户更新请求（id 必填；字符串字段 hasText 口径，spec §4.1）。
 */
public record CustomerUpdateRequest(Long id, String customerNo, String customerName, String phone,
        String address, Integer customerType, Integer waterUseType, String companyCode, String remark) { }
