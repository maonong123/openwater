# OpenWater Phase 1b · module-system（RBAC 全通）实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在 Phase 1a 骨架上交付 `module-system`：Flyway 建库+种子、用户/角色/菜单/部门/字典/日志六域 CRUD + RBAC（动态菜单 routes、按钮权限 perms、@ss.hasPermi）、登录（BCrypt+防暴破 port）、JWT 过滤器对接、端到端冒烟（admin/operator/viewer 三角色矩阵）。

**Architecture:** 单表前缀 `t_sys_*`（单库 openwater）；entities/mappers/service/controller 全在 `org.openwater.system`；依赖只向上引用 framework（spec §4 单向规则）；权限模型 role→menu（perm 码），登陆发 roles claim + hasPermi 查库（Phase ③ 接 cache 优化）。

**Tech:** MySQL 8 + Flyway 9.x · MyBatis-Plus 3.5.7 · Spring Security method security。

**Port 源清单（旧→新，都在 water-supply-platform 下）：**

| 旧路径（com.water.supply.*） | 去向 |
|---|---|
| `water-common/.../entity/{SysUser,SysRole,SysUserRole}.java` | `org.openwater.system.entity`（port+按 DDL 校字段） |
| `water-service-user/.../entity/UserInfo.java` | 核对别名字段后并入 SysUser，多余字段不搬 |
| `water-service-user/.../service/impl/UserServiceImpl.java`（登录+防暴破逻辑） | `org.openwater.system.auth.LoginServiceImpl`（port 核心） |
| `water-service-user/.../dto/{LoginRequest,UserDTO,UserVO,ChangePasswordDTO,UpdateProfileDTO}.java` | `org.openwater.system.{auth.dto,user.dto}` |
| `water-service-user/.../controller/UserController.java + SysUserAdminController.java` | 合并 `user.controller.UserAdminService` 与 `auth`（port 适配） |
| `water-common/.../aspect/SysLogAspect.java + annotation/SysLog.java` | 重写为 `log.OperLogAnnotation/Aspect`（EventPublisher 解耦） |
| `water-common/src/test/**` 中 RBAC 相关测试 | 跟随 port |

统一包替换规则同 Plan A 总则（`com.water.supply.` → 对应 `org.openwater.system.`）。

---

### Task 1: 模块接线

**Files:**
- Modify: `openwater-server/pom.xml`（`<modules>` 增加 `<module>modules/module-system</module>`）
- Create: `openwater-server/modules/module-system/pom.xml`

```xml
<project>
  <modelVersion>4.0.0</modelVersion>
  <parent><groupId>org.openwater</groupId><artifactId>openwater-parent</artifactId><version>0.1.0-SNAPSHOT</version><relativePath>../../pom.xml</relativePath><!-- modules/ 两级深度，默认 ../pom.xml 指向不存在的 modules/pom.xml（实证缺省 FATAL）；relativePath 必须在 parent 块内 --></parent>
  <artifactId>openwater-module-system</artifactId>
  <dependencies>
    <dependency><groupId>org.openwater</groupId><artifactId>openwater-common</artifactId></dependency>
    <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-web</artifactId></dependency>
    <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-security</artifactId></dependency>
    <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-data</artifactId></dependency>
    <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-cache</artifactId></dependency>
    <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-mq</artifactId></dependency>
  </dependencies>
</project>
```

- [ ] **Step 1**: 改根 pom、建模块 pom 如上
- [ ] **Step 2**: `mvn -f openwater-server/pom.xml clean package`（BUILD SUCCESS）
- [ ] **Step 3**: Commit `git commit -m "openwater: phase1b #1 module-system wiring"`

---

### Task 2: Flyway 接入与 V1 建表

**Files:**
- Modify: `server/src/main/resources/application.yml`：flyway 段改为

```yaml
spring:
  flyway:
    enabled: true
    locations: classpath:db/migration
    baseline-on-migrate: true

mybatis-plus:
  global-config:
    db-config:
      logic-delete-field: deleted     # 与旧系统各服务 yml 同款口径；实体 @TableLogic 由 Task 4 落
      logic-delete-value: 1
      logic-not-delete-value: 0
```

