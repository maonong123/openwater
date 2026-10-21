# OpenWater Phase ③ hardening+债务清偿+发布工程 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Phase ② 后债务清偿：B1 后端 hardening+B2 前端补齐（系统管理四子页等）+B3 资金链 outbox+B4 发布工程，终点 tag v0.2.0。

**Architecture:** 纯修补+小件新增；后端零新业务端点（outbox 内部件+job 除外）；V15 唯一新迁移；三段式逐任务（实现→spec 评审→quality 评审）。

**Tech Stack:** SpringBoot3/MyBatis-Plus 3.5.7/Vue3+Element Plus+Vite5（同 Phase ②）。

---

## 全局纪律（每个 subagent 任务书复述）

1. **禁 `git add -A`/`git add .`**（根级）——旧仓 water-supply-platform/ 与 water-web/ 存量脏改动零触碰；定点逐路径 add+暂存区复核。
2. **V1~V14 迁移冻结**；唯一新迁移=V15__payment_outbox.sql（T7 落盘）。
3. **plan 内联块=唯一实现口径**；散文与块冲突以块为准；盘面真值与块冲突→最小修正+备案+申报（先例七步链）。
4. **测试命令**：`mvn -q "-pl" modules/module-X "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test`（workdir D:\shuiwu\openwater-server）；前端 `npm --prefix D:\shuiwu\openwater-web run build`。
5. **spec §6 红线**：后端零新业务端点/verify 回归锚递增全绿/URL 唯一事实源/定点 add/旧仓零触碰/中文保真/凭据零打印/outbox 幂等断言。
6. **spec §9 陷阱预防授权**：MP 3.5.7 陷阱（typed any/@Captor/StrictStubs 桩收敛/TableInfoHelper 纯内存）现场选用+预防注释（先例 a714508/c2ba426/61a77ff/aed89dd/446d8ce）。
7. commit 文案=块原文逐字；报告 A~E+末行 RESPONSE: PASS/FAIL/DONE。
8. commit 前基线：HEAD 链 7fc3def（spec）；`git status --porcelain -- openwater-server openwater-web docs` 应空（旧仓脏文件除外）。

---

### Task 1: SecurityContext util 收敛 + oper_log 降级（B1-1/B1-2）

**Files:**
- Create: `openwater-server/framework/starter-web/src/main/java/org/openwater/web/context/CurrentUser.java`
- Test: `openwater-server/framework/starter-web/src/test/java/org/openwater/web/context/CurrentUserTest.java`
- Modify: 消费点（取证后定）+ OperLogAspect（取证后定）

- [ ] **Step 1: 取证消费点+aspect**

```powershell
Select-String -Path D:\shuiwu\openwater-server\framework\starter-web\src\main\java\**\*.java -Pattern "class .*Aspect" | Select-Object Path
Select-String -Path D:\shuiwu\openwater-server\modules\**\*.java,D:\shuiwu\openwater-server\framework\**\*.java -Pattern "getCredentials\(\)" | Select-Object Path,LineNumber,Line
```

Expected: 定位 ①aspect 类（oper_log 写入点）②三处 credentials 消费（asset apply/meter operator、ops currentOperator、其余取证为准——逐条列出）。

- [ ] **Step 2: 写失败测试（TDD）**

```java
package org.openwater.web.context;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.*;

/** CurrentUser util 单测（B1-1）：principal=Long userId / credentials=username 契约（filter 组装口径同源）。 */
class CurrentUserTest {

    @AfterEach
    void clear() { SecurityContextHolder.clearContext(); }

    @Test
    void userIdReturnsPrincipalLong() {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(5001L, "admin", null));
        assertEquals(5001L, CurrentUser.userId());
    }

    @Test
    void usernameReturnsCredentials() {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(5001L, "admin", null));
        assertEquals("admin", CurrentUser.usernameOr("系统"));
    }

    @Test
    void literalNullStringFallsBack() {
        // "null" 字面量边缘（旧源已知限制）：credentials="null" → 回退默认
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(5001L, "null", null));
        assertEquals("系统", CurrentUser.usernameOr("系统"));
    }

    @Test
    void blankCredentialsFallBack() {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(5001L, "  ", null));
        assertEquals("系统", CurrentUser.usernameOr("系统"));
    }

    @Test
    void anonymousReturnsDefault() {
        assertEquals("系统", CurrentUser.usernameOr("系统"));
        assertNull(CurrentUser.userId());
    }
}
```

Run: `mvn -q "-pl" framework/starter-web "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test`
Expected: FAIL（CurrentUser 不存在）。

