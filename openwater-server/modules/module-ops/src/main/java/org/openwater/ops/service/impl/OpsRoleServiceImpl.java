package org.openwater.ops.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.openwater.ops.service.OpsRoleService;
import org.openwater.system.entity.SysRole;
import org.openwater.system.entity.SysUserRole;
import org.openwater.system.mapper.SysRoleMapper;
import org.openwater.system.mapper.SysUserRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 用户职位（角色名）查询：t_sys_user_role 关联 t_sys_role。
 * 供报警中心"处理人职位"显示（enrichHandlerRole）共用。
 *
 * <p>◆ 备案（plan Task 8 ◆ 注授权，实体字段以盘上实码为准，旧源 UserRoleService.L52~70 port）：
 * ① 盘上 SysUserRole 为复合主键纯 POJO（user_id/role_id，无 deleted 基列——phase1b Task 4 裁定 R1），
 * 旧源 eq(SysUserRole::getDeleted, 0) 无对应实体列不可编译，降为空 wrapper 查询
 * （关联表本无逻辑删除语义，与旧源 deleted=0 全量意图等价；此处按 userId in 收窄，不再全量）。
 * ② 盘上 SysRole 角色名字段为 name（旧 roleName 已对齐为 name，Task 11 评审口径），
 * toMap 取值 SysRole::getName；deleted 过滤保留（MpBaseEntity @TableLogic 基列在）。
 */
@Service
@RequiredArgsConstructor
public class OpsRoleServiceImpl implements OpsRoleService {

    private final SysUserRoleMapper sysUserRoleMapper;
    private final SysRoleMapper sysRoleMapper;

    /** 按给定 userId 集合查职位（多角色用「、」连接）——只拉相关行，不全量扫组织表。 */
    @Override
    public Map<Long, String> roleNamesByUserIds(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        List<SysUserRole> userRoles = sysUserRoleMapper.selectList(
                new LambdaQueryWrapper<SysUserRole>().in(SysUserRole::getUserId, userIds));
        if (userRoles.isEmpty()) {
            return Map.of();
        }
        // 仅拉本批涉及的角色，避免全量 role 表
        List<Long> roleIds = userRoles.stream().map(SysUserRole::getRoleId).distinct().toList();
        Map<Long, String> roleNameById = sysRoleMapper.selectList(
                        new LambdaQueryWrapper<SysRole>()
                                .in(SysRole::getId, roleIds)
                                .eq(SysRole::getDeleted, 0)).stream()
                .collect(Collectors.toMap(SysRole::getId, SysRole::getName, (a, b) -> a));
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