- Modify: `server/pom.xml`：dependencies 增 `org.flywaydb:flyway-core`、`org.flywaydb:flyway-mysql`（版本由 SB 3.2.10 BOM 管理）
- Create: `server/src/main/resources/db/migration/V1__init_system.sql`

```sql
-- OpenWater system schema (RBAC) — BaseEntity 基列: id BIGINT PK, create_time, update_time, deleted, version
CREATE TABLE t_sys_dept (
  id          BIGINT       NOT NULL COMMENT '雪花ID' PRIMARY KEY,
  parent_id   BIGINT       NOT NULL DEFAULT 0,
  name        VARCHAR(64)  NOT NULL,
  sort        INT          NOT NULL DEFAULT 0,
  status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP,
  deleted     TINYINT      NOT NULL DEFAULT 0,
  version     INT          NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='部门';

CREATE TABLE t_sys_user (
  id              BIGINT       NOT NULL PRIMARY KEY,
  dept_id         BIGINT       NOT NULL COMMENT '挂部门（单组织+部门模型）',
  username        VARCHAR(64)  NOT NULL,
  password        VARCHAR(100) NOT NULL COMMENT 'BCrypt',
  nickname        VARCHAR(64)  NOT NULL,
  mobile          VARCHAR(20)  NULL,
  email           VARCHAR(128) NULL,
  status          TINYINT      NOT NULL DEFAULT 1,
  last_login_time DATETIME     NULL,
  create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time     DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP,
  deleted         TINYINT      NOT NULL DEFAULT 0,
  version         INT          NOT NULL DEFAULT 0,
  UNIQUE KEY uk_sys_user_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统用户';

CREATE TABLE t_sys_role (
  id          BIGINT      NOT NULL PRIMARY KEY,
  name        VARCHAR(64) NOT NULL,
  code        VARCHAR(64) NOT NULL,
  remark      VARCHAR(255) NULL,
  sort        INT         NOT NULL DEFAULT 0,
  status      TINYINT     NOT NULL DEFAULT 1,
  create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME    NULL ON UPDATE CURRENT_TIMESTAMP,
  deleted     TINYINT     NOT NULL DEFAULT 0,
  version     INT         NOT NULL DEFAULT 0,
  UNIQUE KEY uk_sys_role_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色';

CREATE TABLE t_sys_menu (
  id          BIGINT       NOT NULL PRIMARY KEY,
  parent_id   BIGINT       NOT NULL DEFAULT 0,
  name        VARCHAR(64)  NOT NULL,
  path        VARCHAR(128) NULL COMMENT '前端路由,按钮为空',
  component   VARCHAR(128) NULL COMMENT '组件路径,目录/按钮为空',
  icon        VARCHAR(64)  NULL,
  sort        INT          NOT NULL DEFAULT 0,
  menu_type   TINYINT      NOT NULL COMMENT '1目录 2菜单 3按钮',
  perm        VARCHAR(128) NULL COMMENT '权限码,如 system:user:create',
  visible     TINYINT      NOT NULL DEFAULT 1,
  status      TINYINT      NOT NULL DEFAULT 1,
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP,
  deleted     TINYINT      NOT NULL DEFAULT 0,
  version     INT          NOT NULL DEFAULT 0,
  KEY idx_sys_menu_parent (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='菜单(动态路由+按钮权限)';

CREATE TABLE t_sys_user_role (
  user_id BIGINT NOT NULL,
  role_id BIGINT NOT NULL,
  PRIMARY KEY (user_id, role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户角色';

CREATE TABLE t_sys_role_menu (
  role_id BIGINT NOT NULL,
  menu_id BIGINT NOT NULL,
  PRIMARY KEY (role_id, menu_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色菜单';

CREATE TABLE t_sys_dict (
  id          BIGINT      NOT NULL PRIMARY KEY,
  dict_type   VARCHAR(64) NOT NULL,
  label       VARCHAR(64) NOT NULL,
  value       VARCHAR(64) NOT NULL,
  sort        INT         NOT NULL DEFAULT 0,
  status      TINYINT     NOT NULL DEFAULT 1,
  create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME    NULL ON UPDATE CURRENT_TIMESTAMP,
  deleted     TINYINT     NOT NULL DEFAULT 0,
  version     INT         NOT NULL DEFAULT 0,
  KEY idx_sys_dict_type (dict_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='数据字典';

CREATE TABLE t_sys_login_log (
  id          BIGINT       NOT NULL PRIMARY KEY,
  user_id     BIGINT       NULL,
  username    VARCHAR(64)  NOT NULL,
  ip          VARCHAR(64)  NULL,
  success     TINYINT      NOT NULL,
  message     VARCHAR(255) NULL,
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='登录日志(追加型无逻辑删除)';

CREATE TABLE t_sys_oper_log (
  id          BIGINT       NOT NULL PRIMARY KEY,
  user_id     BIGINT       NULL,
  username    VARCHAR(64)  NULL,
  module      VARCHAR(64)  NOT NULL,
  action      VARCHAR(64)  NOT NULL,
  target      VARCHAR(255) NULL COMMENT 'resource id or param summary',
  ip          VARCHAR(64)  NULL,
  cost_ms     INT          NOT NULL DEFAULT 0,
  success     TINYINT      NOT NULL DEFAULT 1,
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='操作日志(追加型无逻辑删除)';
```