- [ ] **Step 3: 实现 CurrentUser**

```java
package org.openwater.web.context;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * SecurityContext 取值单源 util（Phase ③ B1-1）。
 *
 * <p>契约（JwtAuthenticationFilter 组装口径同源）：principal=Long userId、credentials=username。
 * 替代 asset/ops 等模块的三处复制取值；"null" 字面量与空白凭据统一回退默认（旧源 currentUsername
 * "null" 边缘已知限制，此处收口）。
 */
public final class CurrentUser {

    /** credentials "null" 字面量与空白均视为匿名（收口旧源边缘）。 */
    public static Long userId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? null : (Long) auth.getPrincipal();
    }

    public static String usernameOr(String fallback) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return fallback;
        Object cred = auth.getCredentials();
        String name = cred == null ? null : String.valueOf(cred);
        if (name == null || name.isBlank() || "null".equals(name)) return fallback;
        return name;
    }

    private CurrentUser() { }
}
```

- [ ] **Step 4: 收敛消费点（逐处）**

对 Step 1 取证的每处消费（例）：

```java
// 原（ops 控制器 currentOperator 三行私有方法）：
private String currentOperator() {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    return auth == null ? "系统" : String.valueOf(auth.getCredentials());
}
// 改（调 util，删除私有方法）：
String operator = CurrentUser.usernameOr("系统");
```

约束：逐处最小替换+行内备案注释「B1-1 收敛 CurrentUser 单源」；import 更新；消费点行为不变（"null"→系统 为有意修正，备案）。

- [ ] **Step 5: B1-2 oper_log 降级+aspect 单测**

读 aspect 实码（Step 1 取证类）；mapper.insert 包裹：

```java
try {
    sysOperLogMapper.insert(log);
} catch (Exception e) {
    // B1-2：oper_log best-effort 降级（I-2 债务）——写失败仅告警不污染业务主流程
    log.warn("oper_log 写入失败（best-effort 降级）module={} action={}", log.getModule(), log.getAction(), e);
}
```

新建 aspect 单测 2 例（Mockito：mapper 成功 verify insert；mapper 抛 RuntimeException → joinPoint.proceed 不传播异常、verify warn 路径无异常抛出）。MP 陷阱：aspect 测试需 TableInfoHelper.initTableInfo 纯内存先例（MeterChange 同款）——若 insert 走实体则照做。

- [ ] **Step 6: 回归+定点 commit**

```powershell
mvn -q "-pl" framework/starter-web,modules/module-system,modules/module-asset,modules/module-ops "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test
# Expected: 全绿（starter-web 9→14、system 28+、asset 25、ops 39；零回归）
git add <Step1~5 触及的精确路径清单>
git status --short    # 复核
git commit -m "feat(phase3): T1 SecurityContext util 收敛+oper_log 降级（B1-1/B1-2）"
```

### Task 2: 四单测缺口补齐（B1-3）

**Files:**
- Test（甄别后定精确路径）：RepairOrderServiceImplTest / PaymentServiceImplTest / MeterReadServiceImplTest（或 DOI 所在测试类）/ DashboardServiceImplTest

- [ ] **Step 1: 甄别取证**——四点现状：①`Select-String -Path modules/module-ops/src/test/java/**/RepairOrderServiceImplTest.java -Pattern "trend"`（无 trend 测则补）②PaymentServiceImpl refund 抢占 claimed==0 后回查双路径实码行号（read PaymentServiceImpl refund 段）③DOI 第二路径（抄表幂等重复提交返回已存在记录路径——Step 2 备案「同秒 200 幂等返回」）现测试覆盖否 ④DashboardServiceImpl cached 降级（cache 读抛→直查 DB）现测试覆盖否。产出：四点甄别表（已覆盖/缺口）。
- [ ] **Step 2: 补测试（仅缺口项）**——每测：mock 形态对齐该测试类既有框架；断言含返回值+关键交互 verify；真 bug 显现→最小修+备案+单独申报。测试代码由甄别实码定稿（块=甄别表+各测试断言要点，全真实断言禁空壳）。
- [ ] **Step 3: 回归+定点 commit**

```powershell
mvn -q "-pl" modules/module-billing,modules/module-metering,modules/module-ops,modules/module-report "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test
git add <精确测试路径>（+若真 bug 修复的实现文件）
git commit -m "test(phase3): T2 四单测缺口补齐（trend/refund 回查/DOI 二路径/dashboard 降级）"
```

