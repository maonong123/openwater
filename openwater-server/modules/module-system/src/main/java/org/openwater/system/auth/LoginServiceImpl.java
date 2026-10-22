package org.openwater.system.auth;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.mq.EventPublisher;
import org.openwater.security.JwtAuthenticationFilter;
import org.openwater.security.JwtUtil;
import org.openwater.system.auth.dto.LoginRequest;
import org.openwater.system.auth.dto.LoginResponse;
import org.openwater.system.entity.SysLoginLog;
import org.openwater.system.entity.SysUser;
import org.openwater.system.log.event.LoginLogEvent;
import org.openwater.system.mapper.SysLoginLogMapper;
import org.openwater.system.mapper.SysUserMapper;
import org.openwater.system.service.PermsLoader;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 登录/登出实现（port 自 water-supply-platform/water-service-user UserServiceImpl.login，
 * plan §Task 6 骨架仅作接口与依赖契约，登录行为细节以旧逻辑为准）。
 *
 * <p>旧逻辑保真口径（Task 6 控制者裁定 R17）：
 * <ul>
 *   <li>失败计数 key {@code openwater:auth:fail:{username}}（旧 water:login:fail: 平移前缀），
 *       阈值 5 次，锁定 15 分钟（旧值；骨架的 10 分钟/永久锁 persist() 非旧语义，弃用）；</li>
 *   <li>锁定检查=读计数与阈值比较（旧 getString→parseInt≥limit），无 persist：每次失败都把
 *       TTL 重置为 15 分钟（滑动窗口），停止尝试后自然解锁；</li>
 *   <li>用户不存在与密码错误统一文案「用户名或密码错误」（防用户名枚举），且不存在同样累计
 *       失败次数（防穷举）；</li>
 *   <li>登录成功清空失败计数。</li>
 *   <li>Step 0 M-1/M-2 补充：username 空白 → 400「用户名不能为空」（入口守卫，防
 *       login_log NOT NULL 挫 500）；fail 计数脏值 → 按 0 处理（parseCount 容错）；
 *       password 空白 → 400「密码不能为空」（D-S0-5，防 matches(null) IAE 绕行）。</li>
 * </ul>
 *
 * <p>plan 补充的旧逻辑没有的部分：停用校验（骨架 + 测试 case「停用拒」）、last_login_time
 * 回写、login_log 落库（{@link #record}：success 显式赋值——DDL NOT NULL 无默认）与
 * {@link LoginLogEvent} 事件发布（无监听器，预留扩展点）。登出黑名单 TTL 31 天为控制者
 * 裁定值（旧为 Sa-Token 注销无黑名单概念），key 前缀复用 {@link JwtAuthenticationFilter}
 * 常量，禁止字面量散落两处。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LoginServiceImpl implements LoginService {

    static final String FAIL_KEY = "openwater:auth:fail:";
    /** 旧 port：LOGIN_FAIL_LIMIT = 5 */
    static final int MAX_FAIL = 5;
    /** 旧 port：失败窗口/锁定时长 15 分钟（骨架 10 分钟以旧为准修正，R17） */
    static final Duration LOCK = Duration.ofMinutes(15);
    /** 旧 port 锁定文案 */
    static final String LOCKED_MESSAGE = "密码错误次数过多，账号已锁定15分钟";
    static final String BAD_CREDENTIALS_MESSAGE = "用户名或密码错误";
    /** 黑名单 TTL：token 有效期 30 天（JwtProperties）+1 天兜底（裁定 R16） */
    static final Duration TOKEN_TTL = Duration.ofDays(31);
    /**
     * P4-A1 自助改密新密码长度阈值：与 UserServiceImpl.MIN_PASSWORD_LENGTH(6) 同值
     * （长度策略一致，双处声明为包际隔离下的最小妥协）；ResultCode 口径按 P4-A1 spec 用
     * VALIDATE_FAILED(400)——管理员重置 resetPassword 用 FAILED 属另一口径，不混用。
     */
    static final int MIN_NEW_PASSWORD_LENGTH = 6;

    private final SysUserMapper userMapper;
    private final SysLoginLogMapper loginLogMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final StringRedisTemplate redis;
    private final EventPublisher events;
    private final PermsLoader permsLoader;

    @Override
    public LoginResponse login(LoginRequest req, String ip) {
        // M-1（Task 15 登记）修复：null/空串 username 放行会在 login_log.username NOT NULL
        // 上挫出 500、绕开统一文案——入口即拒，VALIDATE_FAILED(400)（D-S0-3：服务端防护
        // 等价于 Task 15 建议的 @NotBlank+@Valid，且免引校验依赖）。
        String username = req.username();
        if (!StringUtils.hasText(username)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "用户名不能为空");
        }
        // M-Q3/D-S0-5：password null/空串同理入口拒——否则 matches(null) 抛
        // IllegalArgumentException("rawPassword cannot be null")（Spring Security 实测语义），
        // 出口为 400 兜底文案而非业务语义；显式 400 让出口可读且与 M-1 对称。
        if (!StringUtils.hasText(req.password())) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "密码不能为空");
        }
        String failKey = FAIL_KEY + username;
        // 旧 port：锁定检查（15 分钟内连续失败到阈值即拒，计数窗口滑动重置）。
        // M-2 修复：计数 key 被外部污染为非数字时按 0 处理（parseCount 容错），不被 NFE 拖成 500。
        String failCount = redis.opsForValue().get(failKey);
        if (parseCount(failCount) >= MAX_FAIL) {
            record(username, ip, false, LOCKED_MESSAGE);
            throw new BusinessException(ResultCode.TOO_MANY_REQUESTS, LOCKED_MESSAGE);
        }

        // 查用户（wrapper 走 @TableLogic 自动注入 deleted=0；R14：不用 selectByUsername）
        SysUser user = userMapper.selectOne(
                Wrappers.<SysUser>lambdaQuery()
                        .eq(SysUser::getUsername, username));
        // 不存在与密码错误统一文案且统一计数（旧 port 防枚举/防穷举语义）
        if (user == null || !passwordEncoder.matches(req.password(), user.getPassword())) {
            recordFail(failKey);
            record(username, ip, false, BAD_CREDENTIALS_MESSAGE);
            throw new BusinessException(ResultCode.FAILED, BAD_CREDENTIALS_MESSAGE);
        }
        // 停用校验（旧登录未做；plan 骨架 + 测试 case 停用拒；停用≠删除，Task 4 交互口径）
        if (user.getStatus() == null || user.getStatus() != 1) {
            record(username, ip, false, "账号停用");
            throw new BusinessException("账号已停用");
        }

        // 登录成功：清空失败计数（旧 port），签启用角色 claim 的 JWT
        redis.delete(failKey);
        List<String> roles = permsLoader.roleCodesOf(user.getId());
        String token = jwtUtil.sign(user.getId(), user.getUsername(), roles);

        user.setLastLoginTime(LocalDateTime.now());
        userMapper.updateById(user);

        record(user.getId(), username, ip, true, "登录成功");
        return new LoginResponse(user.getId(), user.getUsername(), token);
    }

    @Override
    public void logout(String rawToken) {
        // 黑名单写入（裁定 R16）：key 复用 filter 常量；token 寿命 30 天 ≤ 31 天黑名单，
        // 重复登出不需 hasKey 防抖，直接重写即可（语义等价且少一次 Redis 往返）。
        redis.opsForValue().set(JwtAuthenticationFilter.BLACKLIST_PREFIX + rawToken, "1", TOKEN_TTL);
        log.info("token 已加入登出黑名单（不打印 token 内容）");
    }

    /**
     * P4-A1 自助改密（Phase ④ Task 1）：plan §Task 1 骨架 + 盘面对齐。
     *
     * <ul>
     *   <li>oldPassword 空白先于 matches 兜底拒（web 层 @NotBlank+@Valid 已拦，此为
     *       服务级防线——D-S0-5 同款，防 matches(null) IAE 拖 500），文案并入「旧密码不正确」；</li>
     *   <li>新密码长度阈值 6 与 UserServiceImpl.MIN_PASSWORD_LENGTH 同值（管理员重置旧策略
     *       平移 R35 的自助面对齐）；</li>
     *   <li>更新只携 id+encode(newPassword)（resetPassword 同款）：MyBatis-Plus updateById
     *       null 字段不覆写，last_login_time 等既有值不受扰。</li>
     * </ul>
     */
    @Override
    public void changePassword(Long userId, String oldPassword, String newPassword) {
        SysUser user = userMapper.selectById(userId);
        if (!StringUtils.hasText(oldPassword) || user == null
                || !passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "旧密码不正确");
        }
        if (newPassword == null || newPassword.isBlank() || newPassword.length() < MIN_NEW_PASSWORD_LENGTH) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "新密码长度不能少于 6 位");
        }
        SysUser update = new SysUser();
        update.setId(userId);
        update.setPassword(passwordEncoder.encode(newPassword));
        userMapper.updateById(update);
    }

    /**
     * 旧 port recordFail：累计失败次数并把 TTL 重置为锁窗（15 分钟滑动窗口，无永久锁）。
     */
    private void recordFail(String failKey) {
        redis.opsForValue().increment(failKey);
        redis.expire(failKey, LOCK);
    }

    /** M-2 容错（Task 15 登记）：fail 计数 key 被污染为非数字时按 0 处理，防 NFE 拖 500。 */
    private static int parseCount(String raw) {
        if (raw == null || raw.isBlank()) return 0;
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * 登录日志（骨架 record() 契约）：success 显式赋值（DDL NOT NULL 无默认）；失败路径
     * userId 为 null（DDL 允许），成功路径带上 userId（旧 port 无 login_log，按实体 javadoc
     * 「登录失败时可能不存在」的语义回填）；随后发布登录事件（无监听器，预留扩展点）。
     */
    private void record(String username, String ip, boolean ok, String message) {
        record(null, username, ip, ok, message);
    }

    private void record(Long userId, String username, String ip, boolean ok, String message) {
        SysLoginLog entry = new SysLoginLog();
        entry.setUserId(userId);
        entry.setUsername(username);
        entry.setIp(ip);
        entry.setSuccess(ok ? 1 : 0);
        entry.setMessage(message);
        loginLogMapper.insert(entry);
        events.publish(new LoginLogEvent(username, ip, ok, message));
    }
}
