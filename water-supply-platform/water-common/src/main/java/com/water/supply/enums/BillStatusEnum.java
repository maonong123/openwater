package com.water.supply.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 账单状态枚举
 */
@Getter
@AllArgsConstructor
public enum BillStatusEnum {

    UNPAID(0, "未缴费"),
    PAID(1, "已缴费"),
    OVERDUE(2, "已逾期"),
    CANCELLED(3, "已作废");

    private final int code;
    private final String desc;
}
