package org.openwater.system.service;

import org.openwater.system.dto.RoleSaveRequest;
import org.openwater.system.vo.RoleVO;

import java.util.List;

/**
 * 角色管理域（plan §Task 7 端点表 /api/system/role/*）。
 */
public interface RoleService {

    /** GET /role/list —— 全量角色（含停用，管理面示启停），sort 升序。 */
    List<RoleVO> list();

    /** POST /role —— 新增（name/code 必填，code 查重）。 */
    void create(RoleSaveRequest req);

    /** PUT /role —— 修改（code 改动查重除自身）。 */
    void update(RoleSaveRequest req);

    /** DELETE /role/{id} —— 逻辑删除；role_menu/user_role 关联行保留（R36 申报）。 */
    void delete(Long id);

    /** PUT /role/{id}/menus —— 角色授权菜单（@Transactional 两步：先删后批存，R30）。 */
    void assignMenus(Long roleId, List<Long> menuIds);

    /** GET /role/{id}/menus —— 角色授权回显（sys_role_menu eq role_id → menuIds；空授权=空列表；P4-A4）。 */
    List<Long> menuIdsOf(Long roleId);
}
