package org.openwater.system.dto;

/**
 * 角色保存请求（POST/PUT /api/system/role 共用；PUT 时 body.id 必填）。
 * 必填 name/code；remark 可空；缺省 sort=0、status=1。
 */
public record RoleSaveRequest(Long id, String name, String code,
                              String remark, Integer sort, Integer status) {
}
