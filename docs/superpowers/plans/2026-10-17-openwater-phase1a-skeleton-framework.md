# OpenWater Phase 1a · 骨架与 Framework 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 建立 `openwater-server/` Maven 多模块骨架：root POM + openwater-common + 6 个 framework starter + 可启动的 server（MySQL+Redis 上 /actuator/health 为 UP）。

**Architecture:** 模块化单体（spec §4）：`server → starter-* → openwater-common` 单向依赖；starter 内只放技术配置类（单应用直接被 server 组件扫描，不使用 spring.factories 自动装配）。业务代码 0 行——业务进 Phase 1b（module-system）。

**Tech Stack:** Java 17 · Spring Boot 3.2.10 · Spring Security 6.2 · MyBatis-Plus 3.5.7 · jjwt 0.12.6 · Redisson 3.27.2 · Knife4j 4.5.0 · MySQL 8 · Redis。

**移植总则（每个 port 任务都适用）：**

旧源码全部在 `water-supply-platform/` 下，包根 `com.water.supply`（water-common 清单已在 spec 探查确认）。移植 = 复制文件到新路径后做机械替换，**不改逻辑**：

| 旧包 | 新包 | 说明 |
|---|---|---|
| com.water.supply.*（common 通用部分） | org.openwater.common.* | Result/异常/BaseEntity/常量 |
| com.water.supply.config.*（Jackson/MP/Redis/Redisson） | org.openwater.web/org.openwater.data/org.openwater.cache.* | 按载体 starter 拆 |
| com.water.supply.security.JwtUtil / SecretValidator | org.openwater.security.* | 逻辑保留，`water.jwt.secret` → `openwater.jwt.secret` |
| com.water.supply.lock.* | org.openwater.cache.lock.* | RedisLock 注解+切面 |
| com.water.supply.feign.* / KafkaTopicConstants / CompanyLevelEnum / DataSyncStatusEnum / SaTokenConfig / AuthInterceptor / RequireRoles* / InternalApi / WebAuthAutoConfiguration | **不移植** | spec §5 砍掉清单 |
| test/java 下对应测试类 | 同包新路径 | 跟随被 port 的类一起迁移 |

各 starter pom 的公共模板（仅换 artifactId；parent 无——全部用根 POM dependencyManagement）：

```xml
<project>
  <modelVersion>4.0.0</modelVersion>
  <parent>
    <groupId>org.openwater</groupId>
    <artifactId>openwater-parent</artifactId>
    <version>0.1.0-SNAPSHOT</version>
  </parent>
  <artifactId>openwater-starter-web</artifactId>
  <!-- 依 starter 置换 artifactId = openwater-common / openwater-starter-* -->
  <dependencies>…（见各任务）</dependencies>
</project>
```

---

### Task 1: 仓库骨架与根 POM

**Files:**
- Create: `openwater-server/pom.xml`
- Create: `openwater-server/.gitignore`
- Create: `openwater-server/framework/openwater-common/pom.xml`（空壳占位结构，类在 Task 2 迁入）
- Create: `openwater-server/framework/{starter-web,starter-security,starter-data,starter-cache,starter-job,starter-mq}/pom.xml`（六个空壳，结构同上模板）
- Create: `openwater-server/server/pom.xml`（空壳）