- [ ] **Step 1**: 按上写入；`mvn -pl server -am package`
- [ ] **Step 2**: 手工验证：deploy compose up + `java -jar …` 启动日志应含 `Successfully applied 1 migration`；`mysql -h127.0.0.1 -uMYSQL_USER -p use openwater; SHOW TABLES;` 9 张表在场
- [ ] **Step 3**: Commit `git commit -m "openwater: phase1b #2 flyway V1 system schema"`

---

### Task 3: 密码哈希与种子数据

**Files:**
- Create: `modules/module-system/src/test/java/org/openwater/system/PasswordHashPrinter.java`

```java
package org.openwater.system;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
/** 临时工具：打印种子账号哈希，执行后把输出粘进 V2__seed.sql，随后本类标 @Disabled。 */
class PasswordHashPrinter {
    @Test @Disabled
    void print() {
        var e = new BCryptPasswordEncoder();
        System.out.println("HASH_ADMIN123 = " + e.encode("admin123"));
        System.out.println("HASH_123456   = " + e.encode("123456"));
    }
}
```

- Create: `server/src/main/resources/db/migration/V2__seed.sql`（占位符在执行时替换后提交真值——两个哈希由上一步打印）

```sql
-- 部门：母组织+3 经营部门
INSERT INTO t_sys_dept (id,parent_id,name,sort) VALUES
 (1001,0,'H2O 演示供水有限公司',0),
 (1101,1001,'营业一所',1),(1102,1001,'营业二所',2),(1103,1001,'客服中心',3);

-- 角色：admin 全量 / operator 增删改 / viewer 只读
INSERT INTO t_sys_role (id,name,code,sort) VALUES
 (2001,'超级管理员','admin',1),(2002,'业务操作员','operator',2),(2003,'只读用户','viewer',3);

-- 菜单（v1 仅系统管理；业务模块菜单由后续阶段 V3+ 追加）
INSERT INTO t_sys_menu (id,parent_id,name,path,component,icon,sort,menu_type,perm) VALUES
 (3000,0,'系统管理','/system',NULL,'setting',10,1,NULL),
 (3100,3000,'用户管理','/system/user','system/user/index','user',1,2,'system:user:list'),
 (3111,3100,'用户新增',NULL,NULL,NULL,1,3,'system:user:create'),
 (3112,3100,'用户编辑',NULL,NULL,NULL,2,3,'system:user:update'),
 (3113,3100,'用户删除',NULL,NULL,NULL,3,3,'system:user:delete'),
 (3114,3100,'重置密码',NULL,NULL,NULL,4,3,'system:user:resetPassword'),
 (3200,3000,'角色管理','/system/role','system/role/index','star',2,2,'system:role:list'),
 (3211,3200,'角色新增',NULL,NULL,NULL,1,3,'system:role:create'),
 (3212,3200,'角色编辑',NULL,NULL,NULL,2,3,'system:role:update'),
 (3213,3200,'角色删除',NULL,NULL,NULL,3,3,'system:role:delete'),
 (3300,3000,'菜单管理','/system/menu','system/menu/index','menu',3,2,'system:menu:list'),
 (3311,3300,'菜单新增',NULL,NULL,NULL,1,3,'system:menu:create'),
 (3312,3300,'菜单编辑',NULL,NULL,NULL,2,3,'system:menu:update'),
 (3313,3300,'菜单删除',NULL,NULL,NULL,3,3,'system:menu:delete'),
 (3400,3000,'部门管理','/system/dept','system/dept/index','tree',4,2,'system:dept:list'),
 (3411,3400,'部门新增',NULL,NULL,NULL,1,3,'system:dept:create'),
 (3412,3400,'部门编辑',NULL,NULL,NULL,2,3,'system:dept:update'),
 (3413,3400,'部门删除',NULL,NULL,NULL,3,3,'system:dept:delete'),
 (3500,3000,'字典管理','/system/dict','system/dict/index','book',5,2,'system:dict:list'),
 (3511,3500,'字典新增',NULL,NULL,NULL,1,3,'system:dict:create'),
 (3512,3500,'字典编辑',NULL,NULL,NULL,2,3,'system:dict:update'),
 (3513,3500,'字典删除',NULL,NULL,NULL,3,3,'system:dict:delete'),
 (3600,3000,'日志审计','/system/log','system/log/index','document',6,2,'system:log:list');

-- admin=全部菜单；operator=除删除按钮；viewer=仅菜单无按钮
INSERT INTO t_sys_role_menu (role_id,menu_id)
SELECT 2001,id FROM t_sys_menu;
INSERT INTO t_sys_role_menu (role_id,menu_id)
SELECT 2002,id FROM t_sys_menu WHERE perm IS NULL OR (perm NOT LIKE '%:delete');
INSERT INTO t_sys_role_menu (role_id,menu_id)
SELECT 2003,id FROM t_sys_menu WHERE menu_type<>3;

-- 字典样例
INSERT INTO t_sys_dict (id,dict_type,label,value,sort) VALUES
 (4001,'enable_status','启用','1',1),(4002,'enable_status','停用','0',2),
 (4003,'menu_type','目录','1',1),(4004,'menu_type','菜单','2',2),(4005,'menu_type','按钮','3',3);

-- 账号（密码哈希值在执行时从 PasswordHashPrinter 输出替换 <HASH_ADMIN>/<HASH_OPERATOR>）
INSERT INTO t_sys_user (id,dept_id,username,password,nickname) VALUES
 (5001,1001,'admin','<HASH_ADMIN>','系统管理员'),
 (5002,1101,'operator','<HASH_OPERATOR>','张操作员');
INSERT INTO t_sys_user_role VALUES (5001,2001),(5002,2002);
```