### Task 3: 校验/配置/关停 404/javadoc sweep（B1-4~B1-7）

**Files:**
- Modify: NoticeServiceImpl（B1-4）+NoticeServiceImplTest；三 job 类+application.yml+（B1-5）；模块关停守卫实码类+其测试（B1-6）；CustomerApplyMapper 等 Mapper javadoc（B1-7）

- [ ] **Step 1: B1-4 Notice title 校验**——NoticeServiceImpl save 实码取证→title hasText 校验→`throw new BusinessException(...)`（对齐登录空白守卫「用户名不能为空」口径，错误码取证 ResultCode 现行 400 语义码）；单测 1 例（title 空白→异常断言）。
- [ ] **Step 2: B1-5 job 周期可配**——三 job @Scheduled 实码取证（fixedDelay/fixedRate 值）→改 `@Scheduled(fixedDelayString = "${openwater.jobs.bill-overdue:300000}")` 式（三 job 各自键，默认值=现硬编码值）；application.yml `openwater.jobs.*` 三键注释段；单测不受影响（job 类无构造参数变化则零改）。
- [ ] **Step 3: B1-6 关停 500→404**——取证：报告模块关停时 500 信封产生点（ModuleConfiguration/guard/filter/interceptor 实码+Step5 D-O8 备案段）→改 NOT_FOUND（`ResultCode.NOT_FOUND`，404 协议级；禁止新增枚举）；受影响测试更新断言（500→404 形态）+备案「D-O8 偏离收口」。
- [ ] **Step 4: B1-7 Mapper javadoc sweep**——CustomerApplyMapper/MeterChangeMapper/MeterReadMapper 等接口 javadoc 补迁移规约段（id 策略语义=ASSIGN_ID 显式雪花+AUTO_INCREMENT 休眠声明式；uk/idx 命名=表前缀式）——逐 Mapper 三行内，不改代码逻辑。
- [ ] **Step 5: 回归+定点 commit**

```powershell
mvn -q "-pl" modules/module-ops "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test
mvn -q "-pl" modules/module-metering,modules/module-billing "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test
git add <精确路径>
git commit -m "feat(phase3): T3 Notice title 校验/job 周期可配/关停 404/Mapper javadoc sweep（B1-4~B1-7）"
```

---

### Task 4: 系统管理四子页（B2-1，B2 最大件）

**Files:**
- Create: `openwater-web/src/views/system/role/index.vue`、`views/system/menu/index.vue`、`views/system/dept/index.vue`、`views/system/dict/index.vue`
- Create: `openwater-web/src/api/role.ts`、`api/menu.ts`、`api/dict.ts`（dept.ts 已有）
- Modify: `openwater-web/src/router/index.ts`（四行 children，path=菜单真值 /system/role 等）

- [ ] **Step 1: 后端端点取证（四 controller 实码逐字段）**

```powershell
Select-String -Path D:\shuiwu\openwater-server\modules\module-system\src\main\java\org\openwater\system\controller\RoleAdminController.java,D:\shuiwu\openwater-server\modules\module-system\src\main\java\org\openwater\system\controller\MenuAdminController.java,D:\shuiwu\openwater-server\modules\module-system\src\main\java\org\openwater\system\controller\DictAdminController.java,D:\shuiwu\openwater-server\modules\module-system\src\main\java\org\openwater\system\controller\DeptAdminController.java -Pattern '@(Get|Post|Put|Delete)Mapping|@PreAuthorize|@RequestBody|@RequestParam|public Result'
```

产出：四 controller 端点表（URL/方法/params/body/权限码）+DTO record 字段逐列——写入各 api 文件头备案段（A10 先例）。同时 grep V2__system_seed.sql 权限码段（3211~36xx BUTTON）对齐 v-perms 码值。

- [ ] **Step 2: 三 api 文件+四页面（形态对齐 user 页既有款）**

每页结构模板（对齐 `views/user/index.vue` 既有款，禁止自创异款）：

```html
<script setup lang="ts">
// 搜索+el-table+分页（端点带 page 的页）或树表（menu/dept——后端 tree 端点形态取证）
// 弹窗表单（save/update）字段=后端 DTO record 逐字
// 写端按钮 v-perms="后端 @PreAuthorize 码"（种子 V2 逐字）
// 删除 confirm try/catch（billing handleSettle 规范款）
</script>
```

