package com.water.supply.feign;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.water.supply.result.ResultCode;
import feign.FeignException;
import feign.Response;
import feign.codec.ErrorDecoder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Feign 错误解码：当远端返回非 200 的 Result JSON（业务失败，如“已存在”）时，
 * 抛出的异常 message 取自 Result.message，供调用方按既有幂等语义判断。
 */
public class FeignErrorDecoder {

    @Bean
    public ErrorDecoder errorDecoder() {
        return new ErrorDecoder() {
            private final ObjectMapper mapper = new ObjectMapper();

            @Override
            public Exception decode(String methodKey, Response response) {
                int status = response.status();
                // 5xx 视为系统错误，保留原始状态码与默认异常，供调用方按可重试错误处理；
                // 仅 4xx 才尝试解析远端 Result.message 作为业务失败（如"已存在"幂等判定）
                if (status >= 500) {
                    return FeignException.errorStatus(methodKey, response);
                }
                String body = null;
                try {
                    if (response.body() != null) {
                        body = new String(response.body().asInputStream().readAllBytes(),
                                java.nio.charset.StandardCharsets.UTF_8);
                    }
                } catch (Exception ignored) {
                    // 保留 null，走默认消息
                }
                if (body != null && !body.isBlank()) {
                    try {
                        JsonNode node = mapper.readTree(body);
                        String msg = null;
                        if (node.hasNonNull("message")) {
                            msg = node.get("message").asText();
                        } else if (node.hasNonNull("msg")) {
                            msg = node.get("msg").asText();
                        }
                        if (msg != null && !msg.isBlank()) {
                            return new InternalApiException(ResultCode.FAILED.getCode(), msg);
                        }
                    } catch (Exception ignored) {
                        // fall through
                    }
                }
                return FeignException.errorStatus(methodKey, response);
            }
        };
    }
}