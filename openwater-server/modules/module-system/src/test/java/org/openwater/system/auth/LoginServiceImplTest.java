package org.openwater.system.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.mq.EventPublisher;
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
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 登录/防暴破单测（plan §Task 6 三 case：错密 5 次→第 6 锁定 / 成功→token 含 roles / 停用拒；
 * 授权补充 case：锁定命中 record 行为、成功清理 fail key 与 login_log 回填 userId）。
 *
 * <p>全 Mockito：userMapper/loginLogMapper/PasswordEncoder/JwtUtil/StringRedisTemplate+
 * ValueOperations/EventPublisher/PermsLoader 均 mock，禁接真 Redis/DB（R23）。
 */
@ExtendWith(MockitoExtension.class)
class LoginServiceImplTest {

    private static final String USERNAME = "admin01";
    private static final String FAIL_KEY = LoginServiceImpl.FAIL_KEY + USERNAME;

    @Mock
    private SysUserMapper userMapper;
    @Mock
    private SysLoginLogMapper loginLogMapper;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtUtil jwtUtil;
    @Mock
    private StringRedisTemplate redis;
    @Mock
    private ValueOperations<String, String> valueOps;
    @Mock
    private EventPublisher events;
    @Mock
    private PermsLoader permsLoader;

    @Captor
    private ArgumentCaptor<SysLoginLog> logCaptor;
    @Captor
    private ArgumentCaptor<SysUser> userCaptor;
    @Captor
    private ArgumentCaptor<List<String>> rolesCaptor;

