package org.openwater.system.auth.dto;

/**
 * 登录请求（port 自 water-supply-platform/water-service-user 的 LoginRequest，字段 username/password）。
 *
 * <p>record 形态（Task 6 控制者裁定 R15）：Jackson 对 record 的序列化 Spring Boot 3.2 原生支持；
 * 旧的 @NotBlank 校验随 @Valid 端点校验在后续接入时补充，登录当前为空串/缺失字段直接走
 * 「用户名或密码错误」统一口径（防用户名枚举，旧 port 语义）。
 */
public record LoginRequest(String username, String password) {
}
