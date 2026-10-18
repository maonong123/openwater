# OpenWater Phase ② Step 0（Phase ① 债务清理）实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development（本项目既定三段式：实现 subagent → spec 评审 subagent → quality 评审 subagent）逐任务执行。Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 清偿 Phase ① 三层债务中全部"修"级条目（V3 迁移、HTTP 分型出口、update_time 覆填、登录/字典/树小修与测试补面），其余逐条"修/延/关"裁决留痕，为 Step 1 module-asset 提供干净地基。

**Architecture:** 纯增量小步改造：新增 Flyway V3（冻结 V1/V2 不动）；starter-web 异常处理器 ResponseEntity 分型；starter-security 新增 JSON 形 401/403 出口接线；starter-data updateFill 改为无条件覆填；module-system 五处小修 + 补测。每任务独立 commit、独立可回滚。

**Tech Stack:** Spring Boot 3.2.10 / Spring Security 6 / MyBatis-Plus 3.5.7 / Flyway 9.22.3 / MySQL 8 (docker deploy-mysql-1) / Redis (deploy-redis-1, 16379) / JUnit5+Mockito / Maven 多模块。

---

## 执行纪律（对全部任务生效）

1. **git 卫生（最高红线）**：本仓在 D:\shuiwu（旧水务仓库 master，工作区大量脏改动）。**严禁 `git add -A`/`git add .`**；只 allowlist 文件定点 `git add <path>...`；commit 前必 `git status --short` 确认 staged 集合 == 本任务清单。
2. **冻结文件**：`V1__init_system.sql` / `V2__seed.sql` 不可编辑；修改一律走新迁移（本计划即 V3）。
3. **禁止打印凭据**：deploy/.env 内容不回显（Get-Content 处理时不得 echo 密码行）；WATER_JWT_SECRET 每轮现场生成 64 hex。
4. **运行环境事实（Phase ① 实录）**：docker `deploy-mysql-1`(up)/`deploy-redis-1`(up, 16379)；pwsh 下 Maven `-Dincludes=` 必须加引号；MySQL 客户端查询经 `docker exec deploy-mysql-1 mysql -u<user> -p<pass> openwater -e "..."`（凭据展开自 deploy/.env，不得落日志）。
5. **三段式闭环**：每任务完成后由控制者派 spec 评审 + quality 评审（评审 prompt 从盘面 plan/代码取证，禁止喂旧对话）；**空响应（produce_empty）→ 原 prompt 一字不改重发**（Task 15 实证有效）。
6. **留痕**：每任务代码 commit 后追加 `## Phase ② Step 0 Task N 决策留痕` 到 `docs/superpowers/plans/2026-10-17-openwater-phase1-PROGRESS.md`，单独 `docs:` commit。
7. 本 plan 文件自身 commit 前逐项自查：无 TBD/TODO 占位、代码与现存代码库签名对齐（以 Step 1 前最新 master 为准比对）。

## File Structure（全步改动地图）

| 模块 | 新建 | 修改 | 测试 |
|---|---|---|---|
| server | `db/migration/V3__adjust_system.sql` | `application.yml`（+autoconfigure.exclude） | — |
| starter-web | — | `advice/GlobalExceptionHandler.java`、`pom.xml`(+test dep) | `GlobalExceptionHandlerTest` |
| starter-security | `JsonAuthEntryPoint`、`JsonAccessDeniedHandler`、`SecurityJson` | `SecurityConfig`（exceptionHandling 接线）、`JwtAuthenticationFilter`(+ROLE_PREFIX) | `JsonAuthEntryPointTest`、`JsonAccessDeniedHandlerTest` |
| starter-data | — | `config/MyMetaObjectHandler.java`、`pom.xml`(+test dep) | `MyMetaObjectHandlerTest` |
| modules/module-system | `tree/TreeBuilderTest`、`service/impl/DictServiceImplTest` | `auth/LoginServiceImpl`、`auth/dto/LoginRequest`(javadoc)、`tree/—`、`auth/AuthController`、`mapper/SysUserMapper`、`mapper/SysMenuMapper`、`service/impl/DictServiceImpl` | `LoginServiceImplTest`(+3 case) |
| docs | 本 plan 文件 | `2026-10-17-openwater-phase1-PROGRESS.md`（Step 0 留痕段） | — |

---

### Task 1: server——V3__adjust_system 迁移 + 排除 UserDetailsServiceAutoConfiguration

**Files:**
- Create: `openwater-server/server/src/main/resources/db/migration/V3__adjust_system.sql`
- Modify: `openwater-server/server/src/main/resources/application.yml`（spring 块内加 1 行）
- 留痕: `docs/superpowers/plans/2026-10-17-openwater-phase1-PROGRESS.md`（Task 1 段）

- [x] **Step 1: 写 V3 迁移 SQL**

```sql
-- V3__adjust_system.sql —— Phase ② Step 0 债务回收（phase1 PROGRESS Task 11 Minor ①/②）
-- 冻结原则：V1/V2 已应用不可编辑，本迁移只做加法调整；迁移头注释即种子/命名约定载体（V2 评审裁定）。

-- 1) Task 11 Minor ①：补 dept_id 维度索引（/user/page 与 dept 过滤数据增量下必须）。
ALTER TABLE t_sys_user ADD INDEX idx_sys_user_dept (dept_id);

-- 2) Task 11 Minor ②：t_sys_menu 双开关列语义成文（与 Task 4 SysMenu javadoc 呼应）。
--    MODIFY 必须携带与 V1 完全一致的 NOT NULL DEFAULT 定义，仅追加 COMMENT。
ALTER TABLE t_sys_menu
    MODIFY COLUMN visible TINYINT NOT NULL DEFAULT 1 COMMENT '是否可见(1=显示 0=隐藏)',
    MODIFY COLUMN status TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0停用';
```

- [x] **Step 2: application.yml 排除 dev 密码横幅自动配置**

在 `spring:` 块内 `application.name` 行后插入（保持现有 2 空格缩进风格）：

```yaml
spring:
  application.name: openwater-server
  autoconfigure.exclude: org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration
```

（依据 Task 17 smoke 运行级候选清单：启停类未用自动装配会打 `Using generated security password` 横幅；排除后横幅消失，且用户体系全由 module-system LoginService 承担，不损失任何能力。）

- [x] **Step 3: 构建并启动验证（Flyway + 横幅断言）**

```powershell
cd D:\shuiwu\openwater-server
mvn clean package "-pl" "server" "-am" "-DskipTests"
# 环境注入沿用 Task 17 实录管道：从 deploy/.env 取 MYSQL_*/REDIS_*（不回显），
# REDIS_PORT 强制 16379（.env 的 compose 端口映射），WATER_JWT_SECRET 现场生成 64 hex：
#   $env:WATER_JWT_SECRET = -join ((1..64) | ForEach-Object { '{0:x}' -f (Get-Random -Max 16) })
java -jar server\target\openwater-server-0.1.0-SNAPSHOT.jar
```

断言（应用日志）：
- `Migrating schema ... to version "3 - adjust system"` + `Successfully applied 1 migration`（现库 history 已有 success=1 的 V1/V2 两行，V3 增量为 1）；
- **不含** `Using generated security password`（横幅排除生效）；
- `Started OpenWaterApplication in ...` 后 Ctrl+C / 查 PID 停进程（pwsh 找 pid：`Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object CommandLine -like '*server-0.1.0-SNAPSHOT*'`）。

