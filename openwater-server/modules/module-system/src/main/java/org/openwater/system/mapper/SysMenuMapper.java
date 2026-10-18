package org.openwater.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.openwater.system.entity.SysMenu;
import java.util.List;

/**
 * 菜单 Mapper（Task 14 遗嘱⑦ 契约补注）。
 *
 * <p>两条 @Select 均手写 JOIN：<b>不走 @TableLogic 自动注入</b>，deleted=0 / status=1 必须保留在
 * SQL 中；ORDER BY m.sort 为全局序非树内序（Task 14 ③），构树由 TreeBuilder 兜底；
 * m.perm IS NOT NULL 不滤空串——perm 空串会穿透 perms 集（当前 seed 零空串，维护期若引入
 * 空串必须改 SQL）；改动任一条 SQL 需同步核对 PermsLoader 两条查询与 route/perms 口径一致。
 */
public interface SysMenuMapper extends BaseMapper<SysMenu> {
    @Select("SELECT DISTINCT m.* FROM t_sys_menu m " +
            " JOIN t_sys_role_menu rm ON rm.menu_id = m.id" +
            " JOIN t_sys_user_role ur ON ur.role_id = rm.role_id" +
            " WHERE ur.user_id = #{userId} AND m.deleted = 0 AND m.status = 1" +
            " ORDER BY m.sort")
    List<SysMenu> selectUserMenus(@Param("userId") Long userId);

    @Select("SELECT DISTINCT m.perm FROM t_sys_menu m" +
            " JOIN t_sys_role_menu rm ON rm.menu_id = m.id" +
            " JOIN t_sys_user_role ur ON ur.role_id = rm.role_id" +
            " WHERE ur.user_id = #{userId} AND m.deleted = 0 AND m.status = 1 AND m.perm IS NOT NULL")
    List<String> selectUserPerms(@Param("userId") Long userId);
}
