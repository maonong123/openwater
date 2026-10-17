package org.openwater.system.service;

import org.openwater.system.dto.MenuSaveRequest;
import org.openwater.system.vo.AdminMenuTreeVO;

import java.util.List;

/**
 * 菜单管理域（plan §Task 7 端点表 /api/system/menu/*）。
 * 环拒绝在 CRUD 校验期（R33 兑现 Task 15 M3）；管理树含 BUTTON 全量。
 */
public interface MenuService {

    /** GET /menu/tree —— 管理端全量树（含 BUTTON/隐藏/停用行，断链兜底为根）。 */
    List<AdminMenuTreeVO> adminTree();

    /** POST /menu —— 新增（父节点必须存在且启用——软删/停用默拒，R33）。 */
    void create(MenuSaveRequest req);

    /** PUT /menu —— 修改（parentId==自身 or 沿链上溯回自身 → 拒，R33）。 */
    void update(MenuSaveRequest req);

    /** DELETE /menu/{id} —— 逻辑删除（子节点构树期兜底为根，不级联，申报）。 */
    void delete(Long id);
}
