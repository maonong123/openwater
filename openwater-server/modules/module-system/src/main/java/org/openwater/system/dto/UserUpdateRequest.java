package org.openwater.system.dto;

/**
 * 修改用户请求（PUT /api/system/user）。<b>partial patch 语义</b>：字段为 null 表示
 * 保持原值（不允许将已填列「清空」——与旧 port updateProfile 的空串处理同一权衡）。
 * id 必填；username 可改但走同值查重（唯一索引交互口径见 SysUser javadoc；
 * password 不在此端点——重置走 PUT /user/{id}/password）。
 */
public record UserUpdateRequest(Long id, Long deptId, String username, String nickname,
                                String mobile, String email, Integer status) {
}
