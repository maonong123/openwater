package org.openwater.system.auth;

import org.openwater.system.auth.dto.LoginRequest;
import org.openwater.system.auth.dto.LoginResponse;

/**
 * 登录/登出契约（plan §Task 6 骨架接口；依赖与签名为权威，实现以旧登录逻辑 port 为准）。
 */
public interface LoginService {

    /**
     * 登录：防暴破检查（连续失败计数）→ 凭证校验 → 签发 JWT。
     *
     * @param req 用户名/密码
     * @param ip  客户端来源 IP（登录日志落库用）
     */
    LoginResponse login(LoginRequest req, String ip);

    /**
     * 登出：将原串 token 写入黑名单（key 复用 JwtAuthenticationFilter.BLACKLIST_PREFIX，
     * TTL 31 天），JwtAuthenticationFilter 对黑名单 token 不再还原认证态。
     *
     * @param rawToken 请求头 Authorization 剥离 Bearer 后的原串 token
     */
    void logout(String rawToken);

    /**
     * 自助改密（Phase ④ Task 1 / P4-A1）：旧密码 bcrypt 校验错 → 400「旧密码不正确」；
     * 新密码空白/短于 6 位 → 400「新密码长度不能少于 6 位」；通过 → 仅携 id+encode(newPassword)
     * 走 updateById（null 字段不覆写，resetPassword 同款）。
     *
     * @param userId      当前认证用户（JWT principal）
     * @param oldPassword 旧密码明文
     * @param newPassword 新密码明文
     */
    void changePassword(Long userId, String oldPassword, String newPassword);
}