- **role 页**：列表（page 端点实码）+新建/编辑（RoleSaveRequest record 逐字）+删除+权限分配（若后端有 role-perm 端点则接，无则砍除备案）
- **menu 页**：树表（MenuAdminController /tree 端点）+新建/编辑/删除（DIR/MENU/BUTTON 三型字段对齐种子语义）
- **dept 页**：树表（deptTree 已有）+新建/编辑/删除（DeptAdminController 三端点取证）
- **dict 页**：列表+新建/编辑/删除（DictAdminController 端点取证；若后端仅 page 无 CRUD 则砍编辑备案——以实码为准）

- [ ] **Step 3: router 四行**

```ts
{ path: 'system/role', name: 'Role', component: () => import('@/views/system/role/index.vue'), meta: { title: '角色管理', requiresAuth: true, roles: ['admin'] } },
{ path: 'system/menu', name: 'Menu', component: () => import('@/views/system/menu/index.vue'), meta: { title: '菜单管理', requiresAuth: true, roles: ['admin'] } },
{ path: 'system/dept', name: 'Dept', component: () => import('@/views/system/dept/index.vue'), meta: { title: '部门管理', requiresAuth: true, roles: ['admin'] } },
{ path: 'system/dict', name: 'Dict', component: () => import('@/views/system/dict/index.vue'), meta: { title: '字典管理', requiresAuth: true, roles: ['admin'] } },
```

- [ ] **Step 4: build 门+定点 commit**

```powershell
npm --prefix D:\shuiwu\openwater-web run build   # 零错
git add openwater-web/src/views/system openwater-web/src/api/role.ts openwater-web/src/api/menu.ts openwater-web/src/api/dict.ts openwater-web/src/router/index.ts
git commit -m "feat(phase3): T4 系统管理四子页（role/menu/dept/dict 全新建+api 三件+路由）"
```

### Task 5: 表务台账页+log 筛选+用户入口（B2-2~B2-4）

**Files:**
- Create: `openwater-web/src/views/meterinfo/changes.vue`
- Modify: `openwater-web/src/router/index.ts`（/asset/meter/changes 换装 changes.vue）、`views/meterinfo/index.vue`（台账入口按钮）、`views/log/index.vue`（module/username 筛选框）、`views/user/index.vue`（编辑/删除/启停入口）、`api/user.ts`（若有缺口）

- [ ] **Step 1: 表务台账页**——MeterInfoController `/asset/meter/changes` GET 端点实码取证（参数/返回列）→changes.vue 列表页（meterNo/customerNo/时间范围筛选按实码参数；变更类型文案 1 换表/2 维修/3 拆表）；meterinfo 页操作区加「变更台账」按钮→router.push('/asset/meter/changes')（v-perms 用 meterinfo 查询码）；router 该行 component 改 changes.vue+备案更新（P3 死路由收口）。
- [ ] **Step 2: log 页筛选**——两个 el-input（module/username）+查询按钮重拉 operPage（参数已同名在位）。
- [ ] **Step 3: 用户入口**——user 页操作列补：编辑（打开既有弹窗预填→PUT update）、删除（DELETE /{id}+confirm try/catch）、启停开关（PUT update 带 status 字段 0/1——UserAdminController 实码取证 update DTO 是否含 status；不含则启停砍除备案）；v-perms 对齐 V2 码（system:user:update/delete 逐字）。
- [ ] **Step 4: build 门+定点 commit**

```powershell
npm --prefix D:\shuiwu\openwater-web run build
git add openwater-web/src/views/meterinfo openwater-web/src/views/log openwater-web/src/views/user openwater-web/src/api openwater-web/src/router/index.ts
git commit -m "feat(phase3): T5 表务台账页+log 筛选+用户管理入口（B2-2~B2-4）"
```

### Task 6: price 再启用甄别+风格批（B2-5/B2-6）

**Files:**
- Modify（甄别后定）：`views/price/index.vue`（B2-5）、`views/meter/index.vue`、`views/customer/index.vue`、`api/report.ts`（B2-6）、`views/login/index.vue`、`.env.development`（品牌残留）

- [ ] **Step 1: B2-5 price 甄别**——PriceTierController/Service save DTO 取证：含 status 字段→编辑弹窗加启用/停用 radio（0/1）+列表状态列；不含→本项砍除+行内备案「Phase ④ 需后端 DTO 扩展」。二选一成文。
- [ ] **Step 2: B2-6 风格批**——meter 页 readTime 列套 fmtTime+companyCode 空串 omit（对齐 customer 页 omit-empty 风格）；customer applyTotal 补 `Number()` 兜底（T3 评审 P2-1 收口）；api/report.ts exportMonthlyReport 收敛 downloadGet（对齐三导出款）；login 页品牌行改 OpenWater+`.env.development` VITE_APP_TITLE 改 OpenWater 或删（消费点取证）；dashboard paidCount 未消费→一行口径备案。
- [ ] **Step 3: build 门+定点 commit**