- [ ] **Step 1: 写根 POM**（`openwater-server/pom.xml`，完整内容如下）

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <groupId>org.openwater</groupId>
  <artifactId>openwater-parent</artifactId>
  <version>0.1.0-SNAPSHOT</version>
  <packaging>pom</packaging>
  <name>OpenWater</name>
  <description>Open-source water utility billing & customer-service platform (模块化单体).</description>

  <properties>
    <java.version>17</java.version>
    <maven.compiler.source>17</maven.compiler.source>
    <maven.compiler.target>17</maven.compiler.target>
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
    <spring-boot.version>3.2.10</spring-boot.version>
    <mybatis-plus.version>3.5.7</mybatis-plus.version>
    <redisson.version>3.27.2</redisson.version>
    <jjwt.version>0.12.6</jjwt.version>
    <knife4j.version>4.5.0</knife4j.version>
    <hutool.version>5.8.32</hutool.version>
    <xxl-job.version>2.4.1</xxl-job.version>
  </properties>

  <dependencyManagement>
    <dependencies>
      <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-dependencies</artifactId>
        <version>${spring-boot.version}</version>
        <type>pom</type>
        <scope>import</scope>
      </dependency>
      <dependency><groupId>com.baomidou</groupId><artifactId>mybatis-plus-spring-boot3-starter</artifactId><version>${mybatis-plus.version}</version></dependency>
      <dependency><groupId>org.redisson</groupId><artifactId>redisson-spring-boot-starter</artifactId><version>${redisson.version}</version></dependency>
      <dependency><groupId>io.jsonwebtoken</groupId><artifactId>jjwt-api</artifactId><version>${jjwt.version}</version></dependency>
      <dependency><groupId>io.jsonwebtoken</groupId><artifactId>jjwt-impl</artifactId><version>${jjwt.version}</version><scope>runtime</scope></dependency>
      <dependency><groupId>io.jsonwebtoken</groupId><artifactId>jjwt-jackson</artifactId><version>${jjwt.version}</version><scope>runtime</scope></dependency>
      <dependency><groupId>com.github.xiaoymin</groupId><artifactId>knife4j-openapi3-jakarta-spring-boot-starter</artifactId><version>${knife4j.version}</version></dependency>
      <dependency><groupId>cn.hutool</groupId><artifactId>hutool-core</artifactId><version>${hutool.version}</version></dependency>
      <dependency><groupId>com.xuxueli</groupId><artifactId>xxl-job-core</artifactId><version>${xxl-job.version}</version><scope>provided</scope></dependency>
      <!-- 内部模块（供下游依赖声明使用） -->
      <dependency><groupId>org.openwater</groupId><artifactId>openwater-common</artifactId><version>${project.version}</version></dependency>
      <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-web</artifactId><version>${project.version}</version></dependency>
      <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-security</artifactId><version>${project.version}</version></dependency>
      <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-data</artifactId><version>${project.version}</version></dependency>
      <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-cache</artifactId><version>${project.version}</version></dependency>
      <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-job</artifactId><version>${project.version}</version></dependency>
      <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-mq</artifactId><version>${project.version}</version></dependency>
    </dependencies>
  </dependencyManagement>

  <modules>
    <module>framework/openwater-common</module>
    <module>framework/starter-web</module>
    <module>framework/starter-security</module>
    <module>framework/starter-data</module>
    <module>framework/starter-cache</module>
    <module>framework/starter-job</module>
    <module>framework/starter-mq</module>
    <module>server</module>
  </modules>
  <!-- Phase 1b 在此处追加 <module>modules/module-system</module> -->
