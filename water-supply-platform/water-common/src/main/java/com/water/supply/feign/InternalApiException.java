package com.water.supply.feign;

/**
 * 内部服务调用业务失败（远端返回非 200 的业务 Result 时由 {@link FeignErrorDecoder} 抛出）。
 * message 即远端返回的业务提示（如“卡号已存在：xxx”）。
 */
public class InternalApiException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int code;

    public InternalApiException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}