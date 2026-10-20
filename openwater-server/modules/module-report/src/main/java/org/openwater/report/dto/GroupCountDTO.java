package org.openwater.report.dto;

import java.math.BigDecimal;

/** 分组计数（GROUP BY status 等），amount 可为 null（无金额维度的分组）。 */
public record GroupCountDTO(int status, long count, BigDecimal amount) {
}