```powershell
npm --prefix D:\shuiwu\openwater-web run build
git add <精确路径>
git commit -m "feat(phase3): T6 price 甄别+前端风格批（B2-5/B2-6）"
```

---

### Task 7: 资金链 outbox（B3，唯一后端新件+V15）

**Files:**
- Create: `openwater-server/server/src/main/resources/db/migration/V15__payment_outbox.sql`
- Create: `modules/module-payment/src/main/java/org/openwater/payment/outbox/PaymentOutbox.java`（实体）、`PaymentOutboxMapper.java`、`PaymentOutboxService.java`+impl、`OutboxScanJob.java`
- Modify: `PaymentServiceImpl.java`（L108~120 段接入）
- Test: `PaymentOutboxServiceTest.java`、`OutboxScanJobTest.java`+PaymentServiceImplTest 回归

- [ ] **Step 1: V15 迁移**

```sql
-- V15__payment_outbox.sql
-- 资金链本地 outbox（Phase ③ B3）：支付回调落账的最终一致补偿。
-- id 策略：ASSIGN_ID 显式雪花（基列惯例，AUTO_INCREMENT 休眠）——同 V4 声明式。
CREATE TABLE t_payment_outbox (
  id BIGINT NOT NULL COMMENT '主键（雪花显式）',
  event_type VARCHAR(32) NOT NULL COMMENT '事件类型：BILL_SETTLE',
  business_no VARCHAR(64) NOT NULL COMMENT '业务单号（payment_no）',
  payload VARCHAR(1024) NOT NULL COMMENT '补偿载荷 JSON（billNo+paidAmount）',
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0待补偿 1已确认 2补偿中',
  retry_count INT NOT NULL DEFAULT 0,
  next_retry_time DATETIME NULL,
  last_error VARCHAR(512) NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uk_pob_event_biz (event_type, business_no),
  KEY idx_pob_status_retry (status, next_retry_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='支付落账 outbox（本地消息表）';
```

- [ ] **Step 2: 实体+Mapper+Service**——PaymentOutbox 实体（@TableName t_payment_outbox+@TableLogic deleted+@Version version，对齐模块实体款）；Mapper（BaseMapper+javadoc 迁移规约段=B1-7 同款）；PaymentOutboxService：`rememberPending(eventType, businessNo, payloadJson)` **@Transactional(propagation = REQUIRES_NEW)**（独立事务写 PENDING——分叉场景本地主事务回滚时该记录必须幸存，设计关键点备案）+`confirm(businessNo)`+`markFailed(businessNo, error)`（retry_count+1+next_retry=now+min(2^retry×30s,30min)）。
- [ ] **Step 3: PaymentServiceImpl 接入**——L110~120 段：远端核销调用成功后、`checkBilling` 前 `outboxService.rememberPending("BILL_SETTLE", paymentNo, payload)`；checkBilling 成功后 `confirm(paymentNo)`；checkBilling 抛异常→主事务回滚（PENDING 幸存）+catch 段不动（现有补偿策略注释改写为指向 outbox+job，TODO 删除）；**现有四端点契约零变**。
- [ ] **Step 4: OutboxScanJob**——@Scheduled(fixedDelayString = "${openwater.jobs.outbox-scan:300000}")（B1-5 同款可配）：扫 status=0 且 (next_retry_time IS NULL OR <=now) LIMIT 50→逐条：重放=反序列化 payload→调 `BillingService.settle(billNo, paidAmount)`；成功→confirm；异常「已核销」语义（code 1501/账单 status=1）→confirm（幂等收口：重放遇已核销=达成）；其他异常→markFailed。并发防重：status 0→2 CAS 更新（UPDATE ... SET status=2 WHERE id=? AND status=0，affected==0 跳过——另一 worker 抢占）。
- [ ] **Step 5: 测试（全 Mockito）**——PaymentOutboxServiceImplTest 4 例（rememberPending 独立提交语义=验证 mapper.insert 调用+status=0；confirm/markFailed 退避算术 2^n 封顶 30min）；OutboxScanJobTest 4 例（扫描筛选条件；settle 成功→confirm；1501 拒→confirm 幂等收口；他异常→markFailed+退避）；CAS 抢占 1 例（affected=0→跳过）。PaymentServiceImplTest 回归（新增 outbox 交互 verify）。
- [ ] **Step 6: 回归+定点 commit**