</project>
```

- [ ] **Step 2: `.gitignore`**（`openwater-server/.gitignore`）

```
target/
*.class
*.log
.idea/
*.iml
.vscode/
.DS_Store
```

- [ ] **Step 3: 生成九个模块 pom**（按上方模板，artifactId 分别 `openwater-common`、`openwater-starter-web`…`openwater-starter-mq`、`openwater-server`；此刻 dependencies 一律留空注释 `<!-- filled in Task N -->`，仅 openwater-server 含自身 spring-boot-maven-plugin 配置见 Task 9）
- [ ] **Step 4: 编译验收** `mvn -f openwater-server/pom.xml clean package`（预期：BUILD SUCCESS，含空模块）
- [ ] **Step 5: Commit** `git add openwater-server && git commit -m "openwater: phase1a #1 module skeleton + root BOM"`

---

### Task 2: openwater-common（内核 port）

**Files:**
- Modify: `openwater-server/framework/openwater-common/pom.xml`（dependencies：hutool-core、lombok provided、spring-web? 不需——纯 POJO 目标，仅 hutool+jackson 用于 BaseEntity 无？BaseEntity 仅注解。最终依赖：`cn.hutool:hutool-core`）
- Create: `openwater-server/framework/openwater-common/src/main/java/org/openwater/common/result/{Result.java,ResultCode.java,ResultJson.java,PageResult.java}` ← port 自 `water-supply-platform/water-common/src/main/java/com/water/supply/result/{Result.java,ResultCode.java,ResultJson.java,PageResult.java}`
- Create: `.../org/openwater/common/exception/BusinessException.java` ← port 自 `water-supply-platform/water-common/src/main/java/com/water/supply/exception/BusinessException.java`
- Create: `.../org/openwater/common/constant/RedisKeyConstants.java` ← port 自同路径 `constant/RedisKeyConstants.java`，**删去 Kafka/数据同步/公司层级相关常量**（Phase 2+ 用不到即删，不留死码）
- Create: `.../org/openwater/common/entity/BaseEntity.java` ← port 自 `entity/BaseEntity.java`（校验其字段：id、createTime、updateTime、deleted、version——与新表 DDL 对齐）
- Create: 测试：`src/test/java/org/openwater/common/**` ← port 自 `water-supply-platform/water-common/src/test/java/com/water/supply/**` 中属于上述类的测试（Result/PageResult/BaseEntity/BusinessException）

- [ ] **Step 1: 复制上述八个旧文件到新路径**，全文件执行 rename：`package com.water.supply.` → `package org.openwater.common.`；`import com.water.supply.` → `import org.openwater.common.`
- [ ] **Step 2: RedisKeyConstants 删项**：删除 `KAFKA_*`、`DATA_SYNC_*`、`COMPANY_*` 类常量与其注释段
- [ ] **Step 3: pom 补依赖**：`cn.hutool:hutool-core`；`org.projectlombok:lombok` scope provided；测试 `org.springframework.boot:spring-boot-starter-test` scope test
- [ ] **Step 4: 测试** `mvn -pl framework/openwater-common test`（预期：移植测试全绿；若旧测试引用已删除的常量→同步修剪用例，此为验证性变更不是逻辑变更）
- [ ] **Step 5: Commit** `git add -A framework/openwater-common && git commit -m "openwater: phase1a #2 port common kernel (Result/Page/BaseEntity/RedisKeys)"`

---

### Task 3: starter-web（Jackson 雪花ID→String + 全局异常 + OpenAPI）

**Files:**
- Modify: `starter-web/pom.xml`（dependencies：spring-boot-starter-web、openwater-common、knife4j-openapi3-jakarta-spring-boot-starter、jackson）
- Create: `.../org/openwater/web/config/JacksonConfig.java` ← port 自 `water-common/.../config/JacksonConfig.java`（Long→String 定制保留）
- Create: `.../org/openwater/web/advice/GlobalExceptionHandler.java` ← port 自 `water-common/.../exception/GlobalExceptionHandler.java`（其 import 的 BusinessException/Result 随 Task 2 新包）
- Create: `.../org/openwater/web/config/OpenApiConfig.java`（新版， fullname/banner 走 yml）

```java
package org.openwater.web.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {
    @Bean
    public OpenAPI openwaterOpenApi() {
        return new OpenAPI().info(new Info()
            .title("OpenWater API")
            .description("开源水务收费管理系统 · 模块化单体")
            .version("0.1.0"));
    }
}
```

- [ ] **Step 1-3: port 与新建如上；ExceptionTypes 无需手工补偿（旧 handler 已完备）**
- [ ] **Step 4: 编译** `mvn -pl framework/starter-web -am package`
- [ ] **Step 5: Commit** `git commit -m "openwater: phase1a #3 starter-web (jackson/global-exception/openapi)"`

---

### Task 4: starter-security（Spring Security 6 + JWT + 防暴破）

**Files:**
- Modify: `starter-security/pom.xml`（dependencies：spring-boot-starter-web、spring-boot-starter-security、jjwt-api/impl/jackson、openwater-common、starter-cache[Task 5]、validation）
- Create: `.../org/openwater/security/JwtProperties.java`

```java
package org.openwater.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Validated
@ConfigurationProperties(prefix = "openwater.jwt")
public class JwtProperties {
    /** HS256 密钥，>=32 chars，来源环境变量 WATER_JWT_SECRET，必填 */
    @NotBlank
    private String secret;
    private String issuer = "openwater";
    /** 单 token 有效期（旧系统 30 天，port 保真；改短属未来版本决策） */
    private long expireDays = 30;
}
```

- Create: `.../org/openwater/security/JwtUtil.java`（port 自 `water-common/.../security/JwtUtil.java` 并升级 properties 注入 + roles claim）

```java
package org.openwater.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

