package org.openwater.system.dto;

/**
 * 部门保存请求（POST/PUT /api/system/dept 共用；PUT 时 body.id 必填）。
 * parentId 缺省 0（根=母组织层，V2 seed 样例口径：单组织+多部门树）。
 */
public record DeptSaveRequest(Long id, Long parentId, String name,
                              Integer sort, Integer status) {
}
