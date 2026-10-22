# OpenWater D-A2 第二波：360 抽屉补段 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** profile 补齐 bills/payments/icCards/icTrans 四段（SPI 解耦方案 A），360 抽屉达十段全量；终点 verify 295± 全绿+冒烟十段矩阵，可选 tag v0.3.1。

**Architecture:** 零迁移零新端点；asset 定义 `CustomerCrossDomainReader` SPI 接口、server 启动器写 impl（注入 billing/payment mapper）回装 CustomerServiceImpl；前端 360 抽屉补四 tab。

**Tech Stack:** SpringBoot3/MyBatis-Plus 3.5.7/Vue3+Element Plus+Vite5（同前）。

**spec:** `docs/superpowers/specs/2026-10-22-openwater-da2-wave2.md`（唯一实现口径出处；冲突以 spec 为准）。

---

## 全局纪律（每个 subagent 任务书复述）

1. **禁 `git add -A`/`git add .`**（根级）；旧仓 water-supply-platform/ 与 water-web/ 零触碰；定点逐路径 add+暂存区复核。
2. **V1~V15 迁移冻结，零新迁移**。
3. **spec 红线 R-D2 系列**：R-D2-2 profile 仅增键向后兼容；R-D2-3 asset 禁依赖 billing/payment（SPI 反转），三 pom dependency 零改动；R-D2-4 verify 289 递增；R-D2-8 中文保真（commit 惯例 `type(phaseN): T# 描述（要点，Px-x）`）。
4. **测试命令**：`mvn -q "-pl" modules/module-X "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test`（workdir D:\shuiwu\openwater-server）；前端 `npm --prefix D:\shuiwu\openwater-web run build`。
5. **MP 3.5.7 单测陷阱**：mapper 直 mock 无需 TableInfoHelper；typed any `ArgumentMatchers.<Wrapper<T>>any()`；@Captor 跨 verify 累积→测试内新建。
6. **凭据零打印**（.env 不回显）；基线：HEAD=24e2a20（v0.3.0），verify 289（common 33/web 15/security 20/data 3/cache 7/system 35/asset 27/metering 32/billing 20/payment 39/ops 45/report 13）。
7. 工作区遗留脏文件（旧仓+web views 等 M 态+?? 无关目录）**不是本波产物，勿提交勿触碰**。
8. commit 文案=plan 块原文逐字；报告 A~E+末行 RESPONSE: PASS/FAIL/DONE。

---

### Task 1: spec+plan 定稿（本件，已交付）

- [x] **Step 1: 取证**——四段实体字段/键/排序列实码核验（Bill/PaymentOrder/IcCard/IcCardTrans 四实体+四 mapper+三 pom 依赖方向+UrgeController L57/L227 唯一反向点）；前端 360 抽屉既有五段结构+词源（V9/V11 种子菜单实码，修正 HANDOVER 的 V8/V10/V14 记述）。
- [x] **Step 2: spec 落盘**——`docs/superpowers/specs/2026-10-22-openwater-da2-wave2.md`（方案 A 定案+SPI 签名+四段口径+词源修正备案）。
- [x] **Step 3: plan 落盘**——本件（checkbox 体例，四任务编排）。
- [x] **Step 4: 用户确认方案 A**——SPI 接口在 asset/实现在 server 的解耦形态经用户确认后动工（AskUserQuestion 记录：2026-10-22 用户选「方案 A：SPI 解耦」）。

### Task 2: SPI 接口+server impl+CustomerServiceImpl 改造+双端测

**Files:**
- Create: `openwater-server/modules/module-asset/src/main/java/org/openwater/asset/service/CustomerCrossDomainReader.java`
- Create: `openwater-server/server/src/main/java/org/openwater/server/crossdomain/CustomerCrossDomainReaderImpl.java`
- Modify: `openwater-server/modules/module-asset/src/main/java/org/openwater/asset/service/impl/CustomerServiceImpl.java`（注入+profile 尾部 putAll+四处备案注释收口）
- Modify: `openwater-server/modules/module-asset/src/main/java/org/openwater/asset/service/CustomerService.java`（javadoc 收口）
- Modify: `openwater-server/modules/module-asset/pom.xml`（description 备案段收口，dependency 零改动）
- Modify: `openwater-server/server/pom.xml`（加 spring-boot-starter-test，test scope）
- Create: `openwater-server/server/src/test/java/org/openwater/server/crossdomain/CustomerCrossDomainReaderImplTest.java`
- Test: `openwater-server/modules/module-asset/src/test/java/org/openwater/asset/service/impl/CustomerServiceImplTest.java`

- [ ] **Step 1: SPI 接口（TDD 先写 asset 测）**——CustomerServiceImplTest 构造器加 `CustomerCrossDomainReader` mock；改既有 2 profile 测（stub readSections 返回四键 Map）+新增 2 测（四段有数据全键断言；reader 返回 null 零异常）。

