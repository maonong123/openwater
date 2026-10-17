package org.openwater.system.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.ResultCode;
import org.openwater.system.dto.UserSaveRequest;
import org.openwater.system.dto.UserUpdateRequest;
import org.openwater.system.entity.SysDept;
import org.openwater.system.entity.SysUser;
import org.openwater.system.mapper.SysDeptMapper;
import org.openwater.system.mapper.SysUserMapper;
import org.openwater.system.service.UserService;
import org.openwater.system.vo.UserVO;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 用户管理实现（port 自旧 SysUserAdminController.save/changeStatus/reset-password +
 * UserServiceImpl 校验文案；plan §Task 7 端点规范重排为 page/create/update/delete/reset）。
 *
 * <p>port 与申报口径：
 * <ul>
 *   <li>分页 outlet 统一 PageResult（R28；旧为 MP Page 直出）；</li>
 *   <li>R29：任何出口 VO 无 password 字段（先查实体再转 VO；旧 page 的实体置 null 改法
 *       不保留——实体序列化面一次不引入）；</li>
 *   <li>R36：delete 为逻辑删除（deleteById→@TableLogic 自动 UPDATE deleted=1），
 *       <b>user_role 关联行保留</b>（申报：旧 port 无用户删除语义可循；关联表无 deleted
 *       列，PermsLoader 的 r.deleted=0/r.status=1 JOIN 已把软删用户或停用角色滤出，
 *       保留关联行不造成权限泄漏；username 唯一索引占位也不可复用，无据脏风险）；</li>
 *   <li>「不能停用自己」按旧 changeStatus 平移到 update(status=0) 与 delete 两个面
 *       （申报 new-open：旧删除端点不存在，先见 Kimi 平移保护语义）；</li>
 *   <li>R35：重置密码接 newPassword（旧管理员流程是固定值重置无 oldPassword；
 *       ≥6 位长度 = 旧自改密码最小长度策略平移），BCrypt 编码后 updateById；</li>
 *   <li>乐观锁分口径：update = <b>先 selectById 载实体（带 version）</b>再 updateById
 *       （乐观锁生效；wrapper-only update 不带锁，starter-data 事实源）；reset =
 *       存在性 selectById + fresh-entity updateById（无 version，旧 port 惯用法
 *       last-write-wins，无锁）；</li>
 *   <li>create 不携带 roleIds（旧 port 无此入参，R30 沿旧语义申报）。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private static final int MIN_PASSWORD_LENGTH = 6;

    private final SysUserMapper userMapper;
    private final SysDeptMapper deptMapper;
    private final PasswordEncoder passwordEncoder;

    @Override
    public PageResult<UserVO> page(long current, long size, String username) {
        Page<SysUser> p = userMapper.selectPage(new Page<>(current, size),
                Wrappers.<SysUser>lambdaQuery()
                        .like(StringUtils.hasText(username), SysUser::getUsername, username)
                        .orderByDesc(SysUser::getCreateTime));
        List<UserVO> records = p.getRecords().stream().map(UserServiceImpl::toVo).toList();
        return PageResult.of(p.getTotal(), p.getCurrent(), p.getSize(), records);
    }

    /** 实体→出口 VO（无 password，R29）。 */
    private static UserVO toVo(SysUser u) {
        return new UserVO(u.getId(), u.getDeptId(), u.getUsername(), u.getNickname(),
                u.getMobile(), u.getEmail(), u.getStatus(), u.getCreateTime());
    }

    @Override
    public void create(UserSaveRequest req) {
        if (req.deptId() == null) throw new BusinessException(ResultCode.VALIDATE_FAILED, "部门不能为空");
        if (!StringUtils.hasText(req.username())) throw new BusinessException(ResultCode.VALIDATE_FAILED, "用户名不能为空");
        if (!StringUtils.hasText(req.password())) throw new BusinessException(ResultCode.VALIDATE_FAILED, "密码不能为空");
        if (!StringUtils.hasText(req.nickname())) throw new BusinessException(ResultCode.VALIDATE_FAILED, "昵称不能为空");
        requireDeptAlive(req.deptId());
        long count = userMapper.selectCount(
                Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, req.username()));
        if (count > 0) {
            // 旧 register 同文案；admin save 旧用 FAILED，统一 409 更贴语义（申报点）
            throw new BusinessException(ResultCode.DATA_ALREADY_EXISTS, "用户名已存在");
        }

        SysUser user = new SysUser();
        user.setDeptId(req.deptId());
        user.setUsername(req.username());
        user.setPassword(passwordEncoder.encode(req.password()));
        user.setNickname(req.nickname());
        user.setMobile(req.mobile());
        user.setEmail(req.email());
        user.setStatus(req.status() == null ? 1 : req.status());
        userMapper.insert(user);
        log.info("管理员新增用户: {}", user.getUsername());
    }

    @Override
    public void update(UserUpdateRequest req, Long currentUserId) {
        if (req.id() == null) throw new BusinessException(ResultCode.VALIDATE_FAILED, "用户id不能为空");
        // 先查载（存在性 + version 乐观锁前提）
        SysUser user = userMapper.selectById(req.id());
        if (user == null) throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");

        if (req.status() != null && req.status() == 0 && req.id().equals(currentUserId)) {
            // 旧 changeStatus「不能停用自己」平移（申报点）
            throw new BusinessException(ResultCode.FAILED, "不能停用自己");
        }
        if (StringUtils.hasText(req.username()) && !req.username().equals(user.getUsername())) {
            long count = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                    .eq(SysUser::getUsername, req.username())
                    .ne(SysUser::getId, req.id()));
            if (count > 0) throw new BusinessException(ResultCode.DATA_ALREADY_EXISTS, "用户名已存在");
        }
        requireDeptAliveIfChanged(req.deptId(), user.getDeptId());

        // partial patch：null=保持原值
        if (req.deptId() != null) user.setDeptId(req.deptId());
        if (StringUtils.hasText(req.username())) user.setUsername(req.username());
        if (req.nickname() != null) user.setNickname(req.nickname());
        if (req.mobile() != null) user.setMobile(req.mobile());
        if (req.email() != null) user.setEmail(req.email());
        if (req.status() != null) user.setStatus(req.status());
        userMapper.updateById(user); // 载入实体带 version → 乐观锁生效
        log.info("管理员修改用户: id={}", req.id());
    }

    @Override
    public void delete(Long id, Long currentUserId) {
        if (id == null) throw new BusinessException(ResultCode.VALIDATE_FAILED, "用户id不能为空");
        if (id.equals(currentUserId)) {
            // 「不能停用自己」保护语义的删除面平移（申报 new-open）
            throw new BusinessException(ResultCode.FAILED, "不能删除自己");
        }
        SysUser user = userMapper.selectById(id);
        if (user == null) throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");

        userMapper.deleteById(id); // 逻辑删除：@TableLogic → UPDATE deleted=1
        // user_role 关联行保留（R36 申报，见类 javadoc）；PermsLoader JOIN 口径已防泄漏
        log.info("管理员删除用户: id={}", id);
    }

    @Override
    public void resetPassword(Long id, String newPassword) {
        if (!StringUtils.hasText(newPassword)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "新密码不能为空");
        }
        if (newPassword.length() < MIN_PASSWORD_LENGTH) {
            // 旧自改密码长度策略平移（R35 申报）
            throw new BusinessException(ResultCode.FAILED, "新密码长度不能少于6位");
        }
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        }
        SysUser update = new SysUser();
        update.setId(id);
        update.setPassword(passwordEncoder.encode(newPassword));
        userMapper.updateById(update);
        log.info("管理员重置用户密码: id={}", id);
    }

    /** 部门存在性（DDL 无外键，软校验；selectById 走 @TableLogic 自动滤删）。 */
    private void requireDeptAlive(Long deptId) {
        SysDept dept = deptMapper.selectById(deptId);
        if (dept == null) throw new BusinessException(ResultCode.VALIDATE_FAILED, "部门不存在");
    }

    private void requireDeptAliveIfChanged(Long deptId, Long currentDeptId) {
        if (deptId != null && !deptId.equals(currentDeptId)) {
            requireDeptAlive(deptId);
        }
    }
}