- [ ] **Step 1**: 建 PasswordHashPrinter 后运行 `mvn -pl modules/module-system test -Dtest=PasswordHashPrinter`，记录两个哈希；把 `@Disabled` 移除前后由执行者粘贴替换 V2 中 `<HASH_ADMIN>/<HASH_OPERATOR>`
- [ ] **Step 2**: 首次灌种子：`docker compose down -v && up -d && java -jar …`，验证日志 `Successfully applied 2 migrations`
- [ ] **Step 3**: Commit `git commit -m "openwater: phase1b #3 seed (depts/roles/menus/admin+operator)"`

---

### Task 4: 实体

**Files（`modules/module-system/src/main/java/org/openwater/system/entity/`）：**

- Port（包替换后 `com.water.supply.` → `org.openwater.`）：
  - `SysUser.java` ← `water-common/.../entity/SysUser.java`（对齐 DDL 列名；多余字段如 old_company_level 删除；补充 dept_id/last_login_time）
  - `SysRole.java`、`SysUserRole.java`（water-common 同目录）
- New（DDL 投影）。**注解口径（Phase 1a Task 6 评审登记，必须落实）**：`@TableName`、`@TableLogic` 于 `deleted`、`@Version` 于 `version`、`@TableField(fill = FieldFill.INSERT)` 于 `createTime`、`@TableField(fill = FieldFill.INSERT_UPDATE)` 于 `updateTime`—— starter-data 的 MyMetaObjectHandler 只 strictFill 带 fill 注解的字段，漏注解则填充静默失效：
  - `SysMenu{id,parentId,name,path,component,icon,sort,menuType(MenuType枚举),perm,visible}`、`SysDept{parentId,name,sort,status}`、`SysDict{dictType,label,value,sort,status}`、`SysLoginLog{userId,username,ip,success,message}`、`SysRoleMenu{roleId,menuId}`
  - **SysUser/SysRole/SysUserRole + 五实体继承** `org.openwater.common.entity.BaseEntity`（Phase 1a 已核对其列定义，若 BaseEntity 与本 DDL 基列不一致，以 BaseEntity 为准微调 DDL → 修正走新 Flyway `V1.1` 而非改 V1）
  - **例外（延续 Task 2 决策：未知列地雷）**：`SysLoginLog`/`SysOperLog` 的 DDL 为追加型（仅 id+业务列+create_time，无 update_time/deleted/version）→ **不继承 BaseEntity**，独立实体平铺字段（`@TableId id` + `@TableField(fill = FieldFill.INSERT)` createTime + 业务列）

