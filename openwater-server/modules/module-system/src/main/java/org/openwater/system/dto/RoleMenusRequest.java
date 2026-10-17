package org.openwater.system.dto;

import java.util.List;

/**
 * 角色授权菜单请求（PUT /api/system/role/{id}/menus，VO 携 menuIds——plan §Task 7 端点表）。
 * menuIds null 视为清空授权（重置语义）；重复 id 自动去重（幂等写）。
 */
public record RoleMenusRequest(List<Long> menuIds) {
}
