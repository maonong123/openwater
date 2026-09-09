package com.water.supply.security;

import java.util.Set;

/**
 * 纯角色交集判定工具（无 Spring 依赖，便于单测）。
 * <p>
 * 规则：要求集合 {@code required} 为空（或 null）时直接放行；
 * 否则当前用户角色集合 {@code userRoles} 与要求集合任一命中即通过。
 */
public final class RequireRolesCheck {

    private RequireRolesCheck() {
    }

    /**
     * 判定当前用户角色是否满足 {@code required} 中的任一角色。
     *
     * @param userRoles 当前用户的角色集合（可为空/null）
     * @param required  接口要求的角色集合（可为空数组）
     * @return true 表示通过
     */
    public static boolean matches(Set<String> userRoles, String[] required) {
        if (required == null || required.length == 0) {
            return true;
        }
        if (userRoles == null || userRoles.isEmpty()) {
            return false;
        }
        for (String r : required) {
            if (r != null && userRoles.contains(r)) {
                return true;
            }
        }
        return false;
    }
}
