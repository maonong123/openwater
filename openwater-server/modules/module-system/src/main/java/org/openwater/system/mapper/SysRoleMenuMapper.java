package org.openwater.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.system.entity.SysRoleMenu;

/**
 * 角色-菜单关联 Mapper。
 *
 * <p><b>警告：</b>实体 {@link SysRoleMenu} 无主键（两列联合主键 role_id + menu_id，
 * 无基列），BaseMapper 的 byId 系方法（getById/updateById/deleteById 等）运行时不可用，
 * 仅可使用 insert/selectList/自定义 {@code @Select} SQL。
 */
public interface SysRoleMenuMapper extends BaseMapper<SysRoleMenu> {
}
