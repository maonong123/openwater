package org.openwater.common.result;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 统一响应状态码
 */
@Getter
@AllArgsConstructor
public enum ResultCode {

    SUCCESS(200, "操作成功"),
    FAILED(500, "操作失败"),
    VALIDATE_FAILED(400, "参数校验失败"),
    UNAUTHORIZED(401, "暂未登录或token已过期"),
    FORBIDDEN(403, "没有相关权限"),
    NOT_FOUND(404, "资源不存在"),
    DATA_ALREADY_EXISTS(409, "数据已存在"),
    TOO_MANY_REQUESTS(429, "请求过于频繁"),

    // 业务错误码 1xxx
    BIZ_ERROR(1000, "业务处理异常"),
    WATER_COMPANY_NOT_SUPPORTED(1001, "不支持的供水公司层级"),
    DATA_ACCESS_FAILED(1002, "数据接入失败"),
    KAFKA_SEND_FAILED(1003, "消息发送失败"),
    METER_READ_FAILED(1101, "抄表失败"),
    RECONCILE_FAILED(1201, "对账失败"),
    PAYMENT_FAILED(1301, "支付失败"),
    IC_CARD_FAILED(1401, "IC卡处理失败"),
    BILLING_FAILED(1501, "账单生成失败");

    private final int code;
    private final String message;
}
