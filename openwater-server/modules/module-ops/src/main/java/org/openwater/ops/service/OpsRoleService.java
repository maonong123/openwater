package org.openwater.ops.service;

import java.util.Map;

/**
 * 运营域角色查询：userId → 职位（角色名）。
 * （D-O3 精简版：仅职位显示用；旧 isAdmin 已由权限码替代砍除。）
 */
public interface OpsRoleService {

    /** userId → 职位（角色名，多角色用「、」连接）。 */
    Map<Long, String> roleNamesByUserId();
}
