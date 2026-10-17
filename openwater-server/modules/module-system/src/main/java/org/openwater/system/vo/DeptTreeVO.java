package org.openwater.system.vo;

import java.util.List;

/**
 * 部门树节点（GET /api/system/dept/tree，控制者裁定 R32：同 R31 树逻辑，无类型过滤；
 * 含停用部门——管理面需可见可改启停）。
 */
public record DeptTreeVO(Long id, Long parentId, String name,
                         Integer sort, Integer status,
                         List<DeptTreeVO> children) {
}
