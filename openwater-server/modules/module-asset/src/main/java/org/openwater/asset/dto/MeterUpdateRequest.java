package org.openwater.asset.dto;

import java.time.LocalDate;

/**
 * 水表更新。
 */
public record MeterUpdateRequest(Long id, String meterNo, String meterModel, String manufacturer, String caliber,
        LocalDate installDate, String installAddress, String customerNo, String companyCode, String remark) { }
