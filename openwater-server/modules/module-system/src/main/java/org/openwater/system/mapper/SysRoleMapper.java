package org.openwater.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.openwater.system.entity.SysRole;

import java.util.List;

public interface SysRoleMapper extends BaseMapper<SysRole> {

    /**
     * 取用户关联的角色编码（PermsLoader.roleCodesOf 数据源，Task 6 控制者裁定 R13）。
     *
     * <p>手写 @Select SQL 不走 @TableLogic 自动注入，<b>deleted = 0 必须显式携带</b>；
     * status = 1 为旧 port 语义保留（water-service-user UserServiceImpl 登录取角色 keys
     * 时过滤启用角色，停用角色不进 token claim）。
     */
    @Select("SELECT r.code FROM t_sys_role r" +
            " JOIN t_sys_user_role ur ON ur.role_id = r.id" +
            " WHERE ur.user_id = #{userId} AND r.deleted = 0 AND r.status = 1")
    List<String> selectRoleCodesByUserId(@Param("userId") Long userId);
}
