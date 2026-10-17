package org.openwater.system.dto;

/**
 * 新增用户请求（POST /api/system/user，port 自旧 SysUserAdminController.save 表单 Credentials
 * + 新 DDL NOT NULL 面）。必填：username/password/nickname/deptId（t_sys_user 四列
 * NOT NULL）；mobile/email 可空；缺省 status=1。
 *
 * <p>旧 port create 不携带 roleIds（本轮自证：SysUserAdminController.save 无角色写点），
 * 沿用——用户-角色关联暂无维护端点（裁定 R30 沿旧语义申报）。
 */
public record UserSaveRequest(Long deptId, String username, String password,
                              String nickname, String mobile, String email,
                              Integer status) {
}
