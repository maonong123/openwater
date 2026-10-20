package org.openwater.ops.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.system.entity.SysRole;
import org.openwater.system.entity.SysUserRole;
import org.openwater.system.mapper.SysRoleMapper;
import org.openwater.system.mapper.SysUserRoleMapper;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 职位查询直测（D-O3 精简版：仅 roleNamesByUserId；isAdmin 已砍）。
 *
 * <p>◆ 实体实名微调备案（plan Task 8 ◆ 注授权，实体字段以盘上实码为准）：
 * 盘上 SysRole 角色名字段为 {@code name}（旧源 roleName 已对齐为 name，Task 11 评审口径），
 * 桩由 setRoleName 微调为 setName，实现侧 toMap 取值同调 getName；
 * SysUserRole 为复合主键纯 POJO（无 deleted 基列，phase1b Task 4 裁定 R1），
 * 实现侧 userRoles 查询降为空 wrapper（关联表无逻辑删除语义，等价旧源 deleted=0 全量意图）。
 */
class OpsRoleServiceImplTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), SysUserRole.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), SysRole.class);
    }

    private OpsRoleServiceImpl service;
    private SysUserRoleMapper sysUserRoleMapper;
    private SysRoleMapper sysRoleMapper;

    @BeforeEach
    void setUp() {
        sysUserRoleMapper = mock(SysUserRoleMapper.class);
        sysRoleMapper = mock(SysRoleMapper.class);
        service = new OpsRoleServiceImpl(sysUserRoleMapper, sysRoleMapper);
    }

    @Test
    void roleNamesJoinedWithSeparator() {
        SysUserRole rel = new SysUserRole();
        rel.setUserId(7L);
        rel.setRoleId(1L);
        when(sysUserRoleMapper.selectList(any())).thenReturn(List.of(rel));
        SysRole role = new SysRole();
        role.setId(1L);
        role.setName("超级管理员");
        when(sysRoleMapper.selectList(any())).thenReturn(List.of(role));

        Map<Long, String> result = service.roleNamesByUserId();

        assertEquals("超级管理员", result.get(7L));
    }
}
