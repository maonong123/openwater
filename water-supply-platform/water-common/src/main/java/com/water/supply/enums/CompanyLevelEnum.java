package com.water.supply.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 供水公司层级枚举：1-总公司, 2-二级供水公司, 3-三级供水公司
 */
@Getter
@AllArgsConstructor
public enum CompanyLevelEnum {

    HEADQUARTERS(1, "一级/总公司"),
    SECONDARY(2, "二级供水公司"),
    TERTIARY(3, "三级供水公司");

    private final int level;
    private final String desc;

    public static CompanyLevelEnum of(Integer level) {
        if (level == null) {
            return null;
        }
        return Arrays.stream(values())
                .filter(e -> e.getLevel() == level)
                .findFirst()
                .orElse(null);
    }
}
