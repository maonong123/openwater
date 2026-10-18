package org.openwater.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.openwater.system.entity.SysUser;

/**
 * 用户 Mapper（Task 14 遗嘱⑦ 契约补注）。
 *
 * <p>selectByUsername 为手写 SQL：<b>不走 @TableLogic 自动注入</b>，deleted=0 必须保留在 SQL 中；
 * SELECT * 返回全列（含 password）——调用方必须经 DTO/脱敏出口，禁止实体直通 JSON（Task 14 ②）。
 */
public interface SysUserMapper extends BaseMapper<SysUser> {

    @Select("SELECT * FROM t_sys_user WHERE username = #{username} AND deleted = 0")
    SysUser selectByUsername(@Param("username") String username);
}