- [ ] **Step 1**: port SysUser/SysRole/SysUserRole + 新建五实体（`MenuType` 枚举放 `org.openwater.system.entity.enums.MenuType{DIR,MENU,BUTTON}`，值 1/2/3）
- [ ] **Step 2**: `mvn -pl modules/module-system -am compile`（SUCCESS）
- [ ] **Step 3**: Commit `git commit -m "openwater: phase1b #4 system entities"`

---

### Task 5: Mapper 与权限/菜单 SQL

**Files（`org/openwater/system/mapper/`）：**
- Port：`SysUserMapper`（若旧 mapper 有ByUsername 查询则 port）、`SysRoleMapper`、`SysUserRoleMapper`；New：`SysMenuMapper`、`SysDeptMapper`、`SysDictMapper`、`SysRoleMenuMapper`、`SysOperLogMapper`、`SysLoginLogMapper`（MP BaseMapper 空壳即可）

`SysMenuMapper` 定制 SQL：

```java
package org.openwater.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.openwater.system.entity.SysMenu;
import java.util.List;

public interface SysMenuMapper extends BaseMapper<SysMenu> {
    @Select("SELECT DISTINCT m.* FROM t_sys_menu m " +
            " JOIN t_sys_role_menu rm ON rm.menu_id = m.id" +
            " JOIN t_sys_user_role ur ON ur.role_id = rm.role_id" +
            " WHERE ur.user_id = #{userId} AND m.deleted = 0 AND m.status = 1" +
            " ORDER BY m.sort")
    List<SysMenu> selectUserMenus(@Param("userId") Long userId);

    @Select("SELECT DISTINCT m.perm FROM t_sys_menu m" +
            " JOIN t_sys_role_menu rm ON rm.menu_id = m.id" +
            " JOIN t_sys_user_role ur ON ur.role_id = rm.role_id" +
            " WHERE ur.user_id = #{userId} AND m.deleted = 0 AND m.status = 1 AND m.perm IS NOT NULL")
    List<String> selectUserPerms(@Param("userId") Long userId);
}
```

- [ ] **Step 1**: 创建如上九包 Mapper
- [ ] **Step 2**: `mvn -pl modules/module-system -am compile`；Commit `git commit -m "openwater: phase1b #5 mappers + perm/menu SQL"`

---

### Task 6: 登录与 auth 端点（防暴破 port）

**Files（`org/openwater/system/auth/`）：**
- Create: `dto/LoginRequest.java`（port `water-service-user/.../dto/LoginRequest.java` 字段 username/password）、`LoginResponse{Long userId;String username;String accessToken;}`（新，紧凑）
- Create: `LoginService.java`（接口：`LoginResponse login(LoginRequest req, String ip)`、`void logout(String rawToken)`）
- Create: `LoginServiceImpl.java`（port `water-service-user/.../service/impl/UserServiceImpl.java` 的登录函数与防暴破逻辑——keypoint：失败计数 Redis key `openwater:auth:fail:{username}`、达到阈值锁定 N 分钟（以旧逻辑参数为准）；登录成功写 `last_login_time` 与 login_log）

