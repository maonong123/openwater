package org.openwater.system.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.system.dto.RoleSaveRequest;
import org.openwater.system.entity.SysRole;
import org.openwater.system.entity.SysRoleMenu;
import org.openwater.system.mapper.SysRoleMapper;
import org.openwater.system.service.RoleService;
import org.openwater.system.service.SysRoleMenuRelService;
import org.openwater.system.vo.RoleVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 角色管理实现（旧 port 无角色管理面，本域为 plan §Task 7 new-open + R30 事务范式）。
 *
 * <p><b>R30（报）</b>：分配菜单 = {@code @Transactional} 包「remove(wrapper 全删该角色
 * 关联) + saveBatch(两列齐填)」两步，均在事务内；关联 Mapper 的 byId 系禁用（无主键）
 * 故用 IService.remove(wrapper)/saveBatch（saveBatch 为 IService 专属 API——
 * mapper 层无此方法，报告申报）。menuIds={@code null}=清空授权（重置）；重复 id 去重
 * （组合主键 NOT NULL，重复写直接冲突）。menuIds 不逐个校验存在性（DDL 无外键，
 * 与 V2 seed 直灌 t_sys_role_menu 同口径，申报）。
 *
 * <p><b>R36（报）</b>：delete 逻辑删除，role_menu/user_role 关联行保留——
 * PermsLoader 的 selectRoleCodesByUserId/selectUserPerms JOIN 均带
 * r.deleted=0 / r.status=1（或 m.deleted=0 and m.status=1）过滤，停用/软删角色的
 * 陈旧关联行不发生权限泄漏；关联表自身无 deleted 列，无从级联清。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RoleServiceImpl implements RoleService {

    private final SysRoleMapper roleMapper;
    private final SysRoleMenuRelService roleMenuRelService;

    @Override
    public List<RoleVO> list() {
        return roleMapper.selectList(Wrappers.<SysRole>lambdaQuery().orderByAsc(SysRole::getSort))
                .stream()
                .map(r -> new RoleVO(r.getId(), r.getName(), r.getCode(), r.getRemark(),
                        r.getSort(), r.getStatus()))
                .toList();
    }

    @Override
    public void create(RoleSaveRequest req) {
        if (!StringUtils.hasText(req.name())) throw new BusinessException(ResultCode.VALIDATE_FAILED, "角色名称不能为空");
        if (!StringUtils.hasText(req.code())) throw new BusinessException(ResultCode.VALIDATE_FAILED, "角色编码不能为空");
        requireCodeFree(req.code(), null);

        SysRole role = new SysRole();
        role.setName(req.name());
        role.setCode(req.code());
        role.setRemark(req.remark());
        role.setSort(req.sort() == null ? 0 : req.sort());
        role.setStatus(req.status() == null ? 1 : req.status());
        roleMapper.insert(role);
        log.info("新增角色: {}", role.getCode());
    }

    @Override
    public void update(RoleSaveRequest req) {
        if (req.id() == null) throw new BusinessException(ResultCode.VALIDATE_FAILED, "角色id不能为空");
        SysRole role = roleMapper.selectById(req.id());
        if (role == null) throw new BusinessException(ResultCode.NOT_FOUND, "角色不存在");

        if (StringUtils.hasText(req.code()) && !req.code().equals(role.getCode())) {
            requireCodeFree(req.code(), req.id());
        }
        if (req.name() != null) role.setName(req.name());
        if (req.code() != null) role.setCode(req.code());
        if (req.remark() != null) role.setRemark(req.remark());
        if (req.sort() != null) role.setSort(req.sort());
        if (req.status() != null) role.setStatus(req.status());
        roleMapper.updateById(role); // 载入实体带 version → 乐观锁生效
        log.info("修改角色: id={}", req.id());
    }

    @Override
    public void delete(Long id) {
        SysRole role = roleMapper.selectById(id);
        if (role == null) throw new BusinessException(ResultCode.NOT_FOUND, "角色不存在");
        roleMapper.deleteById(id); // 逻辑删除：@TableLogic → UPDATE deleted=1
        // role_menu/user_role 关联行保留（R36 申报，见类 javadoc）
        log.info("删除角色: id={}", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignMenus(Long roleId, List<Long> menuIds) {
        if (roleId == null) throw new BusinessException(ResultCode.VALIDATE_FAILED, "角色id不能为空");
        SysRole role = roleMapper.selectById(roleId);
        if (role == null) throw new BusinessException(ResultCode.NOT_FOUND, "角色不存在");

        // 第一步：全删该角色既有授权（wrapper 全删，非 byId——关联表无主键）
        roleMenuRelService.remove(Wrappers.<SysRoleMenu>lambdaQuery()
                .eq(SysRoleMenu::getRoleId, roleId));

        // 第二步：批写新授权（两列齐填；去重防组合主键冲突；null=清空语义则不写）
        if (menuIds != null && !menuIds.isEmpty()) {
            LinkedHashSet<Long> distinct = new LinkedHashSet<>(menuIds);
            List<SysRoleMenu> rows = new ArrayList<>(distinct.size());
            for (Long menuId : distinct) {
                if (menuId == null) {
                    throw new BusinessException(ResultCode.VALIDATE_FAILED, "menuIds 不能包含空值");
                }
                SysRoleMenu row = new SysRoleMenu();
                row.setRoleId(roleId);
                row.setMenuId(menuId);
                rows.add(row);
            }
            roleMenuRelService.saveBatch(rows);
        }
        log.info("角色授权菜单: roleId={}, menuIds={}", roleId, menuIds);
    }

    private void requireCodeFree(String code, Long excludeId) {
        long count = roleMapper.selectCount(Wrappers.<SysRole>lambdaQuery()
                .eq(SysRole::getCode, code)
                .ne(excludeId != null, SysRole::getId, excludeId));
        if (count > 0) throw new BusinessException(ResultCode.DATA_ALREADY_EXISTS, "角色编码已存在");
    }
}
