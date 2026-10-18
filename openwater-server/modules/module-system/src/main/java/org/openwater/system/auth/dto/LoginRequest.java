package org.openwater.system.auth.dto;

/**
 * 登录请求（port 自 water-supply-platform/water-service-user 的 LoginRequest，字段 username/password）。
 *
 * <p>record 形态（Task 6 控制者裁定 R15）：Jackson 对 record 的序列化 Spring Boot 3.2 原生支持；
 * <p>注册纪律：空串/缺失 username 由 LoginServiceImpl 入口防护直接 400「用户名不能为空」
 * （Step 0 D-S0-3：放行到 login_log 会在 NOT NULL 上挫出 500 绕开统一文案）；password 缺失/空串
 * 仍走「用户名或密码错误」统一口径（防用户名枚举，旧 port 语义）。
 */
public record LoginRequest(String username, String password) {
}