    private LoginServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new LoginServiceImpl(userMapper, loginLogMapper, passwordEncoder, jwtUtil,
                redis, events, permsLoader);
        lenient().when(redis.opsForValue()).thenReturn(valueOps);
    }

    private static LoginRequest req(String password) {
        return new LoginRequest(USERNAME, password);
    }

    private SysUser enabledUser() {
        SysUser user = new SysUser();
        user.setId(100L);
        user.setUsername(USERNAME);
        user.setPassword("{bcrypt}hash");
        user.setStatus(1);
        return user;
    }

    /** plan case 1：错误密码连续失败 5 次（累到 5）后，第 6 次登录抛锁定（旧文案，15 分钟窗口）。 */
    @Test
    @DisplayName("错误密码 5 次累计 -> 第 6 次登录抛锁定(429)，前 5 次统一防枚举文案")
    void sixthFailureOverThresholdLocksAccount() {
        AtomicInteger failCounter = new AtomicInteger();
        when(valueOps.get(FAIL_KEY)).thenAnswer(inv -> failCounter.get() >= 5 ? "5" : null);
        when(valueOps.increment(FAIL_KEY)).thenAnswer(inv -> (long) failCounter.incrementAndGet());
        when(userMapper.selectOne(any())).thenReturn(null);

        for (int i = 0; i < 5; i++) {
            final String attemptPassword = "bad-pass-" + i;
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> service.login(req(attemptPassword), "10.0.0.1"));
            assertEquals(LoginServiceImpl.BAD_CREDENTIALS_MESSAGE, ex.getMessage());
        }
        BusinessException locked = assertThrows(BusinessException.class,
                () -> service.login(req("whatever"), "10.0.0.1"));
        assertEquals(LoginServiceImpl.LOCKED_MESSAGE, locked.getMessage());
        // 旧 port 锁定语义：TOO_MANY_REQUESTS(429)
        assertEquals(ResultCode.TOO_MANY_REQUESTS.getCode(), locked.getCode());

        // 每次 attempt 一条 login_log + 一个事件：5 条失败 + 1 条锁定
        verify(loginLogMapper, times(6)).insert(logCaptor.capture());
        List<SysLoginLog> captured = logCaptor.getAllValues();
        for (int i = 0; i < 5; i++) {
            assertEquals(0, captured.get(i).getSuccess());
            assertEquals(LoginServiceImpl.BAD_CREDENTIALS_MESSAGE, captured.get(i).getMessage());
        }
        assertEquals(0, captured.get(5).getSuccess());
        assertEquals(LoginServiceImpl.LOCKED_MESSAGE, captured.get(5).getMessage());

        verify(events, times(6)).publish(any(LoginLogEvent.class));
        // 锁定后不再做任何密码比对/签发
        verify(passwordEncoder, never()).matches(anyString(), anyString());
        verify(jwtUtil, never()).sign(any(), anyString(), anyList());
    }

    /** plan case 2：成功登录 → token（sign 调用携带启用角色 claims，且响应回传原 token）。 */
    @Test
    @DisplayName("成功登录 -> sign(userId,username,roles=[admin,operator])，accessToken 回传")
    void successfulLoginIssuesTokenWithRoles() {
        when(valueOps.get(FAIL_KEY)).thenReturn(null);
        when(userMapper.selectOne(any())).thenReturn(enabledUser());
        when(passwordEncoder.matches("Secret@1", "{bcrypt}hash")).thenReturn(true);
        when(permsLoader.roleCodesOf(100L)).thenReturn(List.of("admin", "operator"));
        when(jwtUtil.sign(eq(100L), eq(USERNAME), anyList())).thenReturn("jwt-token-abc");

        LoginResponse resp = service.login(req("Secret@1"), "192.168.1.7");

        assertEquals("jwt-token-abc", resp.accessToken());
        assertEquals(100L, resp.userId());
        assertEquals(USERNAME, resp.username());

        // token 含 roles：sign 第三参即角色编码列表（写入 JWT claims 的原料）
        verify(jwtUtil).sign(eq(100L), eq(USERNAME), rolesCaptor.capture());
        assertEquals(List.of("admin", "operator"), rolesCaptor.getValue());
    }

    /** plan case 3：停用账号拒（停用≠删除，拒绝且不签发、不回写）。 */
    @Test
    @DisplayName("停用账号(正确密码) -> 「账号已停用」且 login_log success=0，不签发 token")
    void disabledAccountRejected() {
        SysUser disabled = enabledUser();
        disabled.setStatus(0);
        when(valueOps.get(FAIL_KEY)).thenReturn(null);
        when(userMapper.selectOne(any())).thenReturn(disabled);
        when(passwordEncoder.matches("Secret@1", "{bcrypt}hash")).thenReturn(true);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.login(req("Secret@1"), "10.0.0.9"));
        assertEquals("账号已停用", ex.getMessage());

        verify(loginLogMapper).insert(logCaptor.capture());
        assertEquals(0, logCaptor.getValue().getSuccess());
        assertEquals("账号停用", logCaptor.getValue().getMessage());
        verify(jwtUtil, never()).sign(any(), anyString(), anyList());
        verify(userMapper, never()).updateById(any(SysUser.class));
        // 停用路径不算登录成功，失败计数不清（status 校验在 delete 之前）
        verify(redis, never()).delete(FAIL_KEY);
    }

    /** 授权补充 case 4：锁定命中 login_log 照记 success=0 且 message=锁定，且停止查库。 */
    @Test
    @DisplayName("锁定命中 -> record 写入「已锁定」行，绝不查 user 表，异常码 429")
    void lockedHitLogsRowWithoutUserLookup() {
        when(valueOps.get(FAIL_KEY)).thenReturn("5");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.login(req("anything"), "10.0.0.3"));
        assertEquals(LoginServiceImpl.LOCKED_MESSAGE, ex.getMessage());
        assertEquals(ResultCode.TOO_MANY_REQUESTS.getCode(), ex.getCode());

        verify(loginLogMapper).insert(logCaptor.capture());
        assertEquals(0, logCaptor.getValue().getSuccess());
        assertEquals(LoginServiceImpl.LOCKED_MESSAGE, logCaptor.getValue().getMessage());
        verify(events).publish(any(LoginLogEvent.class));

        verify(userMapper, never()).selectOne(any());
    }

    /** 授权补充 case 5：成功登录清空失败计数 key，login_log success=1 且带 userId、回写 last_login_time。 */
    @Test
    @DisplayName("成功登录 -> fail key 清空, login_log success=1 + userId=100, last_login_time 回写")
    void successfulLoginClearsFailKeyAndLogsUserId() {
        when(valueOps.get(FAIL_KEY)).thenReturn(null);
        when(userMapper.selectOne(any())).thenReturn(enabledUser());
        when(passwordEncoder.matches("Secret@1", "{bcrypt}hash")).thenReturn(true);
        when(permsLoader.roleCodesOf(100L)).thenReturn(List.of("viewer"));
        when(jwtUtil.sign(any(), anyString(), anyList())).thenReturn("jwt-token");

        service.login(req("Secret@1"), "172.16.0.3");

        // 成功即清空失败计数（旧 port 语义）
        verify(redis).delete(FAIL_KEY);

        // login_log：success 显式 1，成功路径回填 userId（R18；失败路径 user_id 可空为 null）
        verify(loginLogMapper).insert(logCaptor.capture());
        SysLoginLog entry = logCaptor.getValue();
        assertEquals(1, entry.getSuccess());
        assertEquals(100L, entry.getUserId());
        assertEquals("登录成功", entry.getMessage());
        assertEquals(USERNAME, entry.getUsername());
        assertEquals("172.16.0.3", entry.getIp());

        // last_login_time 回写（plan：登录成功写 last_login_time）
        verify(userMapper).updateById(userCaptor.capture());
        assertNotNull(userCaptor.getValue().getLastLoginTime());
    }

    /** Task 15 M-1：空 username 不再绕开统一文案炸 500（login_log.username NOT NULL）。 */
    @Test
    @DisplayName("username 为 null/空串/空白 -> 400「用户名不能为空」，不查库不落登录日志")
    void blankUsernameRejectedBeforeAnything() {
        for (String bad : new String[]{null, "", "  "}) {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> service.login(new LoginRequest(bad, "x"), "10.0.0.6"));
            assertEquals("用户名不能为空", ex.getMessage());
            // D-S0-3：入口防护返回 VALIDATE_FAILED(400)（GlobalExceptionHandler 映射 HTTP 400）
            assertEquals(ResultCode.VALIDATE_FAILED.getCode(), ex.getCode());
        }
        verify(userMapper, never()).selectOne(any());
        verify(loginLogMapper, never()).insert(any(SysLoginLog.class));
        verify(redis, never()).delete(anyString());
    }

    /** Task 15 M-2：fail 计数脏值原 parseInt 直接 NFE 拖 500；容错按 0 处理。 */
    @Test
    @DisplayName("fail 计数脏值(非数字) -> 按 0 继续正常登录判定，成功后照旧清 key，不抛 NFE")
    void corruptedFailCounterTreatedAsZero() {
        when(valueOps.get(FAIL_KEY)).thenReturn("not-a-number");
        when(userMapper.selectOne(any())).thenReturn(enabledUser());
        when(passwordEncoder.matches("Secret@1", "{bcrypt}hash")).thenReturn(true);
        when(permsLoader.roleCodesOf(100L)).thenReturn(List.of("operator"));
        when(jwtUtil.sign(any(), anyString(), anyList())).thenReturn("tk");

        LoginResponse resp = service.login(req("Secret@1"), "10.0.0.5");

        assertEquals("tk", resp.accessToken());
        verify(redis).delete(FAIL_KEY);
    }

    /** Task 15 M-5：真用户错密分支此前无单测 + 滑窗 expire 无断言。 */
    @Test
    @DisplayName("真用户 + 错密 -> 统一文案 + increment 计数 + expire 重置 15min 滑窗")
    void realUserWrongPasswordCountsAndResetsSlidingWindow() {
        when(valueOps.get(FAIL_KEY)).thenReturn("2");
        when(userMapper.selectOne(any())).thenReturn(enabledUser());
        when(passwordEncoder.matches("wrong-pass", "{bcrypt}hash")).thenReturn(false);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.login(req("wrong-pass"), "10.0.0.4"));

        assertEquals(LoginServiceImpl.BAD_CREDENTIALS_MESSAGE, ex.getMessage());
        assertEquals(ResultCode.FAILED.getCode(), ex.getCode());   // 业务级：HTTP 200 + body 500（D-S0-1）
        verify(valueOps).increment(FAIL_KEY);
        // 旧 port 滑窗语义：每次失败把 TTL 重置为锁定窗（expire 打在 redis 上非 valueOps）
        verify(redis).expire(FAIL_KEY, LoginServiceImpl.LOCK);
        verify(loginLogMapper).insert(logCaptor.capture());
        assertEquals(0, logCaptor.getValue().getSuccess());
        assertEquals(LoginServiceImpl.BAD_CREDENTIALS_MESSAGE, logCaptor.getValue().getMessage());
    }

    /** Task 5 quality M-Q3 → D-S0-5：password 缺失/空串入口拒（原出口 matches(null) IAE）。 */
    @Test
    @DisplayName("password 为 null/空串/空白 -> 400「密码不能为空」，不查库不比密不落日志")
    void blankPasswordRejectedBeforeAnything() {
        for (String bad : new String[]{null, "", "  "}) {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> service.login(new LoginRequest(USERNAME, bad), "10.0.0.7"));
            assertEquals("密码不能为空", ex.getMessage());
            assertEquals(ResultCode.VALIDATE_FAILED.getCode(), ex.getCode());
        }
        verify(userMapper, never()).selectOne(any());
        verify(loginLogMapper, never()).insert(any(SysLoginLog.class));
        verify(redis, never()).delete(anyString());
        verify(passwordEncoder, never()).matches(anyString(), anyString());
    }

    // ==================== P4-A1 自助改密（Phase ④ Task 1，3 例）====================

    /** P4-A1 case 1：旧密码错/空白 -> 400「旧密码不正确」，不编码不更新（空白为服务级兜底，D-S0-5 同款）。 */
    @Test
    @DisplayName("改密：旧密码错误/空白 -> 400「旧密码不正确」，不 encode 不 updateById")
    void changePasswordWrongOldPasswordRejected() {
        when(userMapper.selectById(100L)).thenReturn(enabledUser());
        when(passwordEncoder.matches("wrong-old", "{bcrypt}hash")).thenReturn(false);

        for (String bad : new String[]{"wrong-old", "  ", "", null}) {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> service.changePassword(100L, bad, "new123456"));
            assertEquals("旧密码不正确", ex.getMessage());
            assertEquals(ResultCode.VALIDATE_FAILED.getCode(), ex.getCode());
        }
        verify(passwordEncoder, never()).encode(anyString());
        verify(userMapper, never()).updateById(any(SysUser.class));
    }

    /** P4-A1 case 2：成功 -> updateById 只写 id+encode(newPassword)（null 不覆写，resetPassword 同款）。 */
    @Test
    @DisplayName("改密：成功 -> updateById 仅携 id+encode 新密码，其余字段 null 不覆写")
    void changePasswordSuccessUpdatesHashOnly() {
        when(userMapper.selectById(100L)).thenReturn(enabledUser());
        when(passwordEncoder.matches("old123", "{bcrypt}hash")).thenReturn(true);
        when(passwordEncoder.encode("new123456")).thenReturn("{bcrypt}new-hash");

        service.changePassword(100L, "old123", "new123456");

        verify(userMapper).updateById(userCaptor.capture());
        SysUser upd = userCaptor.getValue();
        assertEquals(100L, upd.getId());
        assertEquals("{bcrypt}new-hash", upd.getPassword());
        assertNull(upd.getUsername());
        assertNull(upd.getLastLoginTime());
    }

    /** P4-A1 case 3：新密码短于 6 位/空白 -> 400「新密码长度不能少于 6 位」，不更新。 */
    @Test
    @DisplayName("改密：新密码短于 6 位/空白 -> 400，不 encode 不 updateById")
    void changePasswordShortNewPasswordRejected() {
        when(userMapper.selectById(100L)).thenReturn(enabledUser());
        when(passwordEncoder.matches("old123", "{bcrypt}hash")).thenReturn(true);

        for (String bad : new String[]{"abc", "12345", "  ", "", null}) {
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> service.changePassword(100L, "old123", bad));
            assertEquals("新密码长度不能少于 6 位", ex.getMessage());
            assertEquals(ResultCode.VALIDATE_FAILED.getCode(), ex.getCode());
        }
        verify(passwordEncoder, never()).encode(anyString());
        verify(userMapper, never()).updateById(any(SysUser.class));
    }
}