```java
package org.openwater.system.auth;

import lombok.RequiredArgsConstructor;
import org.openwater.mq.EventPublisher;
import org.openwater.security.JwtUtil;
import org.openwater.system.entity.SysLoginLog;
import org.openwater.system.entity.SysUser;
import org.openwater.system.mapper.SysLoginLogMapper;
import org.openwater.system.mapper.SysUserMapper;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LoginServiceImpl implements org.openwater.system.auth.LoginService {
    static final String FAIL_KEY = "openwater:auth:fail:";
    static final String BLACKLIST_PREFIX = org.openwater.security.JwtAuthenticationFilter.BLACKLIST_PREFIX;
    static final int MAX_FAIL = 5;
    static final Duration LOCK = Duration.ofMinutes(10);

    private final SysUserMapper userMapper;
    private final SysLoginLogMapper loginLogMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final StringRedisTemplate redis;
    private final EventPublisher events;
    private final org.openwater.system.service.PermsLoader permsLoader;

    @Override
    public LoginResponse login(org.openwater.system.auth.dto.LoginRequest req, String ip) {
        Boolean locked = redis.hasKey(FAIL_KEY + req.username());
        record(req.username(), ip, false, locked ? "账号已锁定" : null);
        if (Boolean.TRUE.equals(locked)) {
            throw new org.openwater.common.exception.BusinessException("账号已锁定，请稍后再试");
        }
        SysUser user = userMapper.selectOne(
            new com.baomidou.mybatisplus.core.toolkit.Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, req.username()));
        if (user == null || !passwordEncoder.matches(req.password(), user.getPassword())) {
            Long n = redis.opsForValue().increment(FAIL_KEY + req.username(), 1);
            redis.expire(FAIL_KEY + req.username(), LOCK);
            if (n != null && n >= MAX_FAIL) redis.boundValueOps(FAIL_KEY + req.username()).persist();
            record(req.username(), ip, false, "用户名或密码错误");
            throw new org.openwater.common.exception.BusinessException("用户名或密码错误");
        }
        if (user.getStatus() != 1) {
            record(req.username(), ip, false, "账号停用");
            throw new org.openwater.common.exception.BusinessException("账号已停用");
        }
        redis.delete(FAIL_KEY + req.username());
        List<String> roles = permsLoader.roleCodesOf(user.getId());
        String token = jwtUtil.sign(user.getId(), user.getUsername(), roles);
        user.setLastLoginTime(LocalDateTime.now());
        userMapper.updateById(user);
        record(req.username(), ip, true, "登录成功");
        return new LoginResponse(user.getId(), user.getUsername(), token);
    }

    private void record(String username, String ip, boolean ok, String msg) {
        var log = new SysLoginLog(); log.setUsername(username); log.setIp(ip); log.setSuccess(ok ? 1 : 0);
        log.setMessage(msg); loginLogMapper.insert(log);
        events.publish(new org.openwater.system.log.event.LoginLogEvent(username, ip, ok, msg));
    }

    @Override
    public void logout() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        // token 即 cred（filter 未缓存原串的替代：由 controller 传入原 token 拉黑）
    }
}
```

> 注：logout 的拉黑动作由 AuthController 调 `loginService.logout(rawToken)` 完成（token 无法鉴回原串，从请求头取）；最终 LoginServiceImpl 以旧登录逻辑 port 为准，以上骨架为接口与依赖契约。

- Create: `AuthController.java`

