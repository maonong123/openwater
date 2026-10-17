package org.openwater.system.vo;

/**
 * 角色出口 VO（role/list /role CRUD 面；含停用角色——管理面需可见可改启停）。
 */
public record RoleVO(Long id, String name, String code, String remark,
                     Integer sort, Integer status) {
}