```java
// CustomerCrossDomainReader.java（javadoc 写明 SPI 契约：实现由 server 提供，asset 禁依赖 billing/payment）
public interface CustomerCrossDomainReader {
    Map<String, Object> readSections(String customerNo);
}
```

- [ ] **Step 2: CustomerServiceImpl 改造**——`@RequiredArgsConstructor` 加 `private final CustomerCrossDomainReader crossDomainReader;`；profile 尾部：

```java
Map<String, Object> cross = crossDomainReader.readSections(no);
if (cross != null) {
    result.putAll(cross);
}
```

- [ ] **Step 3: server impl+测**——CustomerCrossDomainReaderImpl 注入四 mapper；四段口径：bills(eq customerNo, orderByDesc billMonth, LIMIT 10)/payments(eq customerNo, orderByDesc createTime, LIMIT 10)/icCards(eq customerNo, orderByDesc createTime, 一次查全集)/icTrans(in cardNo, orderByDesc createTime, LIMIT 10；无卡短路空列表)；customerNo 空白→四键空列表；LinkedHashMap 保序 bills→payments→icCards→icTrans。server pom 加 test 依赖；impl 4 测（三段有数据+两步查含无卡短路；typed any）。
- [ ] **Step 4: 双端验证**——`mvn -q "-pl" modules/module-asset "-am" ... test`（asset 27→29）+`mvn -q "-pl" server "-am" ... test`（server 0→4）+三 pom dependency 面复核（R-D2-3）。
- [ ] **Step 5: 注释收口+commit**——类 javadoc/profile 内嵌/pom description/接口 javadoc 四处备案收口（「留第二波」→「第二波已落地 SPI 方案 A」）；定点 add 五路径；`feat(asset): T2 profile 跨域四段 SPI 补段（bills/payments/icCards/icTrans，方案 A 解耦，D2-T2）`+`feat(server): T2 跨域 SPI 实现与测试基建（D2-T2）` 两笔。

### Task 3: 前端四 tab+build

**Files:**
- Modify: `openwater-web/src/views/customer/index.vue`（抽屉 el-tabs 补四 tab+script 五组文案函数+备案注释收口）
- Modify: `openwater-web/src/api/customer.ts`（头部备案注释补一行 profile 十段）

- [ ] **Step 1: 四 tab**—— Bills 按 spec §4 列真值（size=small+border+max-height=320；fmtTime；el-tag effect=plain；词「账单记录/支付记录/IC卡档案/交易流水」）；插在「变更申请」tab 后。
- [ ] **Step 2: 文案函数**——billStatusText/payStatusText/payStatusType/payChannelText/cardStatusText/cardStatusType/transTypeText（带域前缀，口径=spec §4 复用映射；amount 带符号着色 ±#67c23a/#f56c6c 复用 iccard 流水弹窗式样）；icTrans 两步查结果直接读 profileData.icTrans（后端已拼卡号，前端零二次请求）。
- [ ] **Step 3: api 备案+build**——customer.ts 头部补「profile 返回扩至十段（D-A2 第二波 SPI）」；`npm --prefix D:\shuiwu\openwater-web run build` 零错。
- [ ] **Step 4: commit**——定点 add 两路径；`feat(web): T3 360 抽屉补四 tab（账单/支付/IC卡/流水，词源 V9/V11 实码，D2-T3）`。

### Task 4: Gate（verify 递增+冒烟十段矩阵+回收+PROGRESS）

- [ ] **Step 1: verify 全量**——13 模块逐一 `mvn test`，295± 全绿（计数对齐：asset 29/server 4/其余不变）。
- [ ] **Step 2: 打包+启动冒烟**——`mvn -pl server -am package -DskipTests`→env 启 jar（boot.err 0 字节/Flyway 恰 15 行/login 200）→**profile 十段矩阵**：profile(CUST-DM-001) 十键全在+bills/payments/icCards/icTrans 非空且键面正确；空数据客户对照零异常；operator 抽查一项权限面不动。
- [ ] **Step 3: 回收+tag 决策**——Stop-Process 回收 java（java_left=0/8080 FREE）；冒烟行清理；tag v0.3.1 与否现场定（纯增量无 schema 变更）。
- [ ] **Step 4: PROGRESS 收口+plan 全勾**——phase1-PROGRESS.md 尾部追加「D-A2 Wave2 Gate」段（红线核验/冒烟实测/备案/结论四小节，体例同 Phase Ⅳ Gate）；本 plan checkbox 全勾；commit `docs(phase4): T4 D-A2 第二波 Gate 验收（profile 十段全量，D2-T4）`；SPEC/plan 两文档定点 add 一笔 `docs(superpowers): D-A2 第二波 spec+plan 落盘（方案 A 定案，D2-T1）`（可与 T4 合笔）。
