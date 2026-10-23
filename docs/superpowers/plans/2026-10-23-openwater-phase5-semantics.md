# OpenWater Phase ⑤ 旧源语义瑕疵修正批 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** settle status CASE 求值序修正 + rollback 降级规则 + 两处 rows==0 单测缺口；verify 298± 全绿（勘误：原记 304）+ DB 级语义回归冒烟。

**Architecture:** 零迁移零新端点零前端改动；仅 BillingServiceImpl 两处 setSql 重排/重写 + billing/payment 测试各补；tag v0.4.0 与否 Gate 现场定。

**Tech Stack:** SpringBoot3/MyBatis-Plus 3.5.7/MySQL 8（同前）。

**spec:** `docs/superpowers/specs/2026-10-23-openwater-phase5-semantics.md`（唯一口径出处）。

---

## 全局纪律（每个 subagent 任务书复述）

1. **禁 `git add -A`/`git add .`**（根级）；旧仓 water-supply-platform/ 与 water-web/ 零触碰（只读对照除外）；定点逐路径 add+暂存区复核。
2. **V1~V15 迁移冻结**；端点契约不变；前端零改动。
3. **测试命令**：`mvn -q "-pl" modules/module-X "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test`（workdir D:\shuiwu\openwater-server）。
4. **MP 陷阱**：baseMapper 用 ReflectionTestUtils.setField(service,"baseMapper",mapper)（BillingServiceImplTest 先例）；UpdateWrapper 参数用 ArgumentCaptor<UpdateWrapper> 捕获断言 SQL 片段（getSqlSet/getExpression 或 getParamNameValuePairs 择实码可行者，先查 API 再落笔）；IService.selectOne 与 mapper.selectOne mock 已有先例。
5. commit 文案=plan 块原文逐字（中文，`type(phaseN): T# 描述（要点，P5-x）`）；凭据零打印。
6. 基线：HEAD=1988065，verify 294（asset 28/billing 20/payment 39/其余见 D-A2 Gate 段；勘误：原记 302）；容器 deploy-mysql-1/redis-1 需手动拉起（Exited 255 先例）。

---

### Task 1: 取证+spec/plan（本件，已交付）

- [x] **Step 1: 取证**——settle/rollback 实码与旧仓逐字对照；MySQL 8.0.46 t_sem_probe DB 实证（SET 左到右：paid 前置→status CASE 读新值，paid=0+settle20→status=1 瑕疵复现；status 前置→读旧值语义正确）；DOI 第二路径 Phase ③ T2 已覆盖（C9 两测），剔除出范围。
- [x] **Step 2: spec 落盘**——`docs/superpowers/specs/2026-10-23-openwater-phase5-semantics.md`（两处修正 SQL 定稿+降级规则口径备案+测试范围裁定）。
- [x] **Step 3: plan 落盘**——本件。

### Task 2: settle 修正+rollback 降级+billing 测×3

**Files:**
- Modify: `openwater-server/modules/module-billing/src/main/java/org/openwater/billing/service/impl/BillingServiceImpl.java`（L136~142 settle 重排；L163~169 rollback 重写+备案注释更新）
- Test: `openwater-server/modules/module-billing/src/test/java/org/openwater/billing/service/impl/BillingServiceImplTest.java`

- [x] **Step 1: settle 重排**——status CASE 前置、paid_amount 后置（spec §2.1 SQL 逐字）；注释更新：求值序修正备案（P5，DB 实证）替代原「避免把逾期单错误降级」句。
- [x] **Step 2: rollback 重写**——降级 CASE 三分支（spec §2.2 SQL 逐字）；L164 备案注释改「Phase ⑤ 修正：回滚降级（有余额→2 逾期，归零→0 未缴）」。
- [x] **Step 3: billing 测×3**——①`settleBillThrowsWhenRowsZero`（update→0，BILLING_FAILED+消息含「状态已变化」，verify 无二次 selectOne）②`settleStatusCaseReadsOldPaid`（ArgumentCaptor<UpdateWrapper> 断言 getSqlSet 首片段为 status=、次片段为 paid_amount=，且 CASE 含 IFNULL(paid_amount,0)+参数 而非含 paid_amount 赋值后的新值引用）③`rollbackStatusDowngradesPartialAndZero`（同式断言三态 CASE 片段存在：THEN 1 / THEN 2 / ELSE 0）。captor 断言以实码 API 取证后落笔，不可行则降级为 setSql 串包含断言（备案）。
- [x] **Step 4: 验证+commit**——billing 模块 test 全绿（20→23）；定点 add 两路径；`fix(billing): T2 settle 求值序修正+回滚降级规则（旧源语义瑕疵批，P5-T2）`。

### Task 3: iccard recharge rows==0 测×1

**Files:**
- Test: `openwater-server/modules/module-payment/src/test/java/org/openwater/payment/service/impl/IcCardServiceImplTest.java`

- [x] **Step 1: 补测**——`rechargeRowsZeroThrows`（selectOne 返可交易卡、update→0 → IC_CARD_FAILED「卡片不存在：CARD-1」，verify(transMapper, never()).insert）；对齐 consumeRejectsInsufficientBalance 式样。
- [x] **Step 2: 验证+commit**——payment 模块 test 全绿（39→40）；定点 add 一路径；`test(payment): T3 iccard recharge rows==0 缺口补齐（P5-T3）`。

### Task 4: Gate（verify 全量+DB 级语义回归冒烟+PROGRESS）

- [x] **Step 1: verify 全量**——13 模块逐一 test，298 全绿（billing 23/payment 40/其余不动）。
- [x] **Step 2: 打包+启动**——package -DskipTests；确认容器 Up（Exited 先例→docker start）；启 jar（boot.err 0B/Flyway 恰 15 行/login 200）。
- [x] **Step 3: DB 级语义回归（冒烟核心）**——演示库造临时单（INSERT t_bill 显式 id 990002 段避撞）：①settle 20（total 28）→ **status 必须 0**（修正点实证）；②settle 8 → status=1；③rollback 28 → status=0/paid=0；④逾期单（status=2）rollback 部分款 → status=2→保持 2（CASE ELSE 分支保原态路径核验：仍有余额→2）；⑤清理临时行。**注意**：settle/rollback 走 API（admin token），响应+DB 双证。
- [x] **Step 4: 收口**——operator 403 抽查一项；回收 java_left=0/8080 FREE；临时行清零复核；PROGRESS 尾部追加「Phase ⑤ Gate」段（四小节体例）；plan 全勾；`docs(phase5): T4 Gate 验收（语义修正批，P5-T4）`；tag v0.4.0 现场定（本批纯修正倾向不打，留功能批）；定点 add+推送 origin master。