```powershell
mvn -q "-pl" modules/module-payment "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test   # 绿
git add openwater-server/server/src/main/resources/db/migration/V15__payment_outbox.sql openwater-server/modules/module-payment
git commit -m "feat(phase3): T7 支付落账 outbox（V15+REQUIRES_NEW 幸存写+补偿 job+幂等收口，B3）"
```

### Task 8: 发布工程（B4）

**Files:**
- Modify: `openwater-server/server/src/main/resources/application.yml`（baseline-on-migrate 显式）、`docs/deploy.md`（runbook+一键段）、`README.md`（一键段）、Create: `docs/RELEASE-NOTES.md`

- [ ] **Step 1: baseline-on-migrate 重判**——application.yml spring.flyway 段取证现值→显式 `baseline-on-migrate: false`+注释（本仓 Flyway 管全生命周期，V1 起步，无需 baseline 接管老库；dump-恢复场景若现→先 baseline 再 validate，见 deploy.md FAQ）。
- [ ] **Step 2: runbook**——deploy.md 补「启动验证」段：HTTP 探针口径（`POST /api/system/auth/login` 200 code=200 + 8080 LISTEN 属主核验）替代日志轮询（Tomcat started 行 stdout 4KB 缓冲不可靠——Step5/6 Gate 备案）；附 push 命令模板（`git remote add origin <URL>`+`git push origin master --tags`，URL 占位）。
- [ ] **Step 3: README 一键段+RELEASE-NOTES**——README 快速开始下补「一键链路」三行（compose up→.env→java -jar）；docs/RELEASE-NOTES.md 写 v0.1.0（Phase ② 全功能+交付）与 v0.2.0（Phase ③ 清单）两段。
- [ ] **Step 4: 定点 commit**

```powershell
git add openwater-server/server/src/main/resources/application.yml docs/deploy.md README.md docs/RELEASE-NOTES.md
git commit -m "docs(phase3): T8 发布工程（baseline 显式/runbook/一键段/release notes，B4）"
```

### Task 9: Gate（Phase ③ 收官 + v0.2.0）

**Files:**
- Modify: `docs/superpowers/plans/2026-10-17-openwater-phase1-PROGRESS.md`（Phase ③ Gate 段）、本 plan（checkbox 全勾）

- [ ] **Step 1: 后端回归**——`mvn clean verify` → 全绿（新基线=249+Phase ③ 新增，逐模块对齐）。
- [ ] **Step 2: 前端编译门**——`npm run build` → 零错。
- [ ] **Step 3: 启动**——容器复活→8080 FREE→.env 注入+64hex JWT 零打印→真实 JVM 直启（`OPENWATER_JOBS_OUTBOX_SCAN=2000` 注入使 outbox job 2s 周期）→HTTP 探针 login 200+LISTEN 属主+boot.err 0B+违禁串 0 命中→**Flyway 恰 15 行全 success=1（V15 首次 apply）**+t_payment_outbox 表结构核验。
- [ ] **Step 4: 冒烟**——①admin 登录→四管理页数据端点 200（role/menu/dept/dict 按 T4 取证端点）②表务台账页数据端点 200（/asset/meter/changes）③operator 登录→四管理页端点 **403×4**（V2 operator 零授）+BAD_WRITE=0④outbox 补偿 DB 级验证：`UPDATE t_payment_outbox SET status=0, next_retry_time=NULL WHERE business_no='<冒烟单号>'`→轮询 ≤10s→status=1 CONFIRMED（job 重放收口）+账单状态一致⑤notice/latest 与 settle 重复核销拒（1501）回归锚。
- [ ] **Step 5: 启停验证**——`OPENWATER_MODULES_REPORT_ENABLED=false` 重启→report 404（**B1-6 新形态**）+ops 200→还原重启→两域 200。
- [ ] **Step 6: 回收**——杀 java→java_left=0+8080 FREE。
- [ ] **Step 7: 落盘+tag**——PROGRESS 追加「Phase ③ Gate（验收，日期）」段；本 plan checkbox 全勾（T9 尾部 slice 翻勾法）；定点 add 两 docs 文件→commit「docs(phase3): T9 Gate 验收（v0.2.0 交付，Phase ③ 收官）」→`git tag -a v0.2.0 -m "OpenWater v0.2.0：hardening+债务清偿+资金链 outbox"`；git describe 实证。

---
