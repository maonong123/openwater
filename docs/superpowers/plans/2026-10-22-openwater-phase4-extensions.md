# OpenWater Phase Ⅳ 端点扩展+hardening 收尾 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** P4-A 四处端点/读扩展（自助改密/价档读扩展/台账分页/授权回显）+P4-B hardening 批（360 抽屉/outbox 增强/sweep），终点 tag v0.3.0。

**Architecture:** 零迁移（无 V16）；四处新端点为唯一授权面；三段式逐任务（实现→spec 评审→quality 评审）。

**Tech Stack:** SpringBoot3/MyBatis-Plus 3.5.7/Vue3+Element Plus+Vite5（同前）。

---

## 全局纪律（每个 subagent 任务书复述）

1. **禁 `git add -A`/`git add .`**（根级）；旧仓 water-supply-platform/ 与 water-web/ 零触碰；定点逐路径 add+暂存区复核。
2. **V1~V15 迁移冻结，零新迁移**。
3. **plan 内联块=唯一实现口径**；散文与块冲突以块为准；盘面真值冲突→最小修正+备案+申报。
4. **测试命令**：`mvn -q "-pl" modules/module-X "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test`（workdir D:\shuiwu\openwater-server）；前端 `npm --prefix D:\shuiwu\openwater-web run build`。
5. **spec 红线**：R-P4-2 现有端点契约不变（A3 返回形态=唯一授权例外）；R-P4-3 verify 273 递增；R-P4-9 outbox 改动不破 T7-R 既有 9 测。
6. **MP 陷阱预防授权**：typed any/@Captor/StrictStubs/TableInfoHelper 纯内存（先例 a714508/c2ba426）。
7. commit 文案=块原文逐字；报告 A~E+末行 RESPONSE: PASS/FAIL/DONE。
8. 基线：HEAD=d0a190f（spec）；verify 273（common 33/web 15/security 20/data 3/cache 7/system 30/asset 25/metering 30/billing 20/payment 35/ops 43/report 13）。

---

### Task 1: A1 自助改密（后端+前端+测）

**Files:**
- Modify: `openwater-server/modules/module-system/src/main/java/org/openwater/system/auth/AuthController.java`、`LoginService.java`（或 auth 包服务实名取证）
- Create: `org/openwater/system/auth/dto/ChangePasswordRequest.java`
- Modify: `openwater-web/src/api/login.ts`、`src/layouts/MainLayout.vue`、`src/views/profile/index.vue`
- Test: module-system 对应服务测试类

- [x] **Step 1: 取证**——read AuthController+LoginService（login 的 bcrypt 校验与 UserMapper 取用形态）+UserService create 密码规则（长度/编码器实名）。
- [x] **Step 2: DTO+端点（TDD 先写测）**

```java
// ChangePasswordRequest.java
public record ChangePasswordRequest(@NotBlank String oldPassword, @NotBlank String newPassword) { }
```

```java
// AuthController 新增（@OperLog 写端纪律；不挂 @PreAuthorize——任何认证用户改自己）
@PutMapping("/password")
@OperLog(module = "system", action = "change-password")
public Result<Void> changePassword(@Valid @RequestBody ChangePasswordRequest req) {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    loginService.changePassword((Long) auth.getPrincipal(), req.oldPassword(), req.newPassword());
    return Result.success(null);
}
```

```java
// LoginService.changePassword（骨架；行号/写法以盘面服务风格为准）
public void changePassword(Long userId, String oldPassword, String newPassword) {
    SysUser user = userMapper.selectById(userId);
    if (user == null || !passwordEncoder.matches(oldPassword, user.getPassword())) {
        throw new BusinessException(ResultCode.VALIDATE_FAILED, "旧密码不正确");
    }
    if (newPassword == null || newPassword.isBlank() || newPassword.length() < 6) {
        throw new BusinessException(ResultCode.VALIDATE_FAILED, "新密码长度不能少于 6 位");
    }
    SysUser upd = new SysUser();
    upd.setId(userId);
    upd.setPassword(passwordEncoder.encode(newPassword));
    userMapper.updateById(upd);
}
```

