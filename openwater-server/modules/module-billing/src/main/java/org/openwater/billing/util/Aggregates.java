package org.openwater.billing.util;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** 聚合查询结果转换：selectMaps 行 → 基本类型，null 一律按 0 处理（对应原 reduce(ZERO) 语义） */
public final class Aggregates {

    private Aggregates() {
    }

    /** 取聚合结果集首行；无行返回 null（COUNT/SUM 单行聚合语义） */
    public static Map<String, Object> first(List<Map<String, Object>> rows) {
        return rows == null || rows.isEmpty() ? null : rows.get(0);
    }

    public static long asLong(Object v) {
        return v == null ? 0L : Long.parseLong(String.valueOf(v));
    }

    public static BigDecimal asDecimal(Object v) {
        return v == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(v));
    }
}