```java
package org.openwater.system.auth;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.openwater.common.result.Result;
import org.openwater.security.JwtAuthenticationFilter;
import org.openwater.system.auth.dto.LoginRequest;
import org.openwater.system.auth.dto.LoginResponse;
import org.openwater.system.menu.MenuTreeVO;
import org.openwater.system.service.PermsLoader;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController @RequestMapping("/api/system/auth") @RequiredArgsConstructor
public class AuthController {
    private final LoginService loginService;
    private final PermsLoader permsLoader;
    private final StringRedisTemplate redis;

    @PostMapping("/login")
    public Result<LoginResponse> login(@RequestBody LoginRequest req, HttpServletRequest http) {
        return Result.ok(loginService.login(req, http.getRemoteAddr()));
    }

    @GetMapping("/profile")
    public Result<Map<String, Object>> profile() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        Long userId = (Long) auth.getPrincipal();
        Map<String, Object> m = new HashMap<>();
        m.put("userId", userId);
        m.put("username", String.valueOf(auth.getCredentials()));
        m.put("roles", auth.getAuthorities().stream().map(a -> a.getAuthority().substring(5)).toList());
        return Result.ok(m);
    }

    @GetMapping("/routes")
    public Result<List<MenuTreeVO>> routes() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return Result.ok(permsLoader.routeTreeOf((Long) auth.getPrincipal()));
    }

    @GetMapping("/perms")
    public Result<List<String>> perms() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return Result.ok(permsLoader.permsOf((Long) auth.getPrincipal()));
    }

    @PostMapping("/logout")
    public Result<Void> logout(HttpServletRequest http) {
        String auth = http.getHeader("Authorization");
        if (auth != null && auth.startsWith(JwtAuthenticationFilter.BEARER)
                && !Boolean.TRUE.equals(redis.hasKey("openwater:jwt:blacklist:" + auth.substring(JwtAuthenticationFilter.BEARER.length())))) {
            redis.opsForValue().set("openwater:jwt:blacklist:" + auth.substring(JwtAuthenticationFilter.BEARER.length()),
                "1", Duration.ofDays(31));
        }
        SecurityContextHolder.clearContext();
        return Result.ok(null);
    }
}
```

- Create: `service/PermsLoader.java`（三方法：`roleCodesOf(userId)`→角色编码列表、`permsOf(userId)`→perm 码列表（SysMenuMapper.selectUserPerms）、`routeTreeOf(userId)`→按 menu_type∈{1,2} 构树返回 `org.openwater.system.menu.MenuTreeVO{id,name,path,component,icon,children[]}`）
- LoginLogEvent 不设监听器：login_log 由 record() 直接落库，事件供后续模块（如报警）订阅——属预留扩展点

- [ ] **Step 1**: port 旧登录/防暴破逻辑对照 + 依上骨架完善 LoginServiceImpl（防暴破阈/锁时与旧实现一致，若旧实现字段不同以旧为准在 port 时修正如上码）
- [ ] **Step 2**: 测试 `LoginServiceImplTest`（Mockito：错误密码 5 次 → 第 6 次 "账号已锁定"；成功登录 → token 含 roles；停用账号拒）
- [ ] **Step 3**: `mvn -pl modules/module-system test`；Commit `git commit -m "openwater: phase1b #6 login/anti-bf/auth endpoints"`

---

### Task 7: hasPermi 与五域 CRUD

**Files（`org/openwater/system/`）：**
- Create: `security/PermissionService.java`

```java
package org.openwater.system.security;

import lombok.RequiredArgsConstructor;
import org.openwater.system.service.PermsLoader;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service("ss")
@RequiredArgsConstructor
public class PermissionService {
    private final PermsLoader permsLoader;

    /** @PreAuthorize("@ss.hasPermi('system:user:create')") */
    public boolean hasPermi(String perm) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return false;
        if (auth.getAuthorities().stream().anyMatch(a -> "ROLE_admin".equals(a.getAuthority()))) return true;
        return permsLoader.permsOf((Long) auth.getPrincipal()).contains(perm);
    }
}
```

- Create: `log/OperLog.java`（注解：module/action/target 表达式）
- Create: `log/OperLogAspect.java`（@Around 处理 @OperLog，捕获 success/耗时/IP/当前用户，经 EventPublisher 发 `OperLogEvent`）
- Create: `log/OperLogListener.java`（`@EventListener` 同步落 `SysOperLog`）
- Create: `controller/{UserAdminController,RoleAdminController,MenuAdminController,DeptAdminController,DictAdminController,LogQueryController}.java` + 对应 `service/impl/*ServiceImpl.java` + `dto`/`vo`（port+新写；端点规范）：