```powershell
docker exec deploy-mysql-1 mysql -u"<MYSQL_USER>" -p"<MYSQL_PASSWORD>" openwater -e "SHOW INDEX FROM t_sys_user WHERE Key_name='idx_sys_user_dept'; SHOW FULL COLUMNS FROM t_sys_menu WHERE Field IN ('visible','status');"
```

（执行时凭据经 docker exec -e 展开，不落命令行/日志：先从 `deploy/.env` 读入会话变量，再以 `docker exec -e MYSQL_PWD="$mysqlPwd" deploy-mysql-1 mysql -u"$mysqlUser" openwater -e "..."` 形式调用。）
预期：idx_sys_user_dept 行存在（Non_unique=1 非唯一索引，Cardinality>0）；两列 Comment 分别为 `是否可见(1=显示 0=隐藏)` / `1启用 0停用`。

- [x] **Step 4: 定点 commit**

```powershell
git add openwater-server/server/src/main/resources/db/migration/V3__adjust_system.sql openwater-server/server/src/main/resources/application.yml
git status --short   # staged 恰 2 文件
git commit -m "feat(server): V3__adjust_system (idx_sys_user_dept + menu 列注释) + 排除 UserDetailsService 密码横幅"
```

- [x] **Step 5: PROGRESS 留痕（决定：修级条目 ①② 落地；④/⑥ 关闭留待 release 前重判）**

追加 `## Phase ② Step 0 Task 1 决策留痕（V3 + 横幅排除，<hash>`）` 段：Flyway 3 migrations 实录、SQL 与 plan 逐行 0 diff 断言、横幅缺席断言；`git add docs/... && git commit -m "docs: step0 task1 留痕"`。

---

### Task 2: starter-web——全局异常处理器 HTTP 分型出口

**Files:**
- Modify: `openwater-server/framework/starter-web/pom.xml`（+test dep）、`advice/GlobalExceptionHandler.java`
- Create: `framework/starter-web/src/test/java/org/openwater/web/advice/GlobalExceptionHandlerTest.java`

- [x] **Step 1: pom.xml 加测试依赖（`<dependencies>` 块末尾、`</dependencies>` 前）**

```xml
    <!-- 测试（Step 0：本模块首次落地单测；版本由 SB BOM 管理） -->
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-test</artifactId>
      <scope>test</scope>
    </dependency>
```

- [x] **Step 2: 写失败测试**（先于改实现；此时 handleBusinessException 返回 Result 非 ResponseEntity，编译不过即红）

```java
package org.openwater.web.advice;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.Result;
import org.openwater.common.result.ResultCode;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * HTTP 分型出口单测（Step 0 裁定 D-S0-1）：
 * 协议级错误码（400/401/403/404/409/429）→ HTTP 同码；业务级（500/1xxx）→ HTTP 200 + body code
 * （旧系统前后端口径，前端只看 body code 判业务失败）；405/校验 400/未知 500 为协议面信号。
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    @DisplayName("协议级错误码 400/401/403/404/409/429 -> HTTP 同码")
    void protocolLevelCodesMapToSameHttpStatus() {
        assertEquals(429, handler.handleBusinessException(
                new BusinessException(ResultCode.TOO_MANY_REQUESTS, "锁定")).getStatusCode().value());
        assertEquals(401, handler.handleBusinessException(
                new BusinessException(ResultCode.UNAUTHORIZED)).getStatusCode().value());
        assertEquals(403, handler.handleBusinessException(
                new BusinessException(ResultCode.FORBIDDEN)).getStatusCode().value());
        assertEquals(400, handler.handleBusinessException(
                new BusinessException(ResultCode.VALIDATE_FAILED, "x")).getStatusCode().value());
        assertEquals(404, handler.handleBusinessException(
                new BusinessException(ResultCode.NOT_FOUND, "x")).getStatusCode().value());
        assertEquals(409, handler.handleBusinessException(
                new BusinessException(ResultCode.DATA_ALREADY_EXISTS, "x")).getStatusCode().value());
    }

    @Test
    @DisplayName("业务级错误码(500/1xxx) -> HTTP 200 + body code 表达失败（错密统一文案仍 200）")
    void businessLevelCodesKeepHttp200() {
        ResponseEntity<Result<Void>> resp = handler.handleBusinessException(
                new BusinessException(ResultCode.FAILED, "用户名或密码错误"));
        assertEquals(200, resp.getStatusCode().value());
        assertEquals(ResultCode.FAILED.getCode(), resp.getBody().getCode());

        ResponseEntity<Result<Void>> biz = handler.handleBusinessException(new BusinessException("业务失败"));
        assertEquals(200, biz.getStatusCode().value());
        assertEquals(ResultCode.BIZ_ERROR.getCode(), biz.getBody().getCode());
    }

    @Test
    @DisplayName("请求方式不支持 -> HTTP 405，body code=405")
    void methodNotSupportedMapsTo405() {
        ResponseEntity<Result<Void>> resp = handler.handleMethodNotSupported(
                new HttpRequestMethodNotSupportedException("DELETE"));
        assertEquals(405, resp.getStatusCode().value());
        assertEquals(405, resp.getBody().getCode());
        assertEquals("请求方式不支持", resp.getBody().getMessage());
    }

    @Test
    @DisplayName("参数校验失败 -> HTTP 400 + message 取字段错误")
    void validationMapsTo400() {
        BeanPropertyBindingResult br = new BeanPropertyBindingResult(new Object(), "loginRequest");
        br.addError(new FieldError("loginRequest", "username", "用户名不能为空"));
        ResponseEntity<Result<Void>> resp = handler.handleValidException(new BindException(br));
        assertEquals(400, resp.getStatusCode().value());
        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), resp.getBody().getCode());
        assertEquals("用户名不能为空", resp.getBody().getMessage());
    }

    @Test
    @DisplayName("未知异常 -> HTTP 500 + 统一吞错文案")
    void unexpectedExceptionMapsTo500() {
        ResponseEntity<Result<Void>> resp = handler.handleException(new IllegalStateException("boom"));
        assertEquals(500, resp.getStatusCode().value());
        assertEquals(ResultCode.FAILED.getCode(), resp.getBody().getCode());
        assertEquals("系统繁忙，请稍后重试", resp.getBody().getMessage());
    }
}
```

- [x] **Step 3: `mvn test -pl framework/starter-web -am -q`** —— 预期编译失败（新方法签名不存在）= 红。

- [x] **Step 4: 重写 GlobalExceptionHandler（整文件替换为）**

```java
package org.openwater.web.advice;