@RequiredArgsConstructor
public class JwtUtil {
    private final JwtProperties props;

    private SecretKey key() {
        return Keys.hmacShaKeyFor(props.getSecret().getBytes(StandardCharsets.UTF_8));
    }

    public String sign(Long userId, String username, List<String> roleCodes) {
        var b = Jwts.builder()
            .subject(String.valueOf(userId))
            .claim("username", username)
            .claim("roles", roleCodes)
            .issuer(props.getIssuer())
            .issuedAt(new Date())
            .expiration(new Date(System.currentTimeMillis() + props.getExpireDays() * 86_400_000L));
        return b.signWith(key(), Jwts.SIG.HS256).compact();
    }

    public Claims verify(String token) {
        return Jwts.parser().verifyWith(key()).requireIssuer(props.getIssuer())
            .build().parseSignedClaims(token).getPayload();
    }
}
```

- Create: `.../org/openwater/security/SecretValidator.java` ← port 自 `water-common/.../security/SecretValidator.java`（密钥强度/必填校验，配置前缀同步改；把它注册为 `@Component` 对 both inner-secret & jwt secret 的校验在旧版已含逻辑——仅去掉内部密钥不再存在的分支）
- Create: `.../org/openwater/security/JwtAuthenticationFilter.java`（评审 follow-up I-1/I-2：链路单一调用点 + Redis 故障可见性）

```java
package org.openwater.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Slf4j
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    public static final String BEARER = "Bearer ";
    private final JwtUtil jwtUtil;
    private final StringRedisTemplate redisTemplate;

    public static final String BLACKLIST_PREFIX = "openwater:jwt:blacklist:";

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse resp, FilterChain chain)
            throws ServletException, IOException {
        String auth = req.getHeader("Authorization");
        if (auth != null && auth.startsWith(BEARER)) {
            String token = auth.substring(BEARER.length());
            try {
                Claims claims = jwtUtil.verify(token);
                try {
                    if (Boolean.TRUE.equals(redisTemplate.hasKey(BLACKLIST_PREFIX + token))) {
                        log.warn("[安全] 黑名单 token 请求，按匿名处理（不打印 token）");
                    } else {
                        setAuthentication(claims);
                    }
                } catch (DataAccessException e) {
                    // Redis 故障：黑名单无法校验，fail-closed 不放行，但必须有日志可见性（评审 follow-up I-2）
                    log.error("[安全] 黑名单校验 Redis 异常，按拒绝处理", e);
                }
            } catch (Exception e) {
                // 无效 token（篡改/过期/malformed/subject 异常）按匿名处理，由授权规则统一拒绝
                log.debug("Bearer token 验证失败: {}", e.getClass().getSimpleName());
            }
        }
        // 全程仅一处 chain 调用点（评审 follow-up I-1：防止黑名单命中路径链路二次执行）
        chain.doFilter(req, resp);
    }

    private void setAuthentication(Claims claims) {
        List<String> roles = claims.get("roles", List.class);
        var authorities = (roles == null ? List.<String>of() : roles).stream()
            .map(r -> new SimpleGrantedAuthority("ROLE_" + r)).toList();
        var authentication = new UsernamePasswordAuthenticationToken(
            Long.valueOf(claims.getSubject()), claims.get("username", String.class), authorities);
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }
}
```

- Create: `.../org/openwater/security/SecurityConfig.java`

```java
package org.openwater.security;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableMethodSecurity
@EnableConfigurationProperties(JwtProperties.class)
public class SecurityConfig {

    // 评审 follow-up：不持有 JwtUtil/redisTemplate 字段（构造注入会产生 SecurityConfig↔JwtUtilBean 自引用循环，
    // 启动时 BeanCurrentlyInCreationException）；二者由 securityFilterChain 方法参数注入。
    @Bean
    public JwtUtil jwtUtil(JwtProperties props) { return new JwtUtil(props); }

