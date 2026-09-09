package com.water.supply.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.water.supply.entity.SysRole;
import com.water.supply.entity.SysUser;
import com.water.supply.entity.SysUserRole;
import com.water.supply.mapper.SysRoleMapper;
import com.water.supply.mapper.SysUserMapper;
import com.water.supply.mapper.SysUserRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 用户职位（角色名）查询：t_sys_user_role 关联 t_sys_role。
 * 供操作日志"操作人"、报警中心"处理人"、通知公告权限等场景共用。
 */
@Service
@RequiredArgsConstructor
public class UserRoleService {

    private static final String ROLE_SUPER_ADMIN = "超级管理员";

    private final SysUserRoleMapper sysUserRoleMapper;
    private final SysRoleMapper sysRoleMapper;
    private final SysUserMapper sysUserMapper;

    /**
     * 判断用户是否超级管理员（按用户名）
     */
    public boolean isAdmin(String username) {
        if (!StringUtils.hasText(username)) {
            return false;
        }
        SysUser user = sysUserMapper.selectOne(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        if (user == null) {
            return false;
        }
        String roleNames = roleNamesByUserId().getOrDefault(user.getId(), "");
        return roleNames.contains(ROLE_SUPER_ADMIN);
    }

    /**
     * userId -> 职位（角色名，多角色用「、」连接）
     */
    public Map<Long, String> roleNamesByUserId() {
        List<SysUserRole> userRoles = sysUserRoleMapper.selectList(
                new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getDeleted, 0));
        if (userRoles.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> roleNameById = sysRoleMapper.selectList(
                        new LambdaQueryWrapper<SysRole>().eq(SysRole::getDeleted, 0)).stream()
                .collect(Collectors.toMap(SysRole::getId, SysRole::getRoleName, (a, b) -> a));
        Map<Long, String> result = new HashMap<>();
        for (SysUserRole ur : userRoles) {
            String roleName = roleNameById.get(ur.getRoleId());
            if (roleName == null) {
                continue;
            }
            result.merge(ur.getUserId(), roleName, (a, b) -> a + "、" + b);
        }
        return result;
    }
}