import lombok.extern.slf4j.Slf4j;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.Result;
import org.openwater.common.result.ResultCode;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理器（Phase ② Step 0 统一 HTTP 分型，裁定 D-S0-1）：
 * <ul>
 *   <li>{@code BusinessException}：协议级错误码（VALIDATE_FAILED=400 / UNAUTHORIZED=401 /
 *       FORBIDDEN=403 / NOT_FOUND=404 / DATA_ALREADY_EXISTS=409 / TOO_MANY_REQUESTS=429）
 *       同码映射 HTTP 状态；业务级错误码（FAILED=500、BIZ_ERROR 与 1xxx）维持
 *       <b>HTTP 200 + body code</b>（旧系统前后端口径，Task 15/17 实录继承）。</li>
 *   <li>校验失败 → HTTP 400；请求方式不支持 → HTTP 405（body code 同 405）；
 *       非 BusinessException 的未知异常 → HTTP 500（真系统错误信号）。</li>
 *   <li>无 token / 无权限的 401/403 JSON 出口在 starter-security
 *       （AuthenticationEntryPoint / AccessDeniedHandler），不经过本处理器。</li>
 * </ul>
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Result<Void>> handleBusinessException(BusinessException e) {
        int httpStatus = httpStatusOf(e.getCode());
        log.warn("业务异常: code={}, msg={}, http={}", e.getCode(), e.getMessage(), httpStatus);
        return ResponseEntity.status(HttpStatus.valueOf(httpStatus))
                .body(Result.failed(e.getCode(), e.getMessage()));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class})
    public ResponseEntity<Result<Void>> handleValidException(BindException e) {
        FieldError fieldError = e.getBindingResult().getFieldError();
        String msg = fieldError == null ? ResultCode.VALIDATE_FAILED.getMessage() : fieldError.getDefaultMessage();
        return ResponseEntity.badRequest().body(Result.failed(ResultCode.VALIDATE_FAILED, msg));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Result<Void>> handleIllegalArgument(IllegalArgumentException e) {
        log.warn("参数异常: {}", e.getMessage());
        return ResponseEntity.badRequest().body(Result.failed(ResultCode.VALIDATE_FAILED, e.getMessage()));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Result<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        log.warn("请求方式不支持: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(Result.failed(HttpStatus.METHOD_NOT_ALLOWED.value(), "请求方式不支持"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleException(Exception e) {
        log.error("系统异常", e);
        return ResponseEntity.internalServerError()
                .body(Result.failed(ResultCode.FAILED, "系统繁忙，请稍后重试"));
    }

    /**
     * 协议级错误码 → HTTP 同码；其余（FAILED=500 / BIZ_ERROR=1000 / 业务 1xxx）→ HTTP 200。
     * case 字面量来源即 ResultCode 枚举（int case 需编译期常量，方法调用不可用）。
     */
    private static int httpStatusOf(int code) {
        return switch (code) {
            // VALIDATE_FAILED, UNAUTHORIZED, FORBIDDEN, NOT_FOUND, DATA_ALREADY_EXISTS, TOO_MANY_REQUESTS
            case 400, 401, 403, 404, 409, 429 -> code;
            default -> 200;
        };
    }
}
```

- [x] **Step 5: `mvn test -pl framework/starter-web -am -q`** —— 全绿（+5 case）。
- [x] **Step 6: 定点 commit**

```powershell
git add openwater-server/framework/starter-web/pom.xml openwater-server/framework/starter-web/src/main/java/org/openwater/web/advice/GlobalExceptionHandler.java openwater-server/framework/starter-web/src/test/java/org/openwater/web/advice/GlobalExceptionHandlerTest.java
git status --short
git commit -m "feat(starter-web): HTTP 分型出口统一 (协议级同码/业务级200/405/500, D-S0-1)"
```

- [x] **Step 7: PROGRESS 留痕（D-S0-1 定案 + 比对 Task 17 smoke 登记项 429/200/405 现状变化）**，docs commit。

---

### Task 3: starter-security——401/403 JSON 出口（AuthenticationEntryPoint / AccessDeniedHandler）

**Files:**
- Create: `security/SecurityJson.java`、`security/JsonAuthEntryPoint.java`、`security/JsonAccessDeniedHandler.java`
- Modify: `SecurityConfig.java`（exceptionHandling 接线）
- Create tests: `JsonAuthEntryPointTest.java`、`JsonAccessDeniedHandlerTest.java`
（均在 `openwater-server/framework/starter-security/src/{main,test}/java/org/openwater/security/`）

- [x] **Step 1: 写两个失败测试**

```java
package org.openwater.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JsonAuthEntryPointTest {

    @Test
    @DisplayName("匿名请求 -> HTTP 401 + Result JSON(code=401, message=暂未登录或token已过期)")
    void commenceWrites401ResultJson() throws Exception {
        MockHttpServletResponse resp = new MockHttpServletResponse();

        new JsonAuthEntryPoint().commence(new MockHttpServletRequest(), resp,
                new AuthenticationCredentialsNotFoundException("anonymous"));

        assertEquals(401, resp.getStatus());
        assertEquals(MediaType.APPLICATION_JSON_VALUE, resp.getContentType());
        JsonNode node = new ObjectMapper().readTree(resp.getContentAsString(StandardCharsets.UTF_8));
        assertEquals(401, node.get("code").asInt());
        assertEquals("暂未登录或token已过期", node.get("message").asText());
    }
}
```

```java
package org.openwater.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JsonAccessDeniedHandlerTest {

    @Test
    @DisplayName("无权限(@PreAuthorize 拒绝) -> HTTP 403 + Result JSON(code=403, message=没有相关权限)")
    void handleWrites403ResultJson() throws Exception {
        MockHttpServletResponse resp = new MockHttpServletResponse();

        new JsonAccessDeniedHandler().handle(new MockHttpServletRequest(), resp,
                new AccessDeniedException("denied"));

        assertEquals(403, resp.getStatus());
        assertEquals(MediaType.APPLICATION_JSON_VALUE, resp.getContentType());
        JsonNode node = new ObjectMapper().readTree(resp.getContentAsString(StandardCharsets.UTF_8));
        assertEquals(403, node.get("code").asInt());
        assertEquals("没有相关权限", node.get("message").asText());
    }
}
```

- [x] **Step 2: `mvn test -pl framework/starter-security -am -q`** —— 预期编译类缺失 = 红。

- [x] **Step 3: 实现（3 个新类 + SecurityConfig 接线，整文件内容如下）**

`SecurityJson.java`：

```java
package org.openwater.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 安全出口 JSON 写出（Step 0）：401/403 处理器共用；Result JSON 形（code/message/data/timestamp）
 * 与 starter-web 响应体完全同构，message 单源来自 openwater-common ResultCode。
 */
final class SecurityJson {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private SecurityJson() {
    }

    static void write(HttpServletResponse resp, int httpStatus, Object body) throws IOException {
        resp.setStatus(httpStatus);
        resp.setContentType(MediaType.APPLICATION_JSON_VALUE);
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resp.getWriter().write(MAPPER.writeValueAsString(body));
    }
}
```

`JsonAuthEntryPoint.java`：

```java
package org.openwater.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.openwater.common.result.Result;
import org.openwater.common.result.ResultCode;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import java.io.IOException;

/**
 * 401 JSON 出口（Step 0，Task 17 smoke 登记项兑现）：匿名请求命中授权规则时
 * 替代 Security 6 默认 Http403ForbiddenEntryPoint 空体，返回 Result JSON
 * （code/message 单源 ResultCode.UNAUTHORIZED；HTTP 面 401 语义非 403）。
 */
public class JsonAuthEntryPoint implements AuthenticationEntryPoint {

    @Override
    public void commence(HttpServletRequest req, HttpServletResponse resp, AuthenticationException ex)
            throws IOException {
        SecurityJson.write(resp, 401, Result.failed(ResultCode.UNAUTHORIZED));
    }
}
```

`JsonAccessDeniedHandler.java`：

```java
package org.openwater.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.openwater.common.result.Result;
import org.openwater.common.result.ResultCode;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.io.IOException;

/**
 * 403 JSON 出口（Step 0）：@EnableMethodSecurity 授权拒绝（含 @PreAuthorize/@ss.hasPermi
 * 与 anyRequest 规则中的已认证 denial）统一返回 Result JSON。
 */
public class JsonAccessDeniedHandler implements AccessDeniedHandler {

    @Override
    public void handle(HttpServletRequest req, HttpServletResponse resp, AccessDeniedException ex)
            throws IOException {
        SecurityJson.write(resp, 403, Result.failed(ResultCode.FORBIDDEN));
    }
}
```

`SecurityConfig.java` 的 `securityFilterChain` 中，`authorizeHttpRequests(...)` 与 `addFilterBefore(...)` 之间插入：

```java
            // Step 0：401/403 JSON 出口（Http403ForbiddenEntryPoint 空体修复，Task 17 登记）
            .exceptionHandling(eh -> eh
                .authenticationEntryPoint(new JsonAuthEntryPoint())
                .accessDeniedHandler(new JsonAccessDeniedHandler()))
```

- [x] **Step 4: `mvn test -pl framework/starter-security -am -q`** —— 全绿（18+2=20；既存 JwtAuthenticationFilterTest 6 case 不受影响）。
- [x] **Step 5: 定点 commit**

```powershell
git add openwater-server/framework/starter-security/src/main/java/org/openwater/security/SecurityJson.java openwater-server/framework/starter-security/src/main/java/org/openwater/security/JsonAuthEntryPoint.java openwater-server/framework/starter-security/src/main/java/org/openwater/security/JsonAccessDeniedHandler.java openwater-server/framework/starter-security/src/main/java/org/openwater/security/SecurityConfig.java openwater-server/framework/starter-security/src/test/java/org/openwater/security/JsonAuthEntryPointTest.java openwater-server/framework/starter-security/src/test/java/org/openwater/security/JsonAccessDeniedHandlerTest.java
git status --short   # staged 恰 6 文件
git commit -m "feat(security): 401/403 JSON 出口 (JsonAuthEntryPoint/JsonAccessDeniedHandler 接线)"
```

- [x] **Step 6: PROGRESS 留痕**，docs commit。

#### Task 3 增补 B 批（Task 2 quality 评审 M2/M3/M4/S1/S3 收口，控制者裁定：随 Task 3 同轮实现）

**Files（B 批）：**
- Modify: `framework/starter-web/src/main/java/org/openwater/web/advice/GlobalExceptionHandler.java`
- Modify: `framework/starter-web/src/test/java/org/openwater/web/advice/GlobalExceptionHandlerTest.java`

**B1: rethrow handler（插在 `handleMethodNotSupported` 与 `handleException` 之间）**

```java
    @ExceptionHandler(AccessDeniedException.class)
    public void rethrowAccessDenied(AccessDeniedException e) throws AccessDeniedException {
        // Task 2 quality M2：@ss.hasPermi / @PreAuthorize 拒绝抛出的 AccessDeniedException
        // 发生在方法拦截器（DispatcherServlet 内部），不走 Security 过滤链
        // ExceptionTranslationFilter——原样 rethrow 交还过滤器链 → JsonAccessDeniedHandler
        // （403 JSON）。resolver 不消费该异常（方法自身抛出）即向上传播。
        throw e;
    }
```

新增 import：`org.springframework.security.access.AccessDeniedException`。

**B2: httpStatusOf 改包级可见（S1 守卫直测前提）**

`private static int httpStatusOf` → `static int httpStatusOf`（javadoc 同句加「包级可见=测试守卫直测」）。

**B3: 测试增补（GlobalExceptionHandlerTest 末尾追加 + 强化首 case）**

import 增补：`org.springframework.security.access.AccessDeniedException`、
static `org.junit.jupiter.api.Assertions.assertThrows`。

```java
    @Test
    @DisplayName("IllegalArgumentException -> HTTP 400 + code=400（M3 收口）")
    void illegalArgumentMapsTo400() {
        ResponseEntity<Result<Void>> resp =
                handler.handleIllegalArgument(new IllegalArgumentException("非法参数"));
        assertEquals(400, resp.getStatusCode().value());
        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), resp.getBody().getCode());
        assertEquals("非法参数", resp.getBody().getMessage());
    }

    @Test
    @DisplayName("AccessDeniedException 经 advice 原样上抛（M2：交还 security 链裁 403 JSON）")
    void accessDeniedRethrownUnmodified() {
        AccessDeniedException denied = new AccessDeniedException("no");
        assertThrows(AccessDeniedException.class, () -> handler.rethrowAccessDenied(denied));
    }

    @Test
    @DisplayName("校验失败无 fieldError -> 兜底 VALIDATE_FAILED 默认文案（M4）")
    void validationWithoutFieldErrorFallsBackToDefaultMessage() {
        BeanPropertyBindingResult br = new BeanPropertyBindingResult(new Object(), "req");
        ResponseEntity<Result<Void>> resp = handler.handleValidException(new BindException(br));
        assertEquals(400, resp.getStatusCode().value());
        assertEquals(ResultCode.VALIDATE_FAILED.getMessage(), resp.getBody().getMessage());
    }

    @Test
    @DisplayName("守卫（S1）：协议级 ResultCode 恒同码 / 业务级恒 200，防新增枚举静默漂移")
    void protocolLevelGuardNeverDrifts() {
        ResultCode[] protocolCodes = {ResultCode.VALIDATE_FAILED, ResultCode.UNAUTHORIZED,
                ResultCode.FORBIDDEN, ResultCode.NOT_FOUND, ResultCode.DATA_ALREADY_EXISTS,
                ResultCode.TOO_MANY_REQUESTS};
        for (ResultCode rc : protocolCodes) {
            assertEquals(rc.getCode(), handler.httpStatusOf(rc.getCode()), rc.name());
        }
        // 业务级采样：资金/通用业务码必须保持 HTTP 200（D-S0-1 口径，Step 2 S4 无涉）
        assertEquals(200, handler.httpStatusOf(ResultCode.FAILED.getCode()));
        assertEquals(200, handler.httpStatusOf(ResultCode.PAYMENT_FAILED.getCode()));
    }