测试 3 例：旧密码错→400「旧密码不正确」/成功→verify updateById 且 encode 入参/新密码短→400。
- [x] **Step 3: 前端恢复**——`git show 2f453dd^:openwater-web/src/layouts/MainLayout.vue` 取 T5 砍除前的改密下拉+弹窗段，恢复并改调 `PUT /system/auth/password`（api/login.ts 加 `changePassword(data)`）；profile「密码安全」文案恢复自助改密口径（右上角菜单）。**恢复≠逐字**：砍除段调用的是旧占位 404 端点，一律改新端点+备案。
- [x] **Step 4: 回归+build+定点 commit**

```powershell
mvn -q "-pl" modules/module-system "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test   # 30→33
npm --prefix D:\shuiwu\openwater-web run build
git add <精确路径>
git commit -m "feat(phase4): T1 自助改密端点+前端入口恢复（P4-A1）"
```

### Task 2: A2 价档读扩展

**Files:**
- Modify: `module-metering/.../PriceTierController.java`+`PriceTierService.java`（或 Impl 实名）+对应测试；`openwater-web/src/views/price/index.vue`、`src/api/price.ts`

- [x] **Step 1: 后端扩参**——list 端点 `@RequestParam(required = false) Integer status`：null/缺省→`eq(status, STATUS_ENABLED)`（兼容现行为）；0/1→`eq(status, status)`。service 测试 2（缺省仅启用/status=0 过滤）。**v-perms 码=V7 4621 query 码不动**。
- [x] **Step 2: 前端筛选**——price 页搜索区加状态 el-select（全部=不发参/启用=1/停用=0）+loadData 条件包含；api/price.ts `listPriceTiers(status?: number)` 参数化；页头 B2-5 备案注释更新「Phase Ⅳ 收口」。
- [x] **Step 3: 回归+build+commit**

```powershell
mvn -q "-pl" modules/module-metering "-am" ... test   # 30→32
npm --prefix D:\shuiwu\openwater-web run build
git commit -m "feat(phase4): T2 价档读扩展（status 参+停用档可见，B2-5 收口，P4-A2）"
```

### Task 3: A3 表务台账分页

**Files:**
- Modify: `module-asset/.../MeterInfoController.java`+`MeterInfoService`（changes 段）+测试；`openwater-web/src/views/meterinfo/changes.vue`、`src/api/meterinfo.ts`

- [x] **Step 1: 后端分页化**——changes 端点扩 `@RequestParam(defaultValue = "1") long current, @RequestParam(defaultValue = "20") long size`（clamp size 1..100）→返回 `Result<PageResult<MeterChange>>`（selectPage+orderByDesc createTime）。controller/service 测 2~3（默认参/显式参/total）。
- [x] **Step 2: 前端真分页**——changes.vue：内存分页/越界回卷拆除→el-pagination（total/currentPage/pageSize）+loadData 传 current/size+PageResult records/total（Number() 兜底）消费；api/meterinfo.ts `listMeterChanges(params)` 签名扩展。**A3 破坏性变更唯一消费方同步=授权例外（R-P4-2）**+行内备案。
- [x] **Step 3: 回归+build+commit**

```powershell
mvn -q "-pl" modules/module-asset "-am" ... test   # 25→27~28
npm --prefix D:\shuiwu\openwater-web run build
git commit -m "feat(phase4): T3 表务台账分页（PageResult 化+前端真分页，P4-A3）"
```

### Task 4: A4 角色授权回显

**Files:**
- Modify: `module-system/.../RoleAdminController.java`+`RoleService`（或 mapper 直查取证）+测试；`openwater-web/src/views/system/role/index.vue`、`src/api/role.ts`

