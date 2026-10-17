package org.openwater.system.service;

import org.openwater.system.dto.DeptSaveRequest;
import org.openwater.system.vo.DeptTreeVO;

import java.util.List;

/**
 * 部门管理域（plan §Task 7 端点表 /api/system/dept/*）。
 * 树逻辑同菜单（R32：无类型过滤）；父级软删/停用默拒、自指环拒同 R33 口径平移。
 */
public interface DeptService {

    /** GET /dept/tree —— 管理端全量树（含停用行，断链兜底为根）。 */
    List<DeptTreeVO> tree();

    /** POST /dept —— 新增（父部门必须存在且启用）。 */
    void create(DeptSaveRequest req);

    /** PUT /dept —— 修改（自指/祖先成环拒）。 */
    void update(DeptSaveRequest req);

    /** DELETE /dept/{id} —— 逻辑删除（子部门构树期兜底为根；用户 dept_id 引用不级联，申报）。 */
    void delete(Long id);
}
