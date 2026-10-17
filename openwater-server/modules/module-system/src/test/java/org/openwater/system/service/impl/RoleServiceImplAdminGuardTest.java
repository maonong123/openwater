package org.openwater.system.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.system.dto.RoleSaveRequest;
import org.openwater.system.entity.SysRole;
import org.openwater.system.mapper.SysRoleMapper;
import org.openwater.system.service.SysRoleMenuRelService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * R42 admin 角色护栏单测（修补轮 spec/quality C-1；全 mock 零容器，恰 2 方法=超 R38
 * 配额 ≤2 豁免）。
 *
 * <p>护栏三链耦合来源（RoleServiceImpl 类 javadoc）：PermissionService 直通判定 +
 * PermsLoader JOIN 装载 + JWT claims 的 roles——admin 角色被删/停/改码后 API 层无恢复
 * 路径，故 delete/status/code 三面封死、非耦合 patch（name/remark/sort）不受误伤。
 */
@ExtendWith(MockitoExtension.class)
class RoleServiceImplAdminGuardTest {

    private static final Long ADMIN_ID = 2001L; // V2__seed admin 角色 id

    @Mock
    private SysRoleMapper roleMapper;
    @Mock
    private SysRoleMenuRelService roleMenuRelService;

    private RoleServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new RoleServiceImpl(roleMapper, roleMenuRelService);
    }

    private static SysRole adminRole() {
        SysRole role = new SysRole();
        role.setId(ADMIN_ID);
        role.setName("超级管理员");
        role.setCode(RoleServiceImpl.ADMIN_ROLE_CODE);
        role.setStatus(1);
        return role;
    }

    /** case A：删除 admin 角色 → 400 + 指定文案；不删行、不触碰关联表。 */
    @Test
    @DisplayName("delete(admin) -> 「内置管理员角色不允许删除」400；deleteById/关联均不发生")
    void deleteAdminRoleRejected() {
        when(roleMapper.selectById(ADMIN_ID)).thenReturn(adminRole());

        BusinessException ex = assertThrows(BusinessException.class, () -> service.delete(ADMIN_ID));

        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), ex.getCode());
        assertEquals(RoleServiceImpl.ADMIN_DELETE_GUARD_MESSAGE, ex.getMessage());
        verify(roleMapper, never()).deleteById(any(Long.class));
        verifyNoInteractions(roleMenuRelService);
    }

    /** case B：update admin 提交 status=0 / code 改名 → 拒且 updateById 不发生；只改 remark 放行（误伤边界）。 */
    @Test
    @DisplayName("update(admin) status=0/code 改名拒「内置管理员角色不允许停用或修改编码」400；仅 remark patch 放行")
    void updateAdminCoupledFieldsRejectedNonCoupledPatchAllowed() {
        when(roleMapper.selectById(ADMIN_ID)).thenReturn(adminRole());

        // ① 停用面：status=0 拒，无 updateById
        BusinessException byStatus = assertThrows(BusinessException.class,
                () -> service.update(new RoleSaveRequest(ADMIN_ID, null, null, null, null, 0)));
        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), byStatus.getCode());
        assertEquals(RoleServiceImpl.ADMIN_UPDATE_GUARD_MESSAGE, byStatus.getMessage());

        // ② 改码面：code→"boss" 拒（护栏先于 requireCodeFree，无误入「已存在」分支）
        BusinessException byCode = assertThrows(BusinessException.class,
                () -> service.update(new RoleSaveRequest(ADMIN_ID, null, "boss", null, null, null)));
        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), byCode.getCode());
        assertEquals(RoleServiceImpl.ADMIN_UPDATE_GUARD_MESSAGE, byCode.getMessage());

        // ③ 误伤边界：admin 仅改 remark/name/非耦合面放行，updateById 恰好 1 次
        service.update(new RoleSaveRequest(ADMIN_ID, "超级管理员", null, "内置初始角色，勿改编码/停用", 100, null));

        verify(roleMapper, times(1)).updateById(any(SysRole.class)); // ①② 为 0 次 + ③ 为 1 次
        verify(roleMapper, never()).selectCount(any()); // ③ 无 code 提交 → requireCodeFree 查重不发生
        verifyNoInteractions(roleMenuRelService);
    }
}
