package org.openwater.system.dto;

/**
 * 重置密码请求（PUT /api/system/user/{id}/password 管理员重置）。
 * 接 newPassword（裁定 R35：旧管理员重置流程无 oldPassword 校验——旧是固定值重置；
 * 长度 ≥6 为旧自改密码的最小长度策略平移，旧固定值 123456 亦满足）。
 */
public record PasswordResetRequest(String newPassword) {
}