```

**B4: 强化首 case（S3）**——`protocolLevelCodesMapToSameHttpStatus` 的六条断言各补一行 body code 校验（`assertEquals(<码>, resp.getBody().getCode())`；实现时将每次 handler 调用收窄为局部变量）。

**B5: commit 与验证**

- `mvn test -pl framework/starter-web -am -q` → 全绿（9 case = 5 + 4）。
- 定点 commit（B 批恰 2 文件 + 无 docs）：

```powershell
git add openwater-server/framework/starter-web/src/main/java/org/openwater/web/advice/GlobalExceptionHandler.java openwater-server/framework/starter-web/src/test/java/org/openwater/web/advice/GlobalExceptionHandlerTest.java
git status --short
git commit -m "test(starter-web): AccessDeniedException rethrow (M2) + IllegalArgument/兜底/守卫 case (M3/M4/S1/S3)"
```

PROGRESS 留痕与 Task 3 A 批合并为一个 docs commit（段名 `## Phase ② Step 0 Task 3 决策留痕（401/403 JSON 出口 + rethrow，<hashA> + <hashB>`）`）。

---

### Task 4: starter-data——updateFill 无条件覆填 updateTime + 单测

**Files:**
- Modify: `framework/starter-data/pom.xml`、`config/MyMetaObjectHandler.java`
- Create: `framework/starter-data/src/test/java/org/openwater/data/config/MyMetaObjectHandlerTest.java`

- [x] **Step 1: pom.xml `<dependencies>` 块末尾加测试依赖**（同 Task 2 Step 1 片段）。

- [x] **Step 2: 写失败测试**（现在 updateFill=strictUpdateFill 只填 null，覆盖断言不满足 → 红）

