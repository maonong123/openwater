package org.openwater.common.result;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 解析内部 HTTP 返回的 {@link Result} JSON（RestTemplate 拿到的是字符串）。
 */
public final class ResultJson {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ResultJson() {
    }

    public static boolean isSuccess(String body) {
        Integer code = readCode(body);
        return code != null && code == ResultCode.SUCCESS.getCode();
    }

    public static String message(String body) {
        if (body == null || body.isBlank()) {
            return "空响应";
        }
        try {
            JsonNode node = MAPPER.readTree(body);
            if (node.hasNonNull("message")) {
                return node.get("message").asText();
            }
            if (node.hasNonNull("msg")) {
                return node.get("msg").asText();
            }
        } catch (Exception ignored) {
        }
        return body.length() > 200 ? body.substring(0, 200) : body;
    }

    private static Integer readCode(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            JsonNode node = MAPPER.readTree(body);
            if (node.has("code") && node.get("code").canConvertToInt()) {
                return node.get("code").asInt();
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}
