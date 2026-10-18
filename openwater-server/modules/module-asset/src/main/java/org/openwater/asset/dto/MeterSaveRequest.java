package org.openwater.asset.dto;

import java.time.LocalDate;

/**
 * 水表新建。
 */
public record MeterSaveRequest(String meterNo, String meterModel, String manufacturer, String caliber,
        LocalDate installDate, String installAddress, String customerNo, String companyCode, String remark) { }