    @Bean
    public PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        var cfg = new CorsConfiguration();
        cfg.setAllowedOriginPatterns(List.of("*"));
        cfg.setAllowedMethods(List.of("GET","POST","PUT","DELETE","OPTIONS"));
        cfg.setAllowedHeaders(List.of("*"));
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cfg);
        return source;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtUtil jwtUtil, StringRedisTemplate redisTemplate) throws Exception {
        http.csrf(c -> c.disable())
            .cors(c -> c.configurationSource(corsConfigurationSource()))
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/v3/api-docs/**", "/doc.html", "/webjars/**", "/swagger-ui/**").permitAll()
                .requestMatchers("/actuator/health").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/system/auth/login").permitAll()
                .requestMatchers("/api/**").authenticated()
                .anyRequest().authenticated())
            .addFilterBefore(new JwtAuthenticationFilter(jwtUtil, redisTemplate),
                UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
```

- Create: 测试 `src/test/java/org/openwater/security/JwtUtilTest.java`、`JwtAuthenticationFilterTest.java`（token 往返/篡改拒识/黑名单拒识/roles→authorities 映射；StringRedisTemplate 用 Mockito stub）、`SecretValidatorTest.java`（null/blank 拒、<32 拒、历史弱默认/泄露值命中拒、正常 32+ 字符通过——评审 follow-up I-3）
- [ ] **Step 1-4: 新建与 port 如上（port JwtUtil 旧文件仅保留作对照，新代码以上定稿）**
- [ ] **Step 5: 测试** `mvn -pl framework/starter-security test`（预期：PASS）
- [ ] **Step 6: Commit** `git commit -m "openwater: phase1a #4 starter-security (SS6+JWT/blacklist/cors)"`

---

### Task 5: starter-cache（Redis + Redisson + 分布式锁注解）

**Files:**
- Modify: `starter-cache/pom.xml`（dependencies：spring-boot-starter-data-redis、redisson-spring-boot-starter、spring-boot-starter-aop、openwater-common）
- Create: `.../org/openwater/cache/config/RedissonConfig.java` ← port 自 `water-common/.../config/RedissonConfig.java`
- Create: `.../org/openwater/cache/config/RedisConfig.java` ← port 自 `water-common/.../config/RedisConfig.java`
- Create: `.../org/openwater/cache/lock/{RedisLock.java,RedisLockAspect.java}` ← port 自 `water-common/.../lock/*`

- [ ] **Step 1: port 三处 + 包替换**
- [ ] **Step 2: 编译** `mvn -pl framework/starter-cache -am package`
- [ ] **Step 3: Commit** `git commit -m "openwater: phase1a #5 starter-cache (redis/redisson/lock-aspect)"`

---

### Task 6: starter-data（MyBatis-Plus）

**Files:**
- Modify: `starter-data/pom.xml`（dependencies：mybatis-plus-spring-boot3-starter、openwater-common）
- Create: `.../org/openwater/data/config/MybatisPlusConfig.java` ← port 自 `water-common/.../config/MybatisPlusConfig.java`
- Create: `.../org/openwater/data/config/MyMetaObjectHandler.java` ← port 自 `water-common/.../config/MyMetaObjectHandler.java`
- (注意：MyMetaObjectHandler 只对实体上带 `@TableField(fill=...)` 的字段生效——新 BaseEntity 是纯 POJO 无注解，所以本 starter 落地后 handler 为"接线就绪待激活"状态。激活口径由 Phase 1b Task 4 落实：实体层 @TableField(fill)/@TableLogic/@Version；逻辑删除还需全局配置——1b Task 2 的 server yml 已补 `mybatis-plus.global-config.db-config.logic-delete-field`；运行时验证入 1b Task 8。Phase 1b DDL 落这些列。)

- [ ] **Step 1: port + 包替换 + 删除类内对 Kafka/Feign 的残引（应无）**
- [ ] **Step 2: 编译** `mvn -pl framework/starter-data -am package`
- [ ] **Step 3: Commit** `git commit -m "openwater: phase1a #6 starter-data (mybatis-plus)"`

---

### Task 7: starter-mq + starter-job（薄层）

**Files:**
- Modify: `starter-mq/pom.xml`（dependencies：spring-context）；`starter-job/pom.xml`（dependencies：spring-context、xxl-job-core provided）
- Create: `.../org/openwater/mq/EventPublisher.java`

```java
package org.openwater.mq;

/** 模块间事件总线。默认 Spring ApplicationEvent 实现；Kafka 由后续阶段的 profile 提供。 */
public interface EventPublisher {
    void publish(Object event);
}
```

- Create: `.../org/openwater/mq/SpringEventPublisher.java`

```java
package org.openwater.mq;

import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SpringEventPublisher implements EventPublisher {
    private final ApplicationEventPublisher publisher;
    @Override public void publish(Object event) { publisher.publishEvent(event); }
}
```

- Create: `.../org/openwater/job/config/SchedulingConfig.java`

```java
package org.openwater.job.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration
@EnableScheduling
public class SchedulingConfig {
    @Bean(destroyMethod = "shutdown")
    public ThreadPoolTaskScheduler openwaterTaskScheduler() {
        ThreadPoolTaskScheduler s = new ThreadPoolTaskScheduler();
        s.setThreadNamePrefix("openwater-job-");
        s.setPoolSize(4);
        s.initialize();
        return s;
    }
}
```

- [ ] **Step 1: 创建如上（xxl-job 依赖 provided 存在，默认关闭；Phase ④ 若用 xxl 再补 @ConditionalOnProperty 执行器 bean）**
- [ ] **Step 2: 编译** `mvn -pl framework/starter-mq,framework/starter-job -am package`
- [ ] **Step 3: Commit** `git commit -m "openwater: phase1a #7 starter-mq/starter-job thin layers"`

---

### Task 8: server 启动模块

**Files:**
- Modify: `server/pom.xml`（dependencies：openwater-starter-web/-security/-data/-cache/-job/-mq、mysql-connector-j runtime、spring-boot-starter-actuator、spring-boot-starter-validation、spring-boot-maven-plugin）

```xml
<dependencies>
  <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-web</artifactId></dependency>
  <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-security</artifactId></dependency>
  <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-data</artifactId></dependency>
  <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-cache</artifactId></dependency>
  <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-job</artifactId></dependency>
  <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-mq</artifactId></dependency>
  <dependency><groupId>com.mysql</groupId><artifactId>mysql-connector-j</artifactId><scope>runtime</scope></dependency>
  <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-actuator</artifactId></dependency>
  <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-validation</artifactId></dependency>
</dependencies>
<build><plugins>
  <plugin><groupId>org.springframework.boot</groupId><artifactId>spring-boot-maven-plugin</artifactId><version>${spring-boot.version}</version><!-- dependencyManagement 的 BOM import 不携带 pluginManagement，插件必须显式给版本 -->
    <executions><execution><goals><goal>repackage</goal></goals></execution></executions>
    <configuration><mainClass>org.openwater.server.OpenWaterApplication</mainClass></configuration><!-- skip 默认 false 已省（去噪）；mainClass 显式化防未来测试 fixture 误导自动探测 -->
  </plugin>
</plugins></build>
```

- Create: `server/src/main/java/org/openwater/server/OpenWaterApplication.java`

```java
package org.openwater.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// scanBasePackages 必须覆盖 org.openwater 全根：starter-web/security/data/cache/mq/job 的配置类
// 位于 org.openwater.*（不在 org.openwater.server 下），裸 @SpringBootApplication 会静默漏扫（评审 follow-up）。
@SpringBootApplication(scanBasePackages = "org.openwater")
public class OpenWaterApplication {
    public static void main(String[] args) {
        SpringApplication.run(OpenWaterApplication.class, args);
    }
}
```

- Create: `server/src/main/resources/application.yml`（敏感值必填、无默认口令——见 validation 任务）

```yaml
server:
  port: 8080
spring:
  application.name: openwater-server
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: jdbc:mysql://${MYSQL_HOST}:${MYSQL_PORT:3306}/${MYSQL_DB:openwater}?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true
    username: ${MYSQL_USER}
    password: ${MYSQL_PASSWORD}
  data.redis:
    host: ${REDIS_HOST:localhost}
    port: ${REDIS_PORT:6379}
    password: ${REDIS_PASSWORD:}
  flyway.enabled: false   # Phase 1b 打开
  jackson.time-zone: Asia/Shanghai
springdoc:
  api-docs:
    path: /v3/api-docs
    enabled: ${SPRINGDOC_ENABLED:false}
  swagger-ui:
    enabled: ${SPRINGDOC_ENABLED:false}
knife4j.enable: ${KNIFE4J_ENABLE:false}   # 文档暴露默认全关（评审 follow-up：旧系统默认关闭，保守姿态沿袭）
openwater:
  jwt:
    secret: ${WATER_JWT_SECRET}
logging.level.org.openwater: INFO
management.endpoints.web.exposure.include: health   # info 无构建元数据且未放行白名单，暴露即 403 矛盾面（评审 follow-up）
```

- Create: `server/src/main/resources/banner.txt`

```
  ____   ___  _   _  _    _  ____   _____            _
 / ___| / _ \| \ | || |  | |/ ___| |  __ \          | |
| |    | | | |  \| || |__| |\___ \ | |__) | _____  __| |  _____   ___  _ __
| |___ | |_| | |\  ||  __  | ___) ||  _  | / _\ \/ /| | / _ \ \ / / | '_ \
 \____| \___/|_| \_||_|  |_||____/ |_| \_/  \__ /\_/ |_| \__/\_/\_/|_| |_|  v0.1.0
