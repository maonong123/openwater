package com.water.supply.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 数据接入/同步状态枚举
 */
@Getter
@AllArgsConstructor
public enum DataSyncStatusEnum {

    PENDING(0, "待处理"),
    PROCESSING(1, "处理中"),
    SUCCESS(2, "成功"),
    FAILED(3, "失败"),
    DEAD_LETTER(4, "死信");

    private final int code;
    private final String desc;
}
