package com.water.supply.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.water.supply.dto.*;
import com.water.supply.entity.SysRole;
import com.water.supply.entity.SysUser;
import com.water.supply.entity.SysUserRole;
import com.water.supply.exception.BusinessException;
import com.water.supply.mapper.SysRoleMapper;
import com.water.supply.mapper.SysUserMapper;
import com.water.supply.mapper.SysUserRoleMapper;
import com.water.supply.result.ResultCode;
import com.water.supply.service.UserService;
import com.water.supply.config.JwtConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;
    private final BCryptPasswordEncoder passwordEncoder;
    private final JwtConfig jwtConfig;
    private final StringRedisTemplate redisTemplate;

    private static final String TOKEN_PREFIX = "water:token:";
    private static final long TOKEN_EXPIRE_DAYS = 30;
    private static final long TOKEN_RENEW_HOURS = 2;
    private static final String LOGIN_FAIL_PREFIX = "water:login:fail:";
    private static final int LOGIN_FAIL_LIMIT = 5;

    @Override
    public String login(LoginRequest request) {
        String username = request.getUsername();
        String failKey = LOGIN_FAIL_PREFIX + username;
        // 锁定检查：15分钟内连续失败5次及以上，锁定
        String failCount = redisTemplate.opsForValue().get(failKey);
        if (failCount != null && Integer.parseInt(failCount) >= LOGIN_FAIL_LIMIT) {
            throw new BusinessException(ResultCode.TOO_MANY_REQUESTS, "密码错误次数过多，账号已锁定15分钟");
        }
        SysUser user = userMapper.selectOne(
                new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getUsername, request.getUsername())
                        .eq(SysUser::getDeleted, 0)
        );
        // 用户不存在与密码错误统一文案，防用户名枚举；不存在同样累计失败次数，防穷举
        if (user == null) {
            recordFail(failKey);
            throw new BusinessException(ResultCode.FAILED, "用户名或密码错误");
        }
        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            recordFail(failKey);
            throw new BusinessException(ResultCode.FAILED, "用户名或密码错误");
        }
        // Sa-Token 登录
        Long userId = user.getId();
        StpUtil.login(userId);
        // 取当前用户角色列表（活跃角色），随 token 写入 roleKey/roleKeys claim
        List<Long> roleIds = userRoleMapper.selectList(
                        new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, userId)).stream()
                .map(SysUserRole::getRoleId)
                .collect(Collectors.toList());
        java.util.Map<Long, SysRole> roleMap = roleIds.isEmpty() ? java.util.Collections.emptyMap()
                : roleMapper.selectBatchIds(roleIds).stream()
                        .collect(Collectors.toMap(SysRole::getId, r -> r, (a, b) -> a));
        List<String> roleKeys = roleIds.stream()
                .map(roleMap::get)
                .filter(r -> r != null && r.getStatus() != null && r.getStatus() == 1)
                .map(SysRole::getRoleKey)
                .collect(Collectors.toList());
        String primaryRoleKey = roleKeys.isEmpty() ? null : roleKeys.get(0);
        String token = jwtConfig.sign(userId, user.getUsername(), primaryRoleKey, roleKeys);
        // Token 存 Redis，30天过期，2小时续签
        redisTemplate.opsForValue().set(
                TOKEN_PREFIX + userId, token,
                TOKEN_EXPIRE_DAYS, TimeUnit.DAYS
        );
        // 登录成功清空失败计数
        redisTemplate.delete(failKey);
        log.info("用户登录成功: {}", user.getUsername());
        return token;
    }

    private void recordFail(String key) {
        Long count = redisTemplate.opsForValue().increment(key);
        redisTemplate.expire(key, Duration.ofMinutes(15));
        log.warn("登录失败: key={}, 第 {} 次", key, count);
    }

    @Override
    public void register(RegisterRequest request) {
        long count = userMapper.selectCount(
                new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getUsername, request.getUsername())
                        .eq(SysUser::getDeleted, 0)
        );
        if (count > 0) {
            throw new BusinessException(ResultCode.DATA_ALREADY_EXISTS, "用户名已存在");
        }
        SysUser user = new SysUser();
        user.setUsername(request.getUsername());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setNickname(request.getNickname());
        user.setPhone(request.getPhone());
        user.setCompanyCode(request.getCompanyCode());
        user.setStatus(1);
        userMapper.insert(user);
        log.info("用户注册成功: {}", user.getUsername());
    }

    @Override
    public UserVO getCurrentUser() {
        Long userId = StpUtil.getLoginIdAsLong();
        SysUser user = userMapper.selectById(userId);
        // 角色键（多角色取第一个），供前端权限展示与按钮控制
        List<Long> roleIds = userRoleMapper.selectList(
                        new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, userId)).stream()
                .map(SysUserRole::getRoleId)
                .collect(Collectors.toList());
        java.util.Map<Long, SysRole> roleMap = roleIds.isEmpty() ? java.util.Collections.emptyMap()
                : roleMapper.selectBatchIds(roleIds).stream()
                        .collect(Collectors.toMap(SysRole::getId, r -> r, (a, b) -> a));
        String roleKey = roleIds.stream()
                .map(roleMap::get)
                .filter(r -> r != null && r.getStatus() != null && r.getStatus() == 1)
                .map(SysRole::getRoleKey)
                .findFirst().orElse("");
        return UserVO.builder()
                .userId(userId)
                .username(user.getUsername())
                .nickname(user.getNickname())
                .phone(user.getPhone())
                .email(user.getEmail())
                .companyCode(user.getCompanyCode())
                .status(user.getStatus())
                .createTime(user.getCreateTime())
                .roleKey(roleKey)
                .build();
    }

    @Override
    public void logout() {
        Long userId = StpUtil.getLoginIdAsLong();
        StpUtil.logout();
        redisTemplate.delete(TOKEN_PREFIX + userId);
        log.info("用户登出: {}", userId);
    }

    @Override
    public void changePassword(ChangePasswordDTO dto) {
        Long userId = StpUtil.getLoginIdAsLong();
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        }
        if (!passwordEncoder.matches(dto.getOldPassword(), user.getPassword())) {
            throw new BusinessException(ResultCode.FAILED, "原密码错误");
        }
        if (dto.getNewPassword() == null || dto.getNewPassword().length() < 6) {
            throw new BusinessException(ResultCode.FAILED, "新密码长度不能少于6位");
        }
        SysUser update = new SysUser();
        update.setId(userId);
        update.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        userMapper.updateById(update);
        log.info("用户修改密码成功: {}", user.getUsername());
    }

    @Override
    public com.water.supply.dto.UserVO updateProfile(com.water.supply.dto.UpdateProfileDTO dto) {
        Long userId = StpUtil.getLoginIdAsLong();
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        }
        // 字段 trim：空串统一当作未填写（传 null）
        String nickname = dto.getNickname() == null ? null : dto.getNickname().trim();
        String phone = dto.getPhone() == null ? null : dto.getPhone().trim();
        String email = dto.getEmail() == null ? null : dto.getEmail().trim();
        if (nickname != null && nickname.isEmpty()) nickname = null;
        if (phone != null && phone.isEmpty()) phone = null;
        if (email != null && email.isEmpty()) email = null;

        if (nickname == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "昵称不能为空");
        }
        if (phone != null && !phone.matches("^1\\d{10}$")) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "手机号格式不正确");
        }
        if (email != null && !email.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "邮箱格式不正确");
        }

        SysUser update = new SysUser();
        update.setId(userId);
        update.setNickname(nickname);
        update.setPhone(phone);
        update.setEmail(email);
        userMapper.updateById(update);
        log.info("用户修改个人信息: {}", user.getUsername());
        return getCurrentUser();
    }
}