```

- [ ] **Step 1: 创建如上**
- [ ] **Step 2: 编译** `mvn -f openwater-server/pom.xml clean package`（预期 BUILD SUCCESS）
- [ ] **Step 3: Commit** `git commit -m "openwater: phase1a #8 server boot module (env-mandatory config)"`

---

### Task 9: 冒烟——应用在 MySQL+Redis 上启动

**Files:** 无新增（运行性任务）

- [ ] **Step 1**: 首次创建 `openwater-server/deploy/docker-compose.yml`（仅 mysql+redis 两服务）：

```yaml
services:
  mysql:
    image: mysql:8.0
    environment:
      MYSQL_DATABASE: openwater
      MYSQL_USER: ${MYSQL_USER:?required}
      MYSQL_PASSWORD: ${MYSQL_PASSWORD:?required}
      MYSQL_ROOT_PASSWORD: ${MYSQL_ROOT_PASSWORD:?required}
    healthcheck:   # 冒烟就绪轮询的唯一事实源（勿另写 README 双份漂移）
      test: ["CMD-SHELL", "mysqladmin ping -h localhost --silent -uroot -p\"$$MYSQL_ROOT_PASSWORD\""]
      interval: 10s
      retries: 5
      start_period: 30s
    ports: ["127.0.0.1:3306:3306"]
    volumes: ["mysql-data:/var/lib/mysql"]
  redis:
    image: redis:7
    ports: ["127.0.0.1:${REDIS_PORT:-6379}:6379"]   # loopback 绑定；宿主端口冲突者在本地 .env 设 REDIS_PORT（不入库），默认 6379 与 app yml 对齐
