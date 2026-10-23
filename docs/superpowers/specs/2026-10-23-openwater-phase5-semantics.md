# OpenWater Phase ⑤：旧源语义瑕疵修正批 spec（2026-10-23）

## 1. 范围与授权

- Phase ③ 台账登记的两处旧源语义瑕疵（BillingServiceImpl settle status CASE / rollback 不降级）+ 两处单测残余覆盖点（billing settle rows==0 / iccard recharge rows==0）。
- **破「port 保真」先例的授权依据**：两处瑕疵均为资金状态语义错误（部分核销提前置已缴、退款后账单仍显已缴），属明确 bug 而非风格差异；用户已批准修正批（Phase ⑤ 首单）。
- 零迁移、零新端点、旧仓两目录零触碰（旧源仅只读对照）。

## 2. 瑕疵定性与修正定稿（DB 实证 2026-10-23，MySQL 8.0.46）

### 2.1 settle status CASE（瑕疵①）

**实码现状**（BillingServiceImpl L136~142，与旧仓逐字一致）：`SET paid_amount = ...+amt, status = CASE WHEN IFNULL(paid_amount,0)+amt >= ... THEN 1 ELSE status END`——**MySQL SET 左到右求值，status CASE 读到已更新的 paid_amount**，等效判据为 `paid_旧+2×amt ≥ total`：部分核销 amt≥应缴半额即提前置 1（Phase ③ 冒烟实录：paid=20<28 时 status 已 1）。

**DB 实证**（t_sem_probe 复现）：paid=8/total=28/settle 20 → 旧序 paid=28,status=1（对）；paid=0/total=28/settle 20 → 旧序 paid=20,**status=1（错，应 0）**。

**修正**：status CASE 前置于 paid 赋值（CASE 内自持 `IFNULL(paid_amount,0)+{amt}` 读旧值）：

```sql
SET status = CASE WHEN IFNULL(paid_amount,0) + {amt} >= IFNULL(total_amount,0) THEN 1 ELSE status END,
    paid_amount = IFNULL(paid_amount,0) + {amt}
```

语义不变式：已缴清置 1、未缴清保持原态（0/2）——与现注释意图一致，仅修求值序。**settle 逾期单（status=2）全额缴清后置 1**：两序一致，非行为变化。

### 2.2 rollback 不降级（瑕疵②）

**实码现状**（L165~169）：`SET paid_amount = GREATEST(...-amt,0), status = CASE WHEN GREATEST(...-amt,0) >= total THEN 1 ELSE status END`——同样左到右读新值；且「回滚到未缴清→保持 status=1」（已缴单回滚后仍显已缴）。

**修正**（降级规则）：

```sql
SET status = CASE
        WHEN IFNULL(paid_amount,0) - {amt} >= IFNULL(total_amount,0) THEN 1
        WHEN IFNULL(paid_amount,0) - {amt} > 0 THEN 2
        ELSE 0 END,
    paid_amount = GREATEST(IFNULL(paid_amount,0) - {amt}, 0)
```

- 回滚后仍有余额→**置 2 逾期**（欠费状态，催缴可见）；归零→置 0 未缴。作废(3)已被前置守卫拦截不进此分支。
- **口径备案（2026-10-23 审查 I-1 修正）**：2=逾期在本语义中作「欠费中」解；原稿称「与 UrgeController 统计口径 status in(0,2) 天然衔接」**不成立**——实码 UrgeController `buildWrapper`/`summaryOf` 原为 `eq(status,0)`（`in(0,2)` 实存于 AlarmServiceImpl.collectBillOverdue，原稿混淆两处），降级 2 的账单会掉出催缴页。**已随复盘批将 UrgeController 两处改 `in(0,2)`**（与报警扫描口径对齐），备案自此成立。不新增枚举值。
- GREATEST 与 CASE 判据同源同式（CASE 内不套 GREATEST——退款超额时 CASE 读负值走 ELSE 0，paid 列仍由 GREATEST 钳 0，两者不矛盾）。

### 2.3 单测残余覆盖点（Phase ③ 备案⑦收窄）

- **billing settle rows==0**：`settleBillThrowsWhenRowsZero`（update 返回 0 → BILLING_FAILED「账单状态已变化，请刷新后重试」，verify 无二次 selectOne）。
- **iccard recharge rows==0**：`rechargeRowsZeroThrows`（update 返回 0 → IC_CARD_FAILED「卡片不存在」，verify 无流水写入）。consume 侧已有 consumeRejectsInsufficientBalance 覆盖同型分支，不重复。
- **DOI 第二路径**：Phase ③ T2 已补齐两分支（回查命中返 existing/仍空抛「抄表保存失败」，MeterReadServiceImplTest C9 两测），本轮核实无缺口，**从范围剔除**。

## 3. 红线

R-P5-1 V1~V15 零改动零新迁移；R-P5-2 端点契约不变（settle/rollback 入参出参零变化，仅状态终值语义修正）；R-P5-3 旧仓两目录零触碰（只读对照）；R-P5-4 verify 294 递增全绿（billing 20→23、payment 39→40；勘误：原记 302 系笔误，见 PROGRESS 复盘段 I-2）；R-P5-5 前端零改动（status 文案函数既有映射已覆盖 0/1/2）；R-P5-6 定点 add；R-P5-7 中文保真；R-P5-8 凭据零打印；R-P5-9 outbox 既有测零破坏（refund→rollback 链路 rollbackBill 返回值形态不变）。

## 4. 测试与 Gate

- 新增/改造测试 4±：billing 3（settle rows==0/settle CASE 语义经 captor 断言 SQL 片段序/rollback 降级 CASE 三分支 captor）+ payment 1（recharge rows==0）。
- **DB 级语义回归（冒烟）**：演示库造单走 settle 20/28（部分核销→status 必须 0）→ settle 8（缴清→1）→ rollback 28（归零→0）三分支实测；逾期单回滚降级对照。冒烟行即用即清。
- Gate：verify 全绿（298±；勘误：原记 304 系求和笔误）+ build 不涉及前端（零改动跳过，备案）+ jar 启动 Flyway 恰 15 行 + 冒烟 DB 级三分支 + operator 403 抽查 + 回收 + PROGRESS Phase ⑤ 段 + plan 全勾；**tag v0.4.0**（本批为语义修正+测试补齐，若后续叠加功能批则顺延，Gate 现场定）。

## 5. plan 编排预估

T1=取证+spec/plan（本件）/T2=settle 修正+rollback 降级+billing 测×3/T3=iccard recharge rows==0 测×1/T4=Gate。
