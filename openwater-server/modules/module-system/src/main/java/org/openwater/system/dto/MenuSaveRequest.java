package org.openwater.system.dto;

import org.openwater.system.entity.enums.MenuType;

/**
 * 菜单保存请求（POST/PUT /api/system/menu 共用；PUT 时 body.id 必填）。
 * menuType 请求面取枚举 <b>name</b>（"DIR"/"MENU"/"BUTTON"，R27 序列化契约）；
 * parentId 缺省 0（根）；visible/status 缺省 1；sort 缺省 0。
 */
public record MenuSaveRequest(Long id, Long parentId, String name, String path,
                              String component, String icon, Integer sort,
                              MenuType menuType, String perm,
                              Integer visible, Integer status) {
}