```java
package org.openwater.data.config;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Step 0 裁定 D-S0-2 单测：updateFill 无条件覆填 updateTime
 * （strictUpdateFill 官方语义=仅 null 填充，载实体工作流下永不触发——Task 17 smoke 实证缺陷）。
 *
 * <p>strict 系 API 为注解感知（真环境 TableInfo 由 mapper 初始化注册），故 fixture 须带
 * @TableField(fill) 注解并经 TableInfoHelper.initTableInfo 显式注册（MP 官方单测同法）。
 * 控制者修正 D-S0-4：plan §Task 4 初版裸 POJO 触发 strictInsertFill TableInfo NPE，
 * 属 plan 假设缺陷非实现缺陷（范围界定：增补内容仅为测试 fixture 与 @BeforeAll 注册段，断言与类名对原 plan 逐字保持）。
 */
class MyMetaObjectHandlerTest {

    /** 与 MpBaseEntity 基列同形的最小 POJO（starter-data 不依赖 lombok，手写访问器）。 */
    public static class Row {
        @TableField(fill = FieldFill.INSERT)
        private LocalDateTime createTime;
        @TableField(fill = FieldFill.INSERT_UPDATE)
        private LocalDateTime updateTime;
        @TableField(fill = FieldFill.INSERT)
        private Integer deleted;

        public LocalDateTime getCreateTime() { return createTime; }
        public void setCreateTime(LocalDateTime v) { this.createTime = v; }
        public LocalDateTime getUpdateTime() { return updateTime; }
        public void setUpdateTime(LocalDateTime v) { this.updateTime = v; }
        public Integer getDeleted() { return deleted; }
        public void setDeleted(Integer v) { this.deleted = v; }
    }

    @BeforeAll
    static void registerTableInfo() {
        // strict 系 API 需要 TableInfo（真环境随 mapper 初始化注册；单测显式注册）
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Row.class);
    }

    @Test
    @DisplayName("updateFill: 已携旧值也强制覆填（修复审计列停滞，Task 17 实证）")
    void updateFillOverwritesExistingUpdateTime() {
        Row row = new Row();
        row.setCreateTime(LocalDateTime.of(2020, 1, 1, 0, 0));
        row.setUpdateTime(LocalDateTime.of(2020, 1, 1, 0, 0));

        new MyMetaObjectHandler().updateFill(SystemMetaObject.forObject(row));

        assertNotNull(row.getUpdateTime());
        assertTrue(row.getUpdateTime().isAfter(row.getCreateTime()));
    }

    @Test
    @DisplayName("updateFill: 无 updateTime 属性对象安全跳过（hasSetter 口径，不抛异常）")
    void updateFillSkipsEntitiesWithoutUpdateTime() {
        class NoAudit {
            private String name;
            public String getName() { return name; }
            public void setName(String v) { this.name = v; }
        }
        NoAudit pojo = new NoAudit();

        new MyMetaObjectHandler().updateFill(SystemMetaObject.forObject(pojo));   // 不抛即过
    }

    @Test
    @DisplayName("insertFill: null 值 strictFill 补 createTime/updateTime/deleted=0（原行为回归）")
    void insertFillFillsNullAuditFields() {
        Row row = new Row();

        new MyMetaObjectHandler().insertFill(SystemMetaObject.forObject(row));

        assertNotNull(row.getCreateTime());
        assertNotNull(row.getUpdateTime());
        assertEquals(0, row.getDeleted());
    }
}
```

- [x] **Step 3: `mvn test -pl framework/starter-data -am -q`** —— 预期第 1 个 case 红。
- [x] **Step 4: 修改 updateFill（整方法替换）**

```java
    /**
     * Step 0 裁定 D-S0-2：update 路径无条件覆填 updateTime。
     * strictUpdateFill 官方语义为「仅 null 填充」，而业务 update 走「selectById 载实体 → 改字段 →
     * updateById」工作流时 updateTime 已携库中旧值（非 null），strict 永不触发——审计列不前移，
     * 且显式同值写入不触发 DDL ON UPDATE CURRENT_TIMESTAMP（Task 17 三件套④实证）。
     * setFieldValByName 有 hasSetter 守卫，无该属性实体安全跳过。
     */
    @Override
    public void updateFill(MetaObject metaObject) {
        this.setFieldValByName("updateTime", LocalDateTime.now(), metaObject);
    }
```

类 javadoc 的 `自动填充` 行追加说明：「updateTime 在 update 时无条件覆填（D-S0-2，区别于 strict 仅 null 语义）」。

- [x] **Step 5: `mvn test -pl framework/starter-data -am -q`** —— 全绿（+3 case：第 2/3 case 原行为即绿）。
- [x] **Step 6: 定点 commit**

```powershell
git add openwater-server/framework/starter-data/pom.xml openwater-server/framework/starter-data/src/main/java/org/openwater/data/config/MyMetaObjectHandler.java openwater-server/framework/starter-data/src/test/java/org/openwater/data/config/MyMetaObjectHandlerTest.java
git status --short
git commit -m "feat(starter-data): updateFill 无条件覆填 updateTime (D-S0-2) + handler 单测"
```

- [x] **Step 7: PROGRESS 留痕（标注对 Task 13/15/16 语义影响面：updateById 流程 update_time 恒前移；version 语义不变）**，docs commit。

---

### Task 5: module-system——登录链路修复（M-1 / M-2 / M-5 + Wrappers 风格清理）

**Files:**
- Modify: `modules/module-system/src/main/java/org/openwater/system/auth/LoginServiceImpl.java`、`auth/dto/LoginRequest.java`
- Test modify: `modules/module-system/src/test/java/org/openwater/system/auth/LoginServiceImplTest.java`

- [x] **Step 1: 写 3 个失败测试（追加到 LoginServiceImplTest 类内）**

```java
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
```

- [x] **Step 2: `mvn test -pl modules/module-system -am -q`** —— 3 case 红：M-1 现 null username 落 record() 抛 DataAccessException（非预期消息）、M-2 抛 NumberFormatException 红、M-5 滑窗断言应已满足但该 case 保险基线（若绿属既存行为）。
- [x] **Step 3: 修 LoginServiceImpl（4 处定点编辑）**

① imports 增加（顶部区域内）：

```java
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.openwater.system.mapper.SysUserMapper;   // 已存在，勿重复
import org.springframework.util.StringUtils;
```

② login() 方法头（`String username = req.username();` 到锁定检查之间替换为）：

```java
    @Override
    public LoginResponse login(LoginRequest req, String ip) {
        // M-1（Task 15 登记）修复：null/空串 username 放行会在 login_log.username NOT NULL
        // 上挫出 500、绕开统一文案——入口即拒，VALIDATE_FAILED(400)（D-S0-3：服务端防护
        // 等价于 Task 15 建议的 @NotBlank+@Valid，且免引校验依赖）。
        String username = req.username();
        if (!StringUtils.hasText(username)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "用户名不能为空");
        }
        String failKey = FAIL_KEY + username;
        // 旧 port：锁定检查（15 分钟内连续失败到阈值即拒，计数窗口滑动重置）。
        // M-2 修复：计数 key 被外部污染为非数字时按 0 处理（parseCount 容错），不被 NFE 拖成 500。
        String failCount = redis.opsForValue().get(failKey);
        if (parseCount(failCount) >= MAX_FAIL) {
            record(username, ip, false, LOCKED_MESSAGE);
            throw new BusinessException(ResultCode.TOO_MANY_REQUESTS, LOCKED_MESSAGE);
        }
```

