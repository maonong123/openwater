package org.openwater.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.openwater.system.entity.SysMenu;
import java.util.List;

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
