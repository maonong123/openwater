package org.openwater.report.dto;

import java.math.BigDecimal;

/** 日趋势聚合行（date 为 yyyy-MM-dd）。 */
public record DailyValueDTO(String date, BigDecimal value) {
}
