package org.openwater.ops.service;

import java.util.Collection;
import java.util.Map;

/**
 * 运营域角色查询：userId → 职位（角色名）。
 * （D-O3 精简版：仅职位显示用；旧 isAdmin 已由权限码替代砍除。）
 */
public interface OpsRoleService {

    /**
     * 按给定 userId 集合查职位（角色名，多角色用「、」连接）。
     * 只拉相关行而非全量 user_role/role，供报警列表按本页 handler 精准取职位。
     */
    Map<Long, String> roleNamesByUserIds(Collection<Long> userIds);
}