③ selectOne 内联全限定改 import 化（Wrappers 已 import）：

```java
        SysUser user = userMapper.selectOne(
                Wrappers.<SysUser>lambdaQuery()
                        .eq(SysUser::getUsername, username));
```

④ 类尾新增私有方法（recordFail 之后）：

```java
    /** M-2 容错（Task 15 登记）：fail 计数 key 被污染为非数字时按 0 处理，防 NFE 拖 500。 */
    private static int parseCount(String raw) {
        if (raw == null || raw.isBlank()) return 0;
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
```

- [x] **Step 4: LoginRequest javadoc 更新**（口径与实现对齐）— 第 7-8 行整句替换：

```java
 * <p>注册纪律：空串/缺失 username 由 LoginServiceImpl 入口防护直接 400「用户名不能为空」
 * （Step 0 D-S0-3：放行到 login_log 会在 NOT NULL 上挫出 500 绕开统一文案）；password 缺失/空串
 * 仍走「用户名或密码错误」统一口径（防用户名枚举，旧 port 语义）。
```

- [x] **Step 5: `mvn test -pl modules/module-system -am -q`** —— 19 全绿（16+3）。
- [x] **Step 6: 定点 commit**

```powershell
git add openwater-server/modules/module-system/src/main/java/org/openwater/system/auth/LoginServiceImpl.java openwater-server/modules/module-system/src/main/java/org/openwater/system/auth/dto/LoginRequest.java openwater-server/modules/module-system/src/test/java/org/openwater/system/auth/LoginServiceImplTest.java
git status --short
git commit -m "fix(system): 登录链路债务 (M-1 空用户名400防护/M-2 计数容错/M-5 补测/Wrappers import)"
```

- [x] **Step 7: PROGRESS 留痕**，docs commit。

---

### Task 6: module-system——dict patch 口径 + TreeBuilder 测试 + 模内小修集

**Files:**
- Modify: `service/impl/DictServiceImpl.java`（update patch hasText 统一）、`auth/AuthController.java`（ROLE_ 前缀常量）、`mapper/SysUserMapper.java`、`mapper/SysMenuMapper.java`（契约 javadoc）
- Modify: `framework/starter-security/.../JwtAuthenticationFilter.java`（新增 ROLE_PREFIX 常量并用于 authorities 组装）
- Create: `modules/module-system/src/test/java/org/openwater/system/tree/TreeBuilderTest.java`、`src/test/java/org/openwater/system/service/impl/DictServiceImplTest.java`

- [x] **Step 1: 写失败测试 DictServiceImplTest（M-3 空串覆写=红）**

```java
package org.openwater.system.service.impl;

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
import org.openwater.system.dto.DictSaveRequest;
import org.openwater.system.entity.SysDict;
import org.openwater.system.mapper.SysDictMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * R37 + Step 0 M-3 口径单测：字符串字段（dictType/label/value）空串 = 未提供，
 * 与 (dict_type,value) 生效二元组查重同 hasText 口径，禁写入 NOT NULL 列。
 */
@ExtendWith(MockitoExtension.class)
class DictServiceImplTest {

    @Mock
    private SysDictMapper dictMapper;
    @Captor
    private ArgumentCaptor<SysDict> dictCaptor;

    private DictServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new DictServiceImpl(dictMapper);
    }

    private static DictSaveRequest req(Long id, String dictType, String label, String value) {
        return new DictSaveRequest(id, dictType, label, value, null, null);
    }

    private SysDict existing() {
        SysDict d = new SysDict();
        d.setId(9L);
        d.setDictType("water_usage");
        d.setLabel("居民用水");
        d.setValue("residential");
        d.setSort(3);
        d.setStatus(1);
        return d;
    }

    @Test
    @DisplayName("update: 空串/null patch 不覆写库中值（M-3 hasText 口径统一）")
    void updateBlankFieldsKeepExistingValues() {
        when(dictMapper.selectById(9L)).thenReturn(existing());
        when(dictMapper.selectCount(any())).thenReturn(0L);

        service.update(req(9L, null, "", "  "));

        verify(dictMapper).updateById(dictCaptor.capture());
        SysDict saved = dictCaptor.getValue();
        assertEquals("water_usage", saved.getDictType());
        assertEquals("居民用水", saved.getLabel());
        assertEquals("residential", saved.getValue());
    }

    @Test
    @DisplayName("update: hasText 字段覆写生效")
    void updateAppliesProvidedValues() {
        when(dictMapper.selectById(9L)).thenReturn(existing());
        when(dictMapper.selectCount(any())).thenReturn(0L);

        service.update(req(9L, "water_usage2", "非居民用水", "nonresidential"));

        verify(dictMapper).updateById(dictCaptor.capture());
        SysDict saved = dictCaptor.getValue();
        assertEquals("water_usage2", saved.getDictType());
        assertEquals("非居民用水", saved.getLabel());
        assertEquals("nonresidential", saved.getValue());
    }

    @Test
    @DisplayName("update: (生效类型,生效值) 已被他人占用 -> 409 拒并停笔")
    void updateDuplicateValueRejected409() {
        when(dictMapper.selectById(9L)).thenReturn(existing());
        when(dictMapper.selectCount(any())).thenReturn(1L);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.update(req(9L, "water_usage", "改名", "residential")));

        assertEquals(ResultCode.DATA_ALREADY_EXISTS.getCode(), ex.getCode());
        verify(dictMapper, never()).updateById(any(SysDict.class));
    }
}
```

- [x] **Step 2: `mvn test -pl modules/module-system -am -q`** —— 首个 case 红（现实现空串直写）。
- [x] **Step 3: DictServiceImpl.update patch 段替换**（dedup 之下的 5 个 if 改为）：

```java
        // 生效二元组为 patch 后形状（null/空串视为缺省取库中现值）再查重，除自身
        String effectiveType = StringUtils.hasText(req.dictType()) ? req.dictType() : dict.getDictType();
        String effectiveValue = StringUtils.hasText(req.value()) ? req.value() : dict.getValue();
        requireValueFree(effectiveType, effectiveValue, req.id());

        // M-3 口径统一（Task 16 ③）：字符串字段空串 = 未提供（与查重同 hasText 口径），
        // 禁空串写入 NOT NULL 列；数值字段 null 判定维持（Jackson 空串进 Integer 本就 400）。
        if (StringUtils.hasText(req.dictType())) dict.setDictType(req.dictType());
        if (StringUtils.hasText(req.label())) dict.setLabel(req.label());
        if (StringUtils.hasText(req.value())) dict.setValue(req.value());
        if (req.sort() != null) dict.setSort(req.sort());
        if (req.status() != null) dict.setStatus(req.status());
```

- [x] **Step 4: 写 TreeBuilderTest（纯补测，无实现改动，应直接绿）**