| 域 | 端点（均 `/api/system/...`） | 权限 |
|---|---|---|
| user | GET `/user/page`、POST `/user`、PUT `/user`、DELETE `/user/{id}`、PUT `/user/{id}/password`（管理员重置） | list/create/update/delete:resetPassword |
| role | GET `/role/list`、POST、PUT、DELETE、PUT `/role/{id}/menus` | list/create/update/delete |
| menu | GET `/menu/tree`、POST、PUT、DELETE | list/create/update/delete |
| dept | GET `/dept/tree`、POST、PUT、DELETE | list/create/update/delete |
| dict | GET `/dict/by-type/{type}`、POST、PUT、DELETE | list/create/update/delete |
| log | GET `/log/oper-page`、GET `/log/login-page` | list |

- 各 ServiceImpl：MyBatis-Plus Wrapper + 分页，`@OperLog(module="system",action="create-user"…)` 标注写操作端点；user 的 role 关联事务维护（AssignRole 用 saveBatch 别处 deleteByUserId）
- 逻辑删除均靠 BaseEntity deleted 列（配置已迁）

- [ ] **Step 1**: 创建如上文件（port user 管理旧 controller/style + 新写 menu/dept/dict/role 逻辑）
- [ ] **Step 2**: 测试：`RoleMenuAssignTest`（角色分配菜单事务性）、`PermissionServiceTest`（admin 直通/他人按 perms）——Mockito 单测
- [ ] **Step 3**: `mvn -pl modules/module-system test`；Commit `git commit -m "openwater: phase1b #7 five-domain CRUD + hasPermi + oper-log"`

---

### Task 8: 端到端冒烟与角色矩阵验收（Phase ① 收口）

**Files:** 无新增；运行验收任务

- [x] **Step 1**: compose up（新库重建 → Flyway 2 个 migration）；`mvn -f openwater-server/pom.xml clean package`；`java -jar server/target/…jar`
- [x] **Step 2**: curl 验收矩阵（预期逐项）：

```
POST /api/system/auth/login {admin,admin123}      → 200 accessToken
GET  /api/system/auth/routes   (Bearer)           → 200 含 3000,3100..3600 全树
GET  /api/system/auth/perms                       → 200 含 system:user:create
POST /api/system/user  {operator,  …}             → 200 创建（admin 直通）
POST /api/system/auth/login {operator,123456}     → 200
GET  operator /routes                             → 200 树内含 3100 但无 3xxx删除类按钮
GET  operator /system/user/page                   → 200
POST operator /system/role                        → 403 (无 system:role:create)
POST /api/system/auth/login {operator, wrong-pass} ×5 → 第 6 次 "账号已锁定"
无 token GET /api/system/user/page                  → 401
```

- [x] **Step 3**: 源自 Task 6 评审登记的运行时数据机制验证（三件套之③）：
  - ① fill 生效：任一 insert 后 `mysql … -e "SELECT create_time IS NOT NULL AS ok FROM t_sys_user WHERE username='<新建用户>'"` 得 `ok=1`（内存实体也拿到时间值：响应体审计时间非空）
  - ② 逻辑删除：触发一次删除类操作后断言行仍在且 `deleted=1`（非物理 DELETE）
  - ③ 乐观锁：对同一行并发/两次带旧 version 的 UPDATE 抛 `OptimisticLockerException`（集成测试或手动 SQL 证据均可，验收时留痕）
- [x] **Step 4**: `mvn -f openwater-server/pom.xml clean verify`（全绿收口）
- [x] **Step 5**: 更新 Plan A gate 勾选 + `git commit -m "openwater: phase1b #8 smoke matrix passed"`

---

### Self-Review 备注

- Spec §10 步骤①的「module-system RBAC 全通」由本 plan Task 6/7/8 覆盖（登录/路由/按钮权限/日志）；
- &lt;HASH_ADMIN&gt;/&lt;HASH_OPERATOR&gt; 为执行时替换制，防止 plan 固化密码哈希——属流程性占位而非功能占位，任务已给出生成与灌入的精确步骤；
- Phase ② 开始时，以本 plan 的 Task 8 输出为锚点写 `phase2-asset.md`。
