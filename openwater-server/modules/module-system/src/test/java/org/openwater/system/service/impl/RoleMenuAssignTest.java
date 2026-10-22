package org.openwater.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.system.entity.SysRole;
import org.openwater.system.entity.SysRoleMenu;
import org.openwater.system.mapper.SysRoleMapper;
import org.openwater.system.service.SysRoleMenuRelService;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 角色授权菜单事务性单测（plan §Task 7 Step 2；Mockito 全 mock 零容器）。
 *
 * <p>控制者裁定 R30/R38：断言 mapper 交互顺序 <b>remove(wrapper 全删) → saveBatch
 * （两步都在 @Transactional 内）</b>；反射核查 @Transactional 存在；关联表 byId 禁用
 * 语义（SysRoleMenu 无主键）→ 交互点为 IService.remove(wrapper)/saveBatch，非
 * deleteById。
 */
@ExtendWith(MockitoExtension.class)
class RoleMenuAssignTest {

    private static final Long ROLE_ID = 2001L;

    @Mock
    private SysRoleMapper roleMapper;
    @Mock
    private SysRoleMenuRelService roleMenuRelService;

    @Captor
    private ArgumentCaptor<List<SysRoleMenu>> rowsCaptor;

    private RoleServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new RoleServiceImpl(roleMapper, roleMenuRelService);
    }

    private static SysRole role(Long id) {
        SysRole role = new SysRole();
        role.setId(id);
        role.setName("业务操作员");
        role.setCode("operator");
        return role;
    }

    /** 顺序断言：先 remove(全删该角色) 再 saveBatch(两列齐填+入参重复 id 去重)。 */
    @Test
    @DisplayName("assignMenus -> remove(wrapper) 先于 saveBatch，重复 menuIds 去重且两列齐填")
    void removeThenSaveBatchInOrder() {
        when(roleMapper.selectById(ROLE_ID)).thenReturn(role(ROLE_ID));

        service.assignMenus(ROLE_ID, Arrays.asList(3100L, 3111L, 3100L)); // 3100 重复

        InOrder inOrder = inOrder(roleMenuRelService);
        inOrder.verify(roleMenuRelService).remove(any());
        inOrder.verify(roleMenuRelService).saveBatch(rowsCaptor.capture());

        List<SysRoleMenu> rows = rowsCaptor.getValue();
        assertEquals(2, rows.size());
        for (SysRoleMenu row : rows) {
            assertEquals(ROLE_ID, row.getRoleId());
            assertNotNull(row.getMenuId()); // 两列齐填（saveBatch 前 service 层构造保证）
        }
        assertEquals(3100L, rows.get(0).getMenuId());
        assertEquals(3111L, rows.get(1).getMenuId());
    }

    /** 角色不存在 → 拒，两步一概不发生（无半途写入）。 */
    @Test
    @DisplayName("角色不存在 -> NOT_FOUND，remove/saveBatch 均不触碰")
    void assignToMissingRoleRejects() {
        when(roleMapper.selectById(ROLE_ID)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.assignMenus(ROLE_ID, List.of(3100L)));
        assertEquals(ResultCode.NOT_FOUND.getCode(), ex.getCode());

        verifyNoInteractions(roleMenuRelService);
    }

    /** 事务契约：assignMenus 必被 @Transactional 包裹（R38 反射核查层级）。 */
    @Test
    @DisplayName("assignMenus 带 @Transactional(rollbackFor=Exception)（反射核查存在）")
    void assignMenusIsTransactional() throws NoSuchMethodException {
        Method method = RoleServiceImpl.class.getMethod("assignMenus", Long.class, List.class);
        Transactional annotation = method.getAnnotation(Transactional.class);
        assertNotNull(annotation);
        assertEquals(Exception.class, annotation.rollbackFor()[0]); // 与实现 @Transactional(rollbackFor = Exception.class) 对齐
    }

    /** P4-A4 授权回显：有授权 → menuIds 原序返回。 */
    @Test
    @DisplayName("menuIdsOf 有授权 -> eq role_id 查询回 menuIds 列表")
    void menuIdsOfReturnsAssigned() {
        when(roleMapper.selectById(ROLE_ID)).thenReturn(role(ROLE_ID));
        SysRoleMenu r1 = new SysRoleMenu();
        r1.setRoleId(ROLE_ID);
        r1.setMenuId(3100L);
        SysRoleMenu r2 = new SysRoleMenu();
        r2.setRoleId(ROLE_ID);
        r2.setMenuId(3111L);
        when(roleMenuRelService.list(ArgumentMatchers.<Wrapper<SysRoleMenu>>any())).thenReturn(List.of(r1, r2));

        List<Long> ids = service.menuIdsOf(ROLE_ID);

        assertEquals(List.of(3100L, 3111L), ids);
    }

    /** P4-A4 授权回显：零授权 → 空列表（非 null）。 */
    @Test
    @DisplayName("menuIdsOf 零授权 -> 空列表")
    void menuIdsOfEmptyWhenUnassigned() {
        when(roleMapper.selectById(ROLE_ID)).thenReturn(role(ROLE_ID));
        when(roleMenuRelService.list(ArgumentMatchers.<Wrapper<SysRoleMenu>>any())).thenReturn(List.of());

        List<Long> ids = service.menuIdsOf(ROLE_ID);

        assertEquals(List.of(), ids);
    }
}