- [x] **Step 1: 后端读端点**——`GET /api/system/role/{id}/menus`→`Result<List<Long>>`（sys_role_menu eq role_id→menuIds；空授权=空列表）。@PreAuthorize system:role:update（与 PUT /{id}/menus 同码）。测试 2（有授权 3 id/零授权空）。
- [x] **Step 2: 前端回显**——role 页授权弹窗 openDialog 时 `getRoleMenus(id)`→`treeRef.setCheckedKeys(ids)`（el-tree ref）；api/role.ts 加函数；空选提交二次 confirm（防误清空）保留。
- [x] **Step 3: 回归+build+commit**

```powershell
mvn -q "-pl" modules/module-system "-am" ... test   # 33→35
npm --prefix D:\shuiwu\openwater-web run build
git commit -m "feat(phase4): T4 角色授权回显端点+弹窗勾选回显（T4 遗留收口，P4-A4）"
```

---

### Task 5: B1 360 抽屉跨域段第一波

**Files:**
- Modify: `openwater-server/modules/module-asset/pom.xml`（+module-metering+module-billing 依赖——**单向无环核验先行**：metering/billing 不得依赖 asset）、`module-asset/.../CustomerServiceImpl.java`（profile 段）+测试
- Modify: `openwater-web/src/views/customer/index.vue`（360 抽屉）

- [x] **Step 1: 依赖环核验**——grep module-metering/module-billing pom 是否含 module-asset 依赖（零命中才可加）。asset pom 加两依赖（无版本，对齐 module-system 依赖先例）+备案「D-A2 渐补第一波：资产域 profile 扩计量/账单只读段」。
- [x] **Step 2: profile 扩段**——CustomerServiceImpl.profile 新增两键：`meterReads`（MeterReadRecordMapper eq customerNo orderByDesc readTime LIMIT 10）、`bills`（BillMapper eq customerNo orderByDesc billMonth LIMIT 10）。**payments/icCards/icTrans 三段不入**（spec §3 留后续）。测试 2~3（两段数据/空数据零段异常）。
- [x] **Step 3: 前端恢复**——`git show 99a68e5^:openwater-web/src/views/customer/index.vue` 取跨域段 tab（Step 6 T3 砍除前），恢复 meterReads/bills 两 tab（词取 V6「抄表记录」/V8「账单」菜单名）；其余三段砍除备案保留。列字段按实体真值（MeterReadRecord/Bill 实码取证）。
- [x] **Step 4: 回归+build+commit**

```powershell
mvn -q "-pl" modules/module-asset "-am" ... test   # 27~28→30±
npm --prefix D:\shuiwu\openwater-web run build
git commit -m "feat(phase4): T5 360 抽屉跨域段第一波（meterReads/bills，D-A2 渐补，P4-B1）"
```

### Task 6: B2 outbox 增强

**Files:**
- Modify: `module-payment/.../PaymentOutboxServiceImpl.java`+`PaymentOutboxService.java`+`OutboxScanJob.java`+`PaymentServiceImpl.java`（payload）+三测试

- [x] **Step 1: payload 携 paymentNo**——outboxPayload 已含 billNo+paidAmount，**补 paymentNo**（businessNo 本身=paymentNo，payload 显式携带）；OutboxScanJob 重放成功后核验支付单：`paymentOrderMapper.selectById/selectOne(eq payment_no)`→pay_status≠2（SUCCESS）→log.warn 告警「远端已核销但本地支付单未达终态」（仅告警不改动——支付单侧补偿归回调重试，Phase Ⅳ 不越权改支付状态机）+备案。
- [x] **Step 2: 退避终态**——markFailed：`retry_count+1>=10`（MAX_RETRY 常量）→**不回 status=0**（保持 COMPENSATING 终态驻留，扫描天然排除）+last_error 前缀 `MAX_RETRY:`+warn 日志；<10 照旧回 0+next_retry 退避。测试 2（9→10 边界终态/9 次照旧回 0）。
- [x] **Step 3: confirm 三参化**——`confirm(String eventType, String businessNo)`（对齐 markFailed 双键）；PaymentServiceImpl L128 调用点联动+既有测试更新（守卫仍 in(0,2) 不动）。测试更新+1（双键 getSqlSegment 断言）。
- [x] **Step 4: 回归（R-P4-9 既有 9 测零破坏+新增）+commit**

