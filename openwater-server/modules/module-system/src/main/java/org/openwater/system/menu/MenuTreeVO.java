package org.openwater.system.menu;

import java.util.List;

/**
 * 动态路由节点（GET /api/system/auth/routes 载荷，六字段口径见 phase1b Task 6 控制者裁定 R19）：
 * id/name/path/component/icon/children，按钮（BUTTON）不进路由树，visible 不参与服务端过滤
 * （status 管后端拒绝、visible 管前端渲染——Task 11 双开关口径）。
 *
 * <p>record children 内部装的是构建期 ArrayList，树组装由 PermsLoader 一次性完成后只读输出。
 */
public record MenuTreeVO(Long id, String name, String path, String component, String icon,
                         List<MenuTreeVO> children) {
}
