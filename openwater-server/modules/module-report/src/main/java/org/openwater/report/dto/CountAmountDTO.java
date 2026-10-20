package org.openwater.report.dto;

import java.math.BigDecimal;

/** 单行聚合计数+金额（COUNT(*)/SUM(col)）。 */
public record CountAmountDTO(long count, BigDecimal amount) {
}