```java
package org.openwater.system.tree;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TreeBuilder 四面补测（Task 16 移交）：正常树+兄弟序 / 父集外兜底根 / 自指兜底根 / 环不拒绝 +
 * parentId=null 根语义。算法契约见 TreeBuilder javadoc（R31/R32/R33/R36）。
 */
class TreeBuilderTest {

    /** 测试专用最小节点：id + parentId（Long 可空），children 挂数列表。 */
    private static final class Node {
        final long id;
        final Long parentId;
        final List<Node> children = new ArrayList<>();

        Node(long id, Long parentId) {
            this.id = id;
            this.parentId = parentId;
        }
    }

    private static List<Node> build(List<Node> sorted) {
        return TreeBuilder.build(sorted, n -> n.id, n -> n.parentId,
                (parent, child) -> parent.children.add(child));
    }

    @Test
    @DisplayName("正常构树：兄弟序=入参排序后的全局序（R31/R32 sort 平局语义）")
    void buildsTreePreservingSiblingOrder() {
        List<Node> result = build(List.of(
                new Node(3000L, 0L),
                new Node(3100L, 3000L),
                new Node(3200L, 3000L),
                new Node(3110L, 3100L)));

        assertEquals(1, result.size());
        Node root = result.get(0);
        assertEquals(2, root.children.size());
        assertEquals(3100L, root.children.get(0).id);
        assertEquals(3200L, root.children.get(1).id);
        assertEquals(3110L, root.children.get(0).children.get(0).id);
    }

    @Test
    @DisplayName("父在集外（断链/父被软删过滤）-> 兜底为根，不丢数据（R31/R36）")
    void missingParentFallsBackToRoot() {
        List<Node> result = build(List.of(
                new Node(3000L, 0L),
                new Node(3600L, 9999L)));

        assertEquals(2, result.size());
        assertTrue(result.stream().anyMatch(n -> n.id == 3600L));
    }

    @Test
    @DisplayName("自指(parent==self) -> 兜底为根（R31）")
    void selfParentFallsBackToRoot() {
        List<Node> result = build(List.of(new Node(3000L, 3000L)));

        assertEquals(1, result.size());
        assertEquals(3000L, result.get(0).id);
    }

    @Test
    @DisplayName("环(A↔B) 构建期不拒绝：互挂 children、roots 为空（裁 R33）")
    void cycleAttachsWithoutCrash() {
        List<Node> sorted = List.of(new Node(10L, 11L), new Node(11L, 10L));

        List<Node> result = build(sorted);

        assertEquals(0, result.size());
        Node a = sorted.get(0);
        Node b = sorted.get(1);
        assertSame(b.children.get(0), a);
        assertSame(a.children.get(0), b);
    }

    @Test
    @DisplayName("parentId=null 无父语义 -> 根节点，子级正常挂接")
    void nullParentIdFallsBackToRoot() {
        List<Node> result = build(List.of(new Node(3000L, null), new Node(3100L, 3000L)));

        assertEquals(1, result.size());
        assertEquals(3000L, result.get(0).id);
        assertEquals(3100L, result.get(0).children.get(0).id);
    }
}
```

- [x] **Step 5: JwtAuthenticationFilter 加常量并替换组装点**

接口区内（`BEARER` 常量旁）：

```java
    /** authorities 前缀（filter 组装与登录侧剥前缀还原同源，M-6 魔数清理）。 */
    public static final String ROLE_PREFIX = "ROLE_";
```

`setAuthentication` 内：

```java
        var authorities = (roles == null ? List.<String>of() : roles).stream()
            .map(r -> new SimpleGrantedAuthority(ROLE_PREFIX + r)).toList();
```

- [x] **Step 6: AuthController.profile 用常量剥前缀（M-6）**

```java
        // authorities 为 ROLE_xxx（filter 组装），剥 ROLE_ 前缀还原角色编码（前缀常量与 filter 同源）
        m.put("roles", auth.getAuthorities().stream()
                .map(a -> a.getAuthority().substring(JwtAuthenticationFilter.ROLE_PREFIX.length())).toList());
```

- [x] **Step 7: SysUserMapper / SysMenuMapper 契约 javadoc（Task 14 遗嘱⑦）**

`SysUserMapper.java` 接口上方：

```java
/**
 * 用户 Mapper（Task 14 遗嘱⑦ 契约补注）。
 *
 * <p>selectByUsername 为手写 SQL：<b>不走 @TableLogic 自动注入</b>，deleted=0 必须保留在 SQL 中；
 * SELECT * 返回全列（含 password）——调用方必须经 DTO/脱敏出口，禁止实体直通 JSON（Task 14 ②）。
 */
```

`SysMenuMapper.java` 接口上方：

```java
/**
 * 菜单 Mapper（Task 14 遗嘱⑦ 契约补注）。
 *
 * <p>两条 @Select 均手写 JOIN：<b>不走 @TableLogic 自动注入</b>，deleted=0 / status=1 必须保留在
 * SQL 中；ORDER BY m.sort 为全局序非树内序（Task 14 ③），构树由 TreeBuilder 兜底；
 * m.perm IS NOT NULL 不滤空串——perm 空串会穿透 perms 集（当前 seed 零空串，维护期若引入
 * 空串必须改 SQL）；改动任一条 SQL 需同步核对 PermsLoader 两条查询与 route/perms 口径一致。
 */
```

- [x] **Step 8: `mvn test -pl modules/module-system -am -q`** —— 27 全绿（19+3 dict+5 tree）；再 `mvn test -pl framework/starter-security -am -q` 全绿（常量替换动作在 security 模块，需连带验证 JwtAuthenticationFilterTest）。
- [x] **Step 9: 定点 commit**

```powershell
git add openwater-server/modules/module-system/src/main/java/org/openwater/system/service/impl/DictServiceImpl.java openwater-server/modules/module-system/src/main/java/org/openwater/system/auth/AuthController.java openwater-server/modules/module-system/src/main/java/org/openwater/system/mapper/SysUserMapper.java openwater-server/modules/module-system/src/main/java/org/openwater/system/mapper/SysMenuMapper.java openwater-server/framework/starter-security/src/main/java/org/openwater/security/JwtAuthenticationFilter.java openwater-server/modules/module-system/src/test/java/org/openwater/system/tree/TreeBuilderTest.java openwater-server/modules/module-system/src/test/java/org/openwater/system/service/impl/DictServiceImplTest.java
git status --short   # staged 恰 7 文件
git commit -m "fix(system): dict patch hasText 口径(M-3) + TreeBuilder 单测 + ROLE_ 常量(M-6) + mapper 契约 javadoc"
```

- [x] **Step 10: PROGRESS 留痕（M-3/TreeBuilder/常量/javadoc 四项闭环声明）**，docs commit。

---

### Task 7: Gate——全量 verify + 运行级分型冒烟 + 债务修/延清账

**Files:**
- Modify: `docs/superpowers/plans/2026-10-17-openwater-phase1-PROGRESS.md`（gate 段 + 清账表）

- [x] **Step 1: `mvn clean verify`（openwater-server 根目录）**

预期（Gate 实测回写 2026-10-18）：BUILD SUCCESS，10/10 模块；测试 **100/100**（common 33 / starter-security 20 / starter-cache 7 / starter-web 9 / starter-data 3 / module-system 28；starter-job/starter-mq/server 0）。实测与原稿预期 99/99（module-system 27）的差异 = +1：Phase A 收口批 c6a72dc 落 password 守卫用例 1 → 100/28，实测一致。

- [x] **Step 2: 启动应用（Task 1 Step 3 同一管道），运行级分型矩阵**