```powershell
mvn -q "-pl" modules/module-payment "-am" ... test   # 35→38±
git commit -m "feat(phase4): T6 outbox 增强（paymentNo 核验/maxRetry 终态/confirm 双键，P4-B2）"
```

### Task 7: B3 sweep 批

**Files:**
- Create: `module-ops/src/test/java/org/openwater/ops/controller/InspectionControllerTest.java`（若无）
- Modify: `AuthController.java`/`UserAdminController.java`/`PermissionService.java`（getPrincipal 收敛）、`DashboardController.java`/`IcCardServiceImpl.java`（陈旧注释两处）、`README.md`、`docs/RELEASE-NOTES.md`

- [x] **Step 1: InspectionController.trend 单测**——对齐 WorkOrderControllerTest 款（clamp 7..60/补零/HALF_UP；实码 L 取证）2 测。
- [x] **Step 2: getPrincipal 收敛补刀**——AuthController L48/61/67、UserAdminController:81、PermissionService:31 五处改 `CurrentUser.userId()`（**DashboardController:361 保留**——currentUserId 匿名→null 语义不等价，备案不动）+行内备案。
- [x] **Step 3: 文档两笔**——README 一键块补「mvn -pl server -am package -DskipTests」打包行；RELEASE-NOTES `uk_business_no`→`uk_pob_event_biz（event_type+business_no）`。
- [x] **Step 4: 回归+build+commit**

```powershell
mvn -q "-pl" modules/module-ops,modules/module-system "-am" ... test   # 43→45±/system 35
git commit -m "chore(phase4): T7 sweep（trend 单测/getPrincipal 收敛/文档两笔，P4-B3）"
```

### Task 8: Gate（Phase Ⅳ 收官 + v0.3.0）

**Files:**
- Modify: `docs/superpowers/plans/2026-10-17-openwater-phase1-PROGRESS.md`（Phase Ⅳ Gate 段）、本 plan（checkbox 全勾）

- [x] **Step 1: verify 全绿**（新基线 287±，逐模块对齐）+**Step 2: build 零错**。
- [x] **Step 3: 启动**——容器复活→jar 直启→HTTP 探针 login 200→boot.err 0B→**Flyway 仍 15 行**（零新迁移验证）。
- [x] **Step 4: 冒烟**——①改密闭环：admin 旧密码错→400「旧密码不正确」；正确→200；**新密码重登成功**（后还原 admin123）②价档 status=0 列表含停用档 1 行（先经 admin 停用一个演示档）③changes?current=1&size=5→PageResult total≥1 ④role/{id}/menus 回显 menuIds 非空 ⑤360 抽屉 meterReads/bills 两段非空（V14 演示链）⑥outbox maxRetry 终态 DB 级（造 PENDING 行→标记 retry_count=10→job 后仍不重扫）⑦operator 复查 403 面（payment create 等）。
- [x] **Step 5: 启停一轮**（report=false→404+ops 200→还原）+**Step 6: 回收**（java_left=0+8080 FREE）。
- [x] **Step 7: 落盘+tag**——PROGRESS Phase Ⅳ Gate 段+plan 全勾+定点 commit「docs(phase4): T8 Gate 验收（v0.3.0 交付，Phase Ⅳ 收官）」→`git tag -a v0.3.0 -m "OpenWater v0.3.0：端点扩展+hardening 收尾"`→describe 实证→**push origin master --tags**（发布纪律对齐）。

---
