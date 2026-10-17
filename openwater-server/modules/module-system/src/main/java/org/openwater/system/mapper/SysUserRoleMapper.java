package org.openwater.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.system.entity.SysUserRole;

/**
 * 用户-角色关联 Mapper。
 *
 * <p><b>警告：</b>实体 {@link SysUserRole} 无主键（两列联合主键 user_id + role_id，
 * 无基列），BaseMapper 的 byId 系方法（getById/updateById/deleteById 等）运行时不可用，
 * 仅可使用 insert/selectList/自定义 {@code @Select} SQL。
 */
public interface SysUserRoleMapper extends BaseMapper<SysUserRole> {
}