| # | 操作 | 期望（HTTP 层 / body） |
|---|---|---|
| 1 | `curl.exe -s -i http://localhost:8080/api/system/auth/profile`（无 token） | **HTTP 401** + JSON `code=401` "暂未登录或token已过期" |
| 2 | 伪造 token 请求同端点 | HTTP 401 + 同上（无效 token 匿名化走 401 出口） |
| 3 | admin 登录 → `GET /api/system/auth/login`（带 token） | **HTTP 405** + body `code=405` "请求方式不支持" |
| 4 | operator 登录 → `DELETE /api/system/user/9999` | **HTTP 403** + JSON `code=403` "没有相关权限" |
| 5 | operator 连续 5 次错密 → 第 6 次登录 | **HTTP 429** + body `code=429` 锁定文案 |
| 6 | （不同 username）1 次错密登录 | HTTP 200 + body `code=500` 统一文案（业务级维持 200 回归证明） |
| 7 | admin 登录 | HTTP 200 code=200（链路健康） |

curl 示例（pwsh，注意 `curl.exe`）：

```powershell
curl.exe -s -i http://localhost:8080/api/system/auth/profile
curl.exe -s -i -X DELETE http://localhost:8080/api/system/user/9999 -H "Authorization: Bearer <operator-token>"
```

- [x] **Step 3: update_time 强制覆填运行级复证（D-S0-2）**

```powershell
# 1) 取种子字典行基线（id 现场取自查询，不得假设）
docker exec deploy-mysql-1 mysql -u"<U>" -p"<P>" openwater -e "SELECT id, create_time, update_time, version FROM t_sys_dict LIMIT 2;"
# 复查（同上用 docker exec -e MYSQL_PWD 口径，不落凭据）
# 2) admin PUT 字典（body.id 必填）
curl.exe -s -X PUT http://localhost:8080/api/system/dict -H "Authorization: Bearer <admin-token>" -H "Content-Type: application/json" -d '{\"id\":<id>,\"label\":\"查询前标签\"}'
# 3) 复查：update_time 相对 create_time 前移 + version 0→1
docker exec ... "SELECT update_time, version FROM t_sys_dict WHERE id=<id>;"
```
预期：update_time 非原值且晚于 create_time 的原值；version=1。

- [x] **Step 4: 停应用复核（进程零残留 + 8080 释放）**，同 Task 1 Step 3 口径。

- [x] **Step 5: PROGRESS 清账——追加 `## Phase ② Step 0 Gate` 与 `## Phase ② Step 0 债务清账（修/延/关裁决）`**

逐条裁决原文（控制者裁定，写入台账 Category：修=本步已修；延=CI 目标步骤；关=关闭/非缺陷）：

| 债务项 | 来源 | 处置 |
|---|---|---|
| idx_sys_user_dept 缺失 | T11 Minor① | **修**（Task 1/V3） |
| menu visible/status 列注释 | T11 Minor② | **修**（Task 4 SysMenu javadoc + Task 1/V3） |
| dict.value 反引号前瞻 | T13 ④ | **关**（非严格模式无碍，撞错再加 @TableField） |
| 子实体 toString 无基列 | T13 ⑤ | **关**（无消费面） |
| Mapper 契约 javadoc 缺 | T14 ⑦ | **修**（Task 6） |
| M-1 空用户名 500 | T15 M1 | **修**（Task 5，服务端防护 D-S0-3） |
| M-2 parseInt NFE | T15 M2 | **修**（Task 5） |
| M-5 测试盲区 | T15 M5 | **修**（Task 5） |
| M-6 substring(5) 魔数 | T15 M6 | **修**（Task 6，ROLE_PREFIX 常量） |
| I-1 SecurityContext 硬耦合 | T15 I-1 | **延**（→ Step 6 web 切换前统一 SecurityUtils + 契约测试） |
| I-2 record() 无降级 | T15 I-2 | **延**（→ Step 5 收口 hardening 时 try-catch） |
| I-3 last_login 静默 0 行 | T15 I-3 | **延**（→ Step 5，best-effort 口径不变） |
| I-4 防枚举 IP 限流 | T15 I-4 | **延**（→ Roadmap 安全板） |
| dict update 空串口径 | T16 ③ | **修**（Task 6，M-3） |
| 软删占 uk →500/不可复用 | T16 ④ | **延**（→ Step 1 asset 用户域建表时统一预热口径） |
| oper_log 同线程慢写 | T16 ⑤ | **延**（→ Step 5 MQ 化/hardening 批） |
| 角色改动 token 不失效 | T16 ⑦ | **延**（→ Step 6 权限热失效议题） |
| TreeBuilder 0 单测 | T16 ② | **修**（Task 6，5 case） |
| oper_log 链 0 单测 | T16 ① | **关-延**（smoke 实例证在案；aspect 单测随 Step 5 hardening 评估） |
| 403 空体/429 表层 200/405 兜 500 | T17 候选 | **修**（Task 2/3 分型出口） |
| dev 密码横幅 | T17 候选 | **修**（Task 1 exclude） |
| update_time 不前移 | T17 候选 | **修**（Task 4，D-S0-2） |
| baseline-on-migrate 休眠语义 | T11 Minor④ | **关-延**（Roadmap：首 release 前重判） |
| @DependsOnDatabaseInitialization | T11 Minor⑥ | **关**（现无启动期 DB 访问；出现时必须加） |
| MenuType JSON 数字通道 | T13 ① | **关**（name 通道已定，@JsonValue 不引入） |
| PasswordHashPrinter javadoc 措辞 | T15 Minor③ | **关**（无消费面，登记即可） |
| XFF 网关口径 | T15 M7 | **关-延**（Roadmap：网关部署期复核） |
| HTTP 协议面补齐（HttpMessageNotReadable→400 / MethodArgumentTypeMismatch→400 / HttpMediaTypeNotSupported→415 / NoResourceFound→404） | T2 quality S4 | **延**（→ Phase ② Step 2/6 web 集成前收口） |

- [x] **Step 6: plan 文件 checkbox 逐项勾选 + 定点 commit**

```powershell
git add docs/superpowers/plans/2026-10-17-openwater-phase2-step0-debt.md
git commit -m "docs: step0 plan checkboxes closed (gate 95/95 + 分型矩阵全绿)"
```

- [x] **Step 7: 收口报告（控制者）**：向用户汇报 Gate 全景 + Step 1（module-asset）spec 启动预告。

---

## Self-Review（控制者执行，完成后将本节结论写入 PROGRESS）

1. **Spec 覆盖**：对照 `specs/2026-10-17-openwater-phase2-decomposition.md` §4 基线 6 条（V3 / HTTP 分型 / update_time / module-system 小修 / yml 排除 / 债务清账）→ Task 1（V3+exclude）、Task 2+3（HTTP）、Task 4（覆填）、Task 5+6（小修+测试）、Task 7（清账）全覆盖。
2. **占位符扫描**：全文无 TBD/TODO/"适当处理"；所有代码块与现存签名核对（LoginServiceImpl 构造器 7 参、DictServiceImpl 构造器 1 参、Result.failed API、MP setFieldValByName(例外路径 hasSetter)）。
3. **类型一致性**：`SecurityJson.write(resp, int, Object)` 与两 handler 调用一致；`httpStatusOf` 与测试矩阵一致；`parseCount` 与 lock 检查一致；TreeBuilderTest 泛型 `(n -> n.id, n -> n.parentId, (p,c) -> p.children.add(c))` 与 `build(List<V>, Function<V,ID>, Function<V,ID>, BiConsumer<V,V>)` 一致。
4. **禁区核对**：V1/V2 未触碰；starter 改动均为本轮明确登记的局部修复（GlobalExceptionHandler 整文件重写带 javadoc 留痕、SecurityConfig 仅插入 exceptionHandling 块、MyMetaObjectHandler 仅 updateFill 方法替换）。