volumes:
  mysql-data:
```

然后执行：`docker compose -f openwater-server/deploy/docker-compose.yml up -d mysql redis`（`.env` 放 deploy/.env，加入 .gitignore）
- [ ] **Step 2**: `export WATER_JWT_SECRET=$(openssl rand -hex 32) MYSQL_USER=water MYSQL_PASSWORD=$(openssl rand -hex 16) MYSQL_ROOT_PASSWORD=$(openssl rand -hex 16) MYSQL_HOST=127.0.0.1`
- [ ] **Step 3**: `java -jar openwater-server/server/target/openwater-server-0.1.0-SNAPSHOT.jar`
- [ ] **Step 4**: 验收期望：日志 `Started OpenWaterApplication`；`curl http://127.0.0.1:8080/actuator/health` 返回 `{"status":"UP"}`；`curl -X POST http://127.0.0.1:8080/api/system/auth/login` 返回**任何非静默放行、无堆栈泄漏的失败形态皆可接受**（端点属 Phase 1b；实测形态=HTTP 200+统一 Result 包装 code 500，见评审裁定）；但 `GET /api/system/user/page`（无 token）必须 **403/401 拦截**（安全链生效证据）
- [ ] **Step 5**: Commit（docker-compose.yml）：`git commit -m "openwater: phase1a #9 minimal dev compose (mysql+redis)"`

---

### Self-Review 备注（Phase 1a 完成时执行的 gate）

- [ ] `mvn clean verify` 全模块绿；
- [ ] `git log --oneline` 中 phase1a 九个 commit 按序在场；
- [ ] 定稿后进入 Plan B（`...-phase1b-module-system.md`）。
