package org.openwater.system.auth.dto;

/**
 * 登录响应：userId + username + accessToken（plan §Task 6 紧凑形态，record 同 R15）。
 *
 * <p>旧用户服务为 Sa-Token 会话/Redis token 模型；新架构改为无状态 JWT
 * （sign 由 starter-security JwtUtil 承担，roles claim 携带启用角色编码）。
 */
public record LoginResponse(Long userId, String username, String accessToken) {
}
