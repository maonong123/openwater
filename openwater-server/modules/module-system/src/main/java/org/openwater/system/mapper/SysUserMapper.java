package org.openwater.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.openwater.system.entity.SysUser;

public interface SysUserMapper extends BaseMapper<SysUser> {

    @Select("SELECT * FROM t_sys_user WHERE username = #{username} AND deleted = 0")
    SysUser selectByUsername(@Param("username") String username);
}
