package com.water.supply.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.water.supply.annotation.SysLog;
import com.water.supply.entity.SysRole;
import com.water.supply.entity.SysUser;
import com.water.supply.entity.SysUserRole;
import com.water.supply.exception.BusinessException;
import com.water.supply.mapper.SysRoleMapper;
import com.water.supply.mapper.SysUserMapper;
import com.water.supply.mapper.SysUserRoleMapper;
import com.water.supply.result.Result;
import com.water.supply.result.ResultCode;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 用户管理（管理员）接口。
 * 全部接口要求超级管理员角色（从 Sa-Token 会话鉴权，roleKey=admin）。
 */
@Slf4j
@RestController
@RequestMapping("/user/admin")
@RequiredArgsConstructor
public class SysUserAdminController {

    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;
    private final BCryptPasswordEncoder passwordEncoder;

    /** 会话鉴权：当前登录用户必须是超级管理员（roleKey=admin），否则 403 */
    private void requireAdmin() {
        Long userId = StpUtil.getLoginIdAsLong();
        List<String> roleKeys = userRoleMapper.selectList(
                        new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, userId)).stream()
                .map(ur -> roleMapper.selectById(ur.getRoleId()))
                .filter(r -> r != null && r.getStatus() != null && r.getStatus() == 1)
                .map(SysRole::getRoleKey)
                .toList();
        if (!roleKeys.contains("admin")) {
            log.warn("[权限] 非管理员尝试访问用户管理接口: userId={}", userId);
            throw new BusinessException(ResultCode.FORBIDDEN, "仅超级管理员可执行用户管理操作");
        }
    }

    @SysLog(module = "用户管理", operation = "查询用户")
    @Operation(summary = "分页查询用户")
    @GetMapping("/page")
    public Result<Page<SysUser>> page(@RequestParam(name = "current", defaultValue = "1") long current,
                                      @RequestParam(name = "size", defaultValue = "10") long size,
                                      @RequestParam(name = "username", required = false) String username) {
        requireAdmin();
        Page<SysUser> page = userMapper.selectPage(new Page<>(current, size),
                new LambdaQueryWrapper<SysUser>()
                        .like(StringUtils.hasText(username), SysUser::getUsername, username)
                        .orderByDesc(SysUser::getCreateTime));
        // 清空密码后返回
        page.getRecords().forEach(u -> u.setPassword(null));
        return Result.success(page);
    }

    @SysLog(module = "用户管理", operation = "新增用户")
    @Operation(summary = "新增用户")
    @PostMapping("/save")
    public Result<Boolean> save(@RequestBody SysUser user) {
        requireAdmin();
        if (!StringUtils.hasText(user.getUsername())) {
            throw new BusinessException(ResultCode.FAILED, "用户名不能为空");
        }
        if (!StringUtils.hasText(user.getPassword())) {
            throw new BusinessException(ResultCode.FAILED, "密码不能为空");
        }
        long count = userMapper.selectCount(
                new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getUsername, user.getUsername())
                        .eq(SysUser::getDeleted, 0));
        if (count > 0) {
            throw new BusinessException(ResultCode.FAILED, "用户名已存在");
        }
        user.setId(null);
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        if (user.getStatus() == null) {
            user.setStatus(1);
        }
        userMapper.insert(user);
        log.info("管理员新增用户: {}", user.getUsername());
        return Result.success(true);
    }

    @SysLog(module = "用户管理", operation = "重置密码")
    @Operation(summary = "重置密码为 123456")
    @PostMapping("/reset-password/{id}")
    public Result<Boolean> resetPassword(@PathVariable("id") Long id) {
        requireAdmin();
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        }
        SysUser update = new SysUser();
        update.setId(id);
        update.setPassword(passwordEncoder.encode("123456"));
        userMapper.updateById(update);
        log.info("管理员重置用户密码: id={}", id);
        return Result.success(true);
    }

    @SysLog(module = "用户管理", operation = "修改用户状态")
    @Operation(summary = "停用/启用用户")
    @PostMapping("/status/{id}/{status}")
    public Result<Boolean> changeStatus(@PathVariable("id") Long id,
                                        @PathVariable("status") Integer status) {
        requireAdmin();
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException(ResultCode.FAILED, "状态仅支持 0(停用)/1(启用)");
        }
        // 不允许停用自己
        if (status == 0 && StpUtil.getLoginIdAsLong() == id) {
            throw new BusinessException(ResultCode.FAILED, "不能停用自己");
        }
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        }
        SysUser update = new SysUser();
        update.setId(id);
        update.setStatus(status);
        userMapper.updateById(update);
        log.info("管理员修改用户状态: id={}, status={}", id, status);
        return Result.success(true);
    }
}
