package org.openwater.report.dto;

import java.math.BigDecimal;

/** 公司用水量聚合行。 */
public record CompanyUsageDTO(String companyCode, BigDecimal usage) {
}
