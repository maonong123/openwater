package org.openwater.system.vo;

import org.openwater.system.entity.enums.MenuType;

import java.util.List;

/**
 * 管理端菜单树节点（GET /api/system/menu/tree，控制者裁定 R31）。
 *
 * <p>与路由树 {@link org.openwater.system.menu.MenuTreeVO}（仅六字段、无 BUTTON）
 * 区别：管理树含 BUTTON 与「隐藏/停用」菜单（visible/status 全量出，管理面要能
 * 编辑启停），并多出 parentId/sort/menuType/perm/visible/status 编辑所需字段。
 * 数据源=全表查询（BaseMapper.selectList，@TableLogic 自动剔除 deleted），内存构树，
 * root=0，兄弟按 sort 全局序，断链/自指兜底为根（TreeBuilder javadoc 口径）。
 *
 * <p><b>menuType 的 JSON 契约（控制者裁定 R27）</b>：{@link MenuType} 无 @JsonValue，
 * Jackson 默认按枚举 <b>name</b> 序列化为 "DIR"/"MENU"/"BUTTON"；落库走 MP
 * @EnumValue → TINYINT 1/2/3。故本字段 HTTP 面是枚举名、存储面是整数，与 V2 seed
 * 字典 menu_type 的 '1'/'2'/'3'（整数表示）双表示共存——前端按 name 消费，
 * 仅在查字典表展示中文标签时用整数码对应，两通道不做互转（各伙其职）。
 */
public record AdminMenuTreeVO(Long id, Long parentId, String name, String path,
                              String component, String icon, Integer sort,
                              MenuType menuType, String perm,
                              Integer visible, Integer status,
                              List<AdminMenuTreeVO> children) {
}
