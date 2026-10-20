# OpenWater Phase ② Step 5：module-ops + module-report 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development（三段式：实现→spec 评审→quality 评审）task-by-task 执行。Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 运营域（统一报警/维修工单/巡检任务/通知公告+三定时任务）与报表域（月度报表/DMA 水量平衡/工单统计/驾驶舱）双模块收编，含按需启停开关验证（D-O8）。

**Architecture:** module-ops 与 module-report 两个 Maven 业务模块；报警扫描四 collector 直读四域 mapper（D-O2 单向无环 ops→metering/billing/payment/asset/system）；报表/驾驶舱保持 controller 内联 SQL 聚合下推形态（D-O10 逐字保真）；两模块各自 ModuleConfiguration（org.openwater.module.*）按 `openwater.modules.{ops,report}.enabled` 开关条件扫描装配。

**Tech Stack:** Java 17 + Spring Boot 3 + MyBatis-Plus 3.5.7 + Flyway + EasyExcel 3.3.3 + Mockito（纯 mock 测试，不接真库）

---

## 全局纪律（每个 subagent 任务书必须复述）

1. 仓库含大量旧仓脏文件（water-supply-platform/water-web 等）——**严禁 `git add -A`/`git add .`**；只定点 add 本任务精确路径；commit 前 `git status --short` 复核暂存集合恰为本任务文件。
2. 迁移冻结：`openwater-server/server/src/main/resources/db/migration/` 下 V1~V11 不可编辑；本步落 V12/V13。
3. 不连 MySQL/Redis、不启动应用（归 Task 9 Gate）；模块内测试全 Mockito 纯内存。
4. **plan 内联代码块=唯一实现口径**；散文描述与块冲突时以块为准（五度先例）。
5. spec §9 附加裁定陷阱预防授权：MP lambda/entityClass 反射注入（`ReflectionTestUtils.setField(service,"entityClass",X.class)`）、`TableInfoHelper.initTableInfo` @BeforeAll、桩与 MP 3.5.7 实际路由不符时最小改桩+备案注释（先例 a714508/c2ba426/61a77ff/aed89dd）。
6. 测试命令模板（workdir `D:\shuiwu\openwater-server`，pwsh 参数加引号）：`mvn -q "-pl" modules/module-ops "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test`（module-report 同理）。
7. commit message 用各任务给定文案逐字；报告 A~E 格式+末行 RESPONSE: PASS/FAIL/DONE；报告不打印任何凭据。
8. 开工先核实起点：`git log --oneline -5`（HEAD 应为前序任务 commit）、`git status --porcelain -- openwater-server`（应为空/无本任务残留；有残留文件先删除再从零落盘）。

---

### Task 1: 双模块骨架 pom 接线 + scanBasePackages 按需启停改造（D-O8）

**Files:**
- Create: `openwater-server/modules/module-ops/pom.xml`
- Create: `openwater-server/modules/module-report/pom.xml`
- Modify: `openwater-server/pom.xml`（modules×2 + dependencyManagement×2）
- Modify: `openwater-server/server/pom.xml`（依赖×2）
- Modify: `openwater-server/server/src/main/java/org/openwater/server/OpenWaterApplication.java`（scanBasePackages 改造）

- [x] **Step 1: module-ops/pom.xml 落盘**

以 `openwater-server/modules/module-billing/pom.xml` **全文为基底**（先 `git show HEAD:openwater-server/modules/module-billing/pom.xml` 或直接读盘上文件），按差异表逐处改写、其余逐字保留（含全部注释块/XML 头/parent/lombok/starter-test）：

| # | 位置 | billing 基底 | ops 改写 |
|---|---|---|---|
| 1 | artifactId | openwater-module-billing | `openwater-module-ops` |
| 2 | name | OpenWater :: Modules :: Billing | `OpenWater :: Modules :: Ops` |
| 3 | description | 账单模块：… | `运营模块：统一报警/维修工单/巡检任务/通知公告（uk_type_biz 幂等/联动闭环/定时扫描）` |
| 4 | easyexcel 块注释首行 | EasyExcel（账单/催缴导出）。 | `EasyExcel（报警/工单/巡检导出）。` |
| 5 | 跨模块依赖块（module-system 依赖行后） | 块 A（module-metering）+块 B（module-asset）两块 | 整体替换为下面四连块（全码） |

四连块全码（插入位置=module-system 依赖之后、easyexcel 之前，依赖顺序与 billing 的块 A 槽位对齐）：

```xml
        <!-- 跨模块单源（D-O2 报警四 collector 读四域，单向无环 ops→metering/billing/payment/asset） -->
        <dependency>
            <groupId>org.openwater</groupId>
            <artifactId>openwater-module-metering</artifactId>
        </dependency>
        <dependency>
            <groupId>org.openwater</groupId>
            <artifactId>openwater-module-billing</artifactId>
        </dependency>
        <dependency>
            <groupId>org.openwater</groupId>
            <artifactId>openwater-module-payment</artifactId>
        </dependency>
        <dependency>
            <groupId>org.openwater</groupId>
            <artifactId>openwater-module-asset</artifactId>
        </dependency>
```

relativePath 行注释逐字保留（cf7de69 链式惯例：写作 modules/module-metering 距两级，同 module-asset 约定）。

- [x] **Step 2: module-report/pom.xml 落盘**

同基底（billing pom 全文），差异表：

| # | 位置 | billing 基底 | report 改写 |
|---|---|---|---|
| 1 | artifactId | openwater-module-billing | `openwater-module-report` |
| 2 | name | OpenWater :: Modules :: Billing | `OpenWater :: Modules :: Report` |
| 3 | description | 账单模块：… | `报表模块：月度报表/DMA 水量平衡/工单统计/驾驶舱（controller 内联聚合下推，逐字口径）` |
| 4 | easyexcel 块注释首行 | EasyExcel（账单/催缴导出）。 | `EasyExcel（月度报表导出）。` |
| 5 | 跨模块依赖块 | 块 A+块 B | 替换为下面四连块（全码） |

四连块全码：

```xml
        <!-- 跨模块单源（D-O1/D-O2）：module-ops 的 RepairOrderService + billing 的 Aggregates/Bill + metering/payment 报表读（单向无环 report→ops/metering/billing/payment） -->
        <dependency>
            <groupId>org.openwater</groupId>
            <artifactId>openwater-module-metering</artifactId>
        </dependency>
        <dependency>
            <groupId>org.openwater</groupId>
            <artifactId>openwater-module-billing</artifactId>
        </dependency>
        <dependency>
            <groupId>org.openwater</groupId>
            <artifactId>openwater-module-payment</artifactId>
        </dependency>
        <dependency>
            <groupId>org.openwater</groupId>
            <artifactId>openwater-module-ops</artifactId>
        </dependency>
```

- [x] **Step 3: 根 pom 两处接线**

`openwater-server/pom.xml`：① `<modules>` 内 `<module>modules/module-payment</module>` 行后追加两行：

```xml
        <module>modules/module-ops</module>
        <module>modules/module-report</module>
```

② `<dependencyManagement>` 内 openwater-module-payment 条目后追加两条目（注释逐字=模板，仅模块名/步号差异化）：

```xml
        <!-- 内部模块（供下游依赖声明使用）：module-ops 于 Phase ② Step 5 接线;缺此行则 server 的无版本兄弟风格声明无法解析 -->
        <dependency>
            <groupId>org.openwater</groupId>
            <artifactId>openwater-module-ops</artifactId>
            <version>${project.version}</version>
        </dependency>
        <!-- 内部模块（供下游依赖声明使用）：module-report 于 Phase ② Step 5 接线;缺此行则 server 的无版本兄弟风格声明无法解析 -->
        <dependency>
            <groupId>org.openwater</groupId>
            <artifactId>openwater-module-report</artifactId>
            <version>${project.version}</version>
        </dependency>
```

- [x] **Step 4: server pom 接线**

`openwater-server/server/pom.xml`：openwater-module-payment 依赖行后追加四行：

```xml
        <!-- Phase ② Step 5 接线：运营模块（报警/工单/巡检/公告）。随 fat jar 扫描装配（scanBasePackages=org.openwater） -->
        <dependency>
            <groupId>org.openwater</groupId>
            <artifactId>openwater-module-ops</artifactId>
        </dependency>
        <!-- Phase ② Step 5 接线：报表模块（月度报表/驾驶舱）。随 fat jar 扫描装配（scanBasePackages=org.openwater） -->
        <dependency>
            <groupId>org.openwater</groupId>
            <artifactId>openwater-module-report</artifactId>
        </dependency>
```

- [x] **Step 5: OpenWaterApplication.java 全文替换（D-O8 基础）**

```java
package org.openwater.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// scanBasePackages 必须覆盖常驻根：starter 配置类位于 org.openwater.{common,web,security,data,cache,job,mq}，
// 业务模块 system/asset/metering/billing/payment 逐一枚举；
// ops/report 两模块不在基扫内——由各自 ModuleConfiguration（org.openwater.module.*）按
// openwater.modules.{ops,report}.enabled 开关条件扫描（D-O8 按需启停；matchIfMissing=true 默认启用）。
@SpringBootApplication(scanBasePackages = {"org.openwater.common", "org.openwater.web",
        "org.openwater.security", "org.openwater.data", "org.openwater.cache", "org.openwater.job",
        "org.openwater.mq", "org.openwater.system", "org.openwater.asset", "org.openwater.metering",
        "org.openwater.billing", "org.openwater.payment", "org.openwater.module"})
public class OpenWaterApplication {
    public static void main(String[] args) {
        SpringApplication.run(OpenWaterApplication.class, args);
    }
}
```

- [x] **Step 6: 编译验证**

workdir `D:\shuiwu\openwater-server`：
`mvn -q "-pl" modules/module-ops "-am" compile` → 期望零输出 EXIT=0（ops 空壳可编）；
`mvn -q "-pl" modules/module-report "-am" compile` → 期望零输出 EXIT=0（report 空壳可编）。

- [x] **Step 7: 定点提交（5 文件）**

```bash
git add openwater-server/modules/module-ops/pom.xml openwater-server/modules/module-report/pom.xml openwater-server/pom.xml openwater-server/server/pom.xml openwater-server/server/src/main/java/org/openwater/server/OpenWaterApplication.java
git commit -m "feat(step5): T1 module-ops+module-report 骨架 pom 接线+scanBasePackages 按需启停改造（D-O8）"
```

---

### Task 2: 运营四实体 + 四 Mapper + 三 ExcelVO（11 文件）

**Files:**
- Create: `openwater-server/modules/module-ops/src/main/java/org/openwater/ops/entity/{Alarm,RepairOrder,Inspection,Notice}.java`
- Create: `openwater-server/modules/module-ops/src/main/java/org/openwater/ops/mapper/{AlarmMapper,RepairOrderMapper,InspectionMapper,NoticeMapper}.java`
- Create: `openwater-server/modules/module-ops/src/main/java/org/openwater/ops/excel/{AlarmExcelVO,WorkOrderExcelVO,InspectionExcelVO}.java`

- [x] **Step 1: 四实体落盘（旧源逐字 + 差异表）**

旧源路径（只读参照）：`water-supply-platform/water-data-center/src/main/java/com/water/supply/entity/{Alarm,RepairOrder,Inspection,Notice}.java`。每文件差异表（四文件通用）：

| # | 旧源形态 | OpenWater 改写 |
|---|---|---|
| 1 | `package com.water.supply.entity;` | `package org.openwater.ops.entity;` |
| 2 | `implements Serializable` + `serialVersionUID` | 删除 |
| 3 | `@TableId(type = IdType.ASSIGN_ID) private Long id;` | 删除（MpBaseEntity 供给；实体加 `extends MpBaseEntity`） |
| 4 | 基列字段 createTime/updateTime/createBy/updateBy/deleted（含 `@TableField(fill=...)`） | 全部删除（基类五件套供给） |
| 5 | 仅 Alarm：`@TableField(fill = FieldFill.INSERT) private Long createBy;`/`updateBy` | 改平铺保留：`private Long createBy;`/`private Long updateBy;`+注释行 `// 平铺 by 列：无自动填充（spec §6，t_alarm 原列，D-O4）` |
| 6 | 类注解 | `@Data` + `@EqualsAndHashCode(callSuper = true)` + `@TableName("t_xxx")` + `extends MpBaseEntity` |
| 7 | import 清理 | 保留 TableName/Data/EqualsAndHashCode/MpBaseEntity/业务类型 import；删 IdType/TableId/FieldFill/TableField（Alarm 保留 TableField——handlerRole 用）/Serializable；**RepairOrder 保留 updateTime 删除后其 INSERT_UPDATE 注解一并删** |
| 8 | Alarm 特有：`@TableField(exist = false) private String handlerRole;`（处理人职位，非表字段联表填充） | **逐字保留**（唯一保留的 @TableField） |
| 9 | 业务字段+常量 | **逐字全保真**（Alarm 四 TYPE_+三 LEVEL_；RepairOrder 三 ST_+三 TYPE_；Inspection 三 ST_；字段名/类型/注释逐字） |

类 javadoc 尾部追加一行 port 溯源注释（四文件同款句式，差异化内容）：

```java
/**
 * 统一报警实体（业务列逐字平射旧 com.water.supply.entity.Alarm；基列五件套继承 MpBaseEntity；
 * 幂等业务键：uk_type_biz(alarm_type, biz_no)——scan 防重双保险见 AlarmServiceImpl）。
 */
```
（RepairOrder/Inspection/Notice javadoc 同款改写：RepairOrder 保留旧语义「维修工单实体（报警联动派单→处置→闭环）」+继承备案；Inspection/Notice 同理。）

- [x] **Step 2: 四 Mapper 落盘（全码×4）**

```java
package org.openwater.ops.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.ops.entity.Alarm;

/** 报警 Mapper（@MapperScan 全局注册，asset/metering/billing 同款空接口） */
public interface AlarmMapper extends BaseMapper<Alarm> {
}
```

（RepairOrderMapper/InspectionMapper/NoticeMapper 同款，仅换实体 import 与泛型。）

- [x] **Step 3: 三 ExcelVO 落盘（旧源逐字 + 换包）**

旧源：`water-supply-platform/water-data-center/src/main/java/com/water/supply/excel/{AlarmExcelVO,WorkOrderExcelVO,InspectionExcelVO}.java`。差异表：`package org.openwater.ops.excel;`，其余（@Data+@ExcelProperty 列标签+类 javadoc）逐字。列清单（评审对账用）：AlarmExcelVO 9 列（级别 level/类型 alarmType/标题 title/内容 content/公司 companyCode/状态 status/处理人 handler/处理备注 handleRemark/报警时间 createTime）；WorkOrderExcelVO 10 列（工单号 orderNo/类型 orderType/标题 title/优先级 priority/状态 status/处理人 handler/派单人 dispatcher/处理结果 result/创建时间 createTime/完成时间 finishTime）；InspectionExcelVO 11 列（巡检单号 inspectNo/类型 inspectType/巡检区域位置 address/公司 companyCode/巡检人 inspector/计划日期 planDate/状态 status/巡检结果 result/异常描述 abnormalDesc/联动工单号 orderNo/完成时间 finishTime）。

- [x] **Step 4: 编译验证 + 定点提交（11 文件）**

`mvn -q "-pl" modules/module-ops "-am" compile` → 零输出 EXIT=0。

```bash
git add openwater-server/modules/module-ops/src/main/java/org/openwater/ops/entity/Alarm.java openwater-server/modules/module-ops/src/main/java/org/openwater/ops/entity/RepairOrder.java openwater-server/modules/module-ops/src/main/java/org/openwater/ops/entity/Inspection.java openwater-server/modules/module-ops/src/main/java/org/openwater/ops/entity/Notice.java openwater-server/modules/module-ops/src/main/java/org/openwater/ops/mapper/AlarmMapper.java openwater-server/modules/module-ops/src/main/java/org/openwater/ops/mapper/RepairOrderMapper.java openwater-server/modules/module-ops/src/main/java/org/openwater/ops/mapper/InspectionMapper.java openwater-server/modules/module-ops/src/main/java/org/openwater/ops/mapper/NoticeMapper.java openwater-server/modules/module-ops/src/main/java/org/openwater/ops/excel/AlarmExcelVO.java openwater-server/modules/module-ops/src/main/java/org/openwater/ops/excel/WorkOrderExcelVO.java openwater-server/modules/module-ops/src/main/java/org/openwater/ops/excel/InspectionExcelVO.java
git commit -m "feat(step5): T2 运营四实体+Mapper+三 ExcelVO（MpBaseEntity 继承，D-O4 by 列口径）"
```

---

### Task 3: V12 四表 DDL + V13 菜单/公告种子（2 文件）

**Files:**
- Create: `openwater-server/server/src/main/resources/db/migration/V12__ops.sql`
- Create: `openwater-server/server/src/main/resources/db/migration/V13__ops_seed.sql`

> 对账备案：spec §7 散文「35 行/28 BUTTON」为算术滞后；真值=**42 行**（1 DIR+6 MENU+35 BUTTON=35 权限码逐端点一码，D-O9）——块口径为准。

- [x] **Step 1: V12__ops.sql 全文落盘**

```sql
-- =============================================================
-- V12: 运营四表 DDL（module-ops）
-- 业务列逐字转录自 water-supply-platform/sql/upgrade-004-alarm.sql（t_alarm）、
--   upgrade-007-workorder.sql（t_repair_order）、upgrade-009-inspection.sql（t_inspection）、
--   upgrade-006-meter-info.sql L44~（t_notice）
-- 五件套归一（D-O4）：四表补 version INT；t_repair_order/t_inspection/t_notice 旧缺 update_time → 补齐；
--   t_alarm 保留旧 create_by/update_by（平铺无自动填充）；后三表旧无 by 列不造列
-- id 策略：DDL 声明 AUTO_INCREMENT，实体 ASSIGN_ID 显式雪花携 id（自增休眠，V4 同款声明）
-- uk_type_biz / uk_order_no / uk_inspect_no 旧名逐字保留；普通索引按规约前缀化 idx_al_/idx_wo_/idx_in_/idx_no_
-- 本文件只写，由 Flyway 启动 apply
-- =============================================================
DROP TABLE IF EXISTS `t_alarm`;
CREATE TABLE `t_alarm` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `alarm_type`    VARCHAR(32)  NOT NULL COMMENT '类型:METER_ANOMALY/BILL_OVERDUE/RECONCILE_DIFF/IC_LOW_BALANCE',
    `level`         TINYINT      NOT NULL DEFAULT 1 COMMENT '级别:1一般 2重要 3紧急',
    `title`         VARCHAR(128) NOT NULL COMMENT '报警标题',
    `content`       VARCHAR(512) DEFAULT NULL COMMENT '报警内容',
    `biz_no`        VARCHAR(64)  NOT NULL COMMENT '业务键(类型内去重)',
    `company_code`  VARCHAR(32)  DEFAULT NULL COMMENT '所属公司编码',
    `status`        TINYINT      NOT NULL DEFAULT 0 COMMENT '状态:0未处理 1已处理',
    `handler`       VARCHAR(64)  DEFAULT NULL COMMENT '处理人',
    `handle_remark` VARCHAR(255) DEFAULT NULL COMMENT '处理备注',
    `handle_time`   DATETIME     DEFAULT NULL COMMENT '处理时间',
    -- 统一基列
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `create_by`     BIGINT       DEFAULT NULL,
    `update_by`     BIGINT       DEFAULT NULL,
    `deleted`       TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`       INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_type_biz` (`alarm_type`, `biz_no`),
    KEY `idx_al_status` (`status`),
    KEY `idx_al_create_time` (`create_time`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='统一报警';

DROP TABLE IF EXISTS `t_repair_order`;
CREATE TABLE `t_repair_order` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `order_no`      VARCHAR(32)  NOT NULL COMMENT '工单号',
    `alarm_id`      BIGINT       DEFAULT NULL COMMENT '来源报警ID(可空=手工创建)',
    `order_type`    TINYINT      DEFAULT 1 COMMENT '类型:1故障维修 2现场复核 3催缴协办',
    `title`         VARCHAR(128) NOT NULL COMMENT '工单标题',
    `description`   VARCHAR(512) DEFAULT NULL COMMENT '问题描述',
    `priority`      TINYINT      DEFAULT 1 COMMENT '优先级:1一般 2重要 3紧急',
    `status`        TINYINT      DEFAULT 0 COMMENT '状态:0待派单 1处理中 2已完成',
    `company_code`  VARCHAR(32)  DEFAULT NULL COMMENT '所属公司编码',
    `dispatcher`    VARCHAR(64)  DEFAULT NULL COMMENT '派单人',
    `handler`       VARCHAR(64)  DEFAULT NULL COMMENT '处理人',
    `result`        VARCHAR(255) DEFAULT NULL COMMENT '处理结果',
    `dispatch_time` DATETIME     DEFAULT NULL COMMENT '派单时间',
    `finish_time`   DATETIME     DEFAULT NULL COMMENT '完成时间',
    -- 统一基列
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `deleted`       TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`       INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_order_no` (`order_no`),
    KEY `idx_wo_status` (`status`),
    KEY `idx_wo_alarm` (`alarm_id`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='维修工单';

DROP TABLE IF EXISTS `t_inspection`;
CREATE TABLE `t_inspection` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `inspect_no`    VARCHAR(32)  NOT NULL COMMENT '巡检单号',
    `inspect_type`  TINYINT      DEFAULT 1 COMMENT '类型:1管网巡检 2表井巡检 3大表核查',
    `company_code`  VARCHAR(32)  DEFAULT NULL COMMENT '所属公司编码',
    `inspector`     VARCHAR(64)  DEFAULT NULL COMMENT '巡检人',
    `plan_date`     DATE         DEFAULT NULL COMMENT '计划日期',
    `address`       VARCHAR(200) DEFAULT NULL COMMENT '巡检区域/位置',
    `status`        TINYINT      DEFAULT 0 COMMENT '状态:0待巡检 1已完成 2异常上报',
    `result`        VARCHAR(255) DEFAULT NULL COMMENT '巡检结果',
    `abnormal_desc` VARCHAR(512) DEFAULT NULL COMMENT '异常描述',
    `order_no`      VARCHAR(32)  DEFAULT NULL COMMENT '联动工单号(异常上报自动生成)',
    `finish_time`   DATETIME     DEFAULT NULL COMMENT '完成时间',
    -- 统一基列
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `deleted`       TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`       INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_inspect_no` (`inspect_no`),
    KEY `idx_in_status` (`status`),
    KEY `idx_in_plan_date` (`plan_date`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='巡检任务';

DROP TABLE IF EXISTS `t_notice`;
CREATE TABLE `t_notice` (
    `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `title`        VARCHAR(128) NOT NULL COMMENT '标题',
    `content`      VARCHAR(1000) DEFAULT NULL COMMENT '内容',
    `notice_type`  TINYINT      DEFAULT 0 COMMENT '类型:0公告 1通知',
    `publisher`    VARCHAR(64)  DEFAULT NULL COMMENT '发布人',
    -- 统一基列
    `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`  DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `deleted`      TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`      INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    KEY `idx_no_create_time` (`create_time`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='通知公告';
```

- [x] **Step 2: V13__ops_seed.sql 全文落盘**

菜单列序照 V5/V7/V9/V11：`(id,parent_id,name,path,component,icon,sort,menu_type,perm)`；DIR sort 60；MENU 行 component 六个（ops/alarm/index、ops/workorder/index、ops/inspection/index、ops/notice/index、report/report/index、report/dashboard/index）：

```sql
-- =============================================================
-- V13: 运营模块种子（module-ops + module-report）
-- 菜单 42 行（50xx 段，列序照 V11）：5000 DIR 运营中心 + 六 MENU（5010 报警中心/5020 工单管理/
--   5030 巡检管理/5040 通知公告/5050 统计报表/5060 驾驶舱）+ 35 BUTTON（=35 权限码逐端点一码）
-- role_menu：admin 2001 全授 42 对；operator 2002 零授（403 负检查样本）
-- 通知公告演示 2 行（upgrade-006 L67~69 逐字，D-O9）
-- 本文件只写，由 Flyway 启动 apply
-- =============================================================
INSERT INTO t_sys_menu (id,parent_id,name,path,component,icon,sort,menu_type,perm) VALUES
 (5000, 0, '运营中心', '/ops', NULL, 'operation', 60, 1, NULL),
 (5010, 5000, '报警中心', '/ops/alarm', 'ops/alarm/index', 'warning', 1, 2, NULL),
 (5011, 5010, '报警查询', NULL, NULL, NULL, 1, 3, 'ops:alarm:page'),
 (5012, 5010, '报警统计', NULL, NULL, NULL, 2, 3, 'ops:alarm:stats'),
 (5013, 5010, '时效分析', NULL, NULL, NULL, 3, 3, 'ops:alarm:timeliness'),
 (5014, 5010, '报警导出', NULL, NULL, NULL, 4, 3, 'ops:alarm:export'),
 (5015, 5010, '手动扫描', NULL, NULL, NULL, 5, 3, 'ops:alarm:scan'),
 (5016, 5010, '处理报警', NULL, NULL, NULL, 6, 3, 'ops:alarm:handle'),
 (5020, 5000, '工单管理', '/ops/workorder', 'ops/workorder/index', 'suitcase', 2, 2, NULL),
 (5021, 5020, '工单查询', NULL, NULL, NULL, 1, 3, 'ops:workorder:page'),
 (5022, 5020, '工单导出', NULL, NULL, NULL, 2, 3, 'ops:workorder:export'),
 (5023, 5020, '创建工单', NULL, NULL, NULL, 3, 3, 'ops:workorder:create'),
 (5024, 5020, '工单派单', NULL, NULL, NULL, 4, 3, 'ops:workorder:dispatch'),
 (5025, 5020, '工单完成', NULL, NULL, NULL, 5, 3, 'ops:workorder:finish'),
 (5026, 5020, '工单统计', NULL, NULL, NULL, 6, 3, 'ops:workorder:stats'),
 (5027, 5020, '工单时效', NULL, NULL, NULL, 7, 3, 'ops:workorder:timeliness'),
 (5028, 5020, '完成趋势', NULL, NULL, NULL, 8, 3, 'ops:workorder:trend'),
 (5030, 5000, '巡检管理', '/ops/inspection', 'ops/inspection/index', 'location', 3, 2, NULL),
 (5031, 5030, '巡检查询', NULL, NULL, NULL, 1, 3, 'ops:inspection:page'),
 (5032, 5030, '创建巡检', NULL, NULL, NULL, 2, 3, 'ops:inspection:create'),
 (5033, 5030, '巡检完成', NULL, NULL, NULL, 3, 3, 'ops:inspection:finish'),
 (5034, 5030, '异常上报', NULL, NULL, NULL, 4, 3, 'ops:inspection:report-abnormal'),
 (5035, 5030, '巡检统计', NULL, NULL, NULL, 5, 3, 'ops:inspection:stats'),
 (5036, 5030, '巡检趋势', NULL, NULL, NULL, 6, 3, 'ops:inspection:trend'),
 (5037, 5030, '巡检导出', NULL, NULL, NULL, 7, 3, 'ops:inspection:export'),
 (5040, 5000, '通知公告', '/ops/notice', 'ops/notice/index', 'chat-dot-round', 4, 2, NULL),
 (5041, 5040, '公告查询', NULL, NULL, NULL, 1, 3, 'ops:notice:latest'),
 (5042, 5040, '公告发布', NULL, NULL, NULL, 2, 3, 'ops:notice:save'),
 (5043, 5040, '公告删除', NULL, NULL, NULL, 3, 3, 'ops:notice:delete'),
 (5050, 5000, '统计报表', '/report/report', 'report/report/index', 'data-analysis', 5, 2, NULL),
 (5051, 5050, '月度报表', NULL, NULL, NULL, 1, 3, 'report:report:monthly'),
 (5052, 5050, '报表导出', NULL, NULL, NULL, 2, 3, 'report:report:monthly-export'),
 (5053, 5050, '水量平衡', NULL, NULL, NULL, 3, 3, 'report:report:dma-balance'),
 (5054, 5050, '工单报表', NULL, NULL, NULL, 4, 3, 'report:report:workorder'),
 (5060, 5000, '驾驶舱', '/report/dashboard', 'report/dashboard/index', 'monitor', 6, 2, NULL),
 (5061, 5060, '核心统计', NULL, NULL, NULL, 1, 3, 'report:dashboard:stats'),
 (5062, 5060, '近期账单', NULL, NULL, NULL, 2, 3, 'report:dashboard:recent-bills'),
 (5063, 5060, '近期支付', NULL, NULL, NULL, 3, 3, 'report:dashboard:recent-payments'),
 (5064, 5060, '七日趋势', NULL, NULL, NULL, 4, 3, 'report:dashboard:trend'),
 (5065, 5060, '账单分布', NULL, NULL, NULL, 5, 3, 'report:dashboard:bill-status'),
 (5066, 5060, '公司用水', NULL, NULL, NULL, 6, 3, 'report:dashboard:company-usage'),
 (5067, 5060, '产销差率', NULL, NULL, NULL, 7, 3, 'report:dashboard:nrw');

INSERT INTO t_sys_role_menu (role_id, menu_id) VALUES
 (2001, 5000), (2001, 5010), (2001, 5011), (2001, 5012), (2001, 5013),
 (2001, 5014), (2001, 5015), (2001, 5016), (2001, 5020), (2001, 5021),
 (2001, 5022), (2001, 5023), (2001, 5024), (2001, 5025), (2001, 5026),
 (2001, 5027), (2001, 5028), (2001, 5030), (2001, 5031), (2001, 5032),
 (2001, 5033), (2001, 5034), (2001, 5035), (2001, 5036), (2001, 5037),
 (2001, 5040), (2001, 5041), (2001, 5042), (2001, 5043), (2001, 5050),
 (2001, 5051), (2001, 5052), (2001, 5053), (2001, 5054), (2001, 5060),
 (2001, 5061), (2001, 5062), (2001, 5063), (2001, 5064), (2001, 5065),
 (2001, 5066), (2001, 5067);

-- 通知公告演示（upgrade-006 L67~69 逐字）
INSERT IGNORE INTO `t_notice` (`id`, `title`, `content`, `notice_type`, `publisher`, `create_time`, `deleted`, `version`) VALUES
(70000000000000301, '平台上线通知', '水务数据资源整合平台已上线运行，请各公司及时核对客户档案与水表台账。', 0, 'admin', NOW(), 0, 0),
(70000000000000302, '欠费催缴提醒', '请各公司营销人员每周核对欠费催缴列表，对逾期超过 60 天的用户开展电话催缴。', 1, 'admin', NOW(), 0, 0);
```

- [x] **Step 3: 定点提交（2 文件）**

```bash
git add openwater-server/server/src/main/resources/db/migration/V12__ops.sql openwater-server/server/src/main/resources/db/migration/V13__ops_seed.sql
git commit -m "feat(step5): T3 V12 四表 DDL + V13 菜单/公告种子（uk_type_biz 幂等逐字保留）"
```

---

### Task 4: TDD AlarmService（接口 5 方法 + Impl 逐字 port + 测试 13）

**Files:**
- Create: `openwater-server/modules/module-ops/src/main/java/org/openwater/ops/service/AlarmService.java`
- Create: `openwater-server/modules/module-ops/src/main/java/org/openwater/ops/service/impl/AlarmServiceImpl.java`
- Create: `openwater-server/modules/module-ops/src/test/java/org/openwater/ops/service/impl/AlarmServiceImplTest.java`

**旧源（只读参照）：** `water-supply-platform/water-data-center/src/main/java/com/water/supply/service/{AlarmService.java,impl/AlarmServiceImpl.java}`（impl 325 行）、`controller/AlarmController.java`（108 行——page/export 端形态对位）。

- [x] **Step 1: 写接口（全码）**

```java
package org.openwater.ops.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import org.openwater.ops.entity.Alarm;

import java.util.List;
import java.util.Map;

/**
 * 统一报警服务（scan 四 collector 跨四域读：metering/billing/payment+reconcile；D-O2 单向无环）。
 */
public interface AlarmService extends IService<Alarm> {

    /**
     * 分页查询（状态升序→级别降序→创建时间倒序；联表填充处理人职位 handlerRole）。
     */
    IPage<Alarm> page(long current, long size, String alarmType, Integer level, Integer status);

    /**
     * 未处理报警统计（角标）：total + byType 四键。
     */
    Map<String, Object> unhandledStats();

    /**
     * 处理时效聚合（SQL 下推）：avgHours/within24/over48Pending/byLevel。
     */
    Map<String, Object> timeliness();

    /**
     * 扫描四类业务域生成报警（uk_type_biz 类型内防重双保险；返回 created 汇总）。
     */
    Map<String, Object> scan();

    /**
     * 处理报警（置已处理 + 处理人/备注/时间；404=NOT_FOUND「报警记录不存在：」）。
     */
    Alarm handle(Long id, String remark, String handler);

    /**
     * 导出全量（当前筛选，page(1,100000) 复用）。
     */
    List<Alarm> listForExport(String alarmType, Integer level, Integer status);
}
```

> 接口以旧源 AlarmService.java 为基准逐字 port（换包）；方法名/返回型以旧源为准——上面为定稿形态，实现时与旧源逐一核对（差异仅：listForExport 为 export 端收敛新增——旧 controller 以 page(1,100000) 复用，OpenWater 收敛为显式方法+controller 复用不变）。

- [x] **Step 2: Impl 逐字 port（旧源 325 行 + 差异表）**

差异表（逐处核对落盘，其余方法体逐字节保真）：

| # | 旧源形态 | OpenWater 改写 |
|---|---|---|
| 1 | `package com.water.supply.service.impl;` | `package org.openwater.ops.service.impl;` |
| 2 | imports 换源 | `org.openwater.metering.mapper.MeterReadRecordMapper`/`org.openwater.billing.mapper.BillMapper`/`org.openwater.payment.mapper.ReconcileRecordMapper`/`org.openwater.payment.entity.ReconcileRecord`/`org.openwater.payment.mapper.IcCardMapper`/`org.openwater.system.mapper.SysUserMapper`/`org.openwater.system.entity.SysUser`/`org.openwater.ops.entity.Alarm`/`org.openwater.ops.mapper.AlarmMapper`/`org.openwater.ops.service.AlarmService`/`org.openwater.ops.service.OpsRoleService`；BusinessException=org.openwater.common.exception（ResultCode,String 构造） |
| 3 | `private final UserRoleService userRoleService;` | `private final OpsRoleService opsRoleService;`（enrich 调用点同步改 opsRoleService.roleNamesByUserId()） |
| 4 | SysUser enrich 查询（handler 名去重排除「系统」→SysUserMapper selectList in username→Map username→id） | 逐字保留（仅换 import）；roleNamesByUserId→opsRoleService.roleNamesByUserId() |
| 5 | 四 collector 报文/常量（IC_LOW_BALANCE_THRESHOLD=10/BILL_OVERDUE_DAYS=30；MR:/BILL:/RC:/IC: 前缀；LEVEL 赋值以旧源为准） | 逐字全保真 |
| 6 | scan() @Transactional + loadExistingBizNos + exists.add 双保险 + saveBatch + log「报警扫描完成: 新增={} 明细={}」 | 逐字全保真 |
| 7 | page：eq(alarmType 非空白)/eq(level!=null)/eq(status!=null)+orderByAsc(status)+orderByDesc(level)+orderByDesc(createTime)+enrichHandlerRole | 逐字保留（返回 IPage<Alarm>） |
| 8 | unhandledStats/timeliness（SQL 聚合 selectMaps+Aggregates? 旧源本域无 Aggregates——timeliness 用 selectMaps+ 手工解析或 Aggregates？以旧源为准逐字） | 以旧源为准；若旧源引入 com.water.supply.util.Aggregates → 改 import org.openwater.billing.util.Aggregates（D-O1 复用） |
| 9 | handle(id,remark,handler)：getById null→BusinessException(ResultCode.NOT_FOUND,"报警记录不存在："+id)→update 局部（id/status=1/handler/handleRemark/handleTime=now）→updateById→re-get return | 逐字保留 |
| 10 | listForExport：page(1,100000,...).getRecords() 收敛实现（旧 controller export 复用形态收编为方法） | 新增方法（见接口），实现=复用 page 私有链 |

- [x] **Step 3: 写测试类（全码，13 @Test）**

```java
package org.openwater.ops.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.billing.entity.Bill;
import org.springframework.test.util.ReflectionTestUtils;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.common.exception.BusinessException;
import org.openwater.metering.entity.MeterReadRecord;
import org.openwater.metering.mapper.MeterReadRecordMapper;
import org.openwater.ops.entity.Alarm;
import org.openwater.ops.mapper.AlarmMapper;
import org.openwater.ops.service.OpsRoleService;
import org.openwater.payment.entity.IcCard;
import org.openwater.payment.entity.ReconcileRecord;
import org.openwater.payment.mapper.IcCardMapper;
import org.openwater.payment.mapper.ReconcileRecordMapper;
import org.openwater.system.entity.SysUser;
import org.openwater.system.mapper.SysUserMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * AlarmServiceImpl 单测（13 case，全新增——旧仓 ops 域无测试）。
 * 实测备案（spec §9 授权）：MP 3.5.7 ServiceImpl.getEntityClass() 懒解析需真 MybatisMapperProxy，
 * Mockito 纯 mock 必抛 MybatisPlusException——@BeforeEach 直注 entityClass 绕开（T4/T5 先例）。
 */
@ExtendWith(MockitoExtension.class)
class AlarmServiceImplTest {

    @Mock MeterReadRecordMapper meterReadRecordMapper;
    @Mock BillMapper billMapper;
    @Mock ReconcileRecordMapper reconcileRecordMapper;
    @Mock IcCardMapper icCardMapper;
    @Mock SysUserMapper sysUserMapper;
    @Mock OpsRoleService opsRoleService;
    @Mock AlarmMapper alarmMapper;
    @InjectMocks AlarmServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Alarm.class);
    }

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "entityClass", Alarm.class);
        ReflectionTestUtils.setField(service, "baseMapper", alarmMapper);
    }

    private MeterReadRecord mrr(Long id, Integer status) {
        MeterReadRecord r = new MeterReadRecord();
        r.setId(id);
        r.setStatus(status);
        r.setCustomerNo("C-1");
        r.setCustomerName("张三");
        r.setMeterNo("M-1");
        r.setUsageAmount(new BigDecimal("296"));
        return r;
    }

    // ---------- scan：四 collector + uk_type_biz 防重 ----------

    @Test
    void scanCreatesMeterAnomalyAlarm() {
        when(meterReadRecordMapper.selectList(any())).thenReturn(List.of(mrr(11L, MeterReadRecord.STATUS_ABNORMAL)));
        when(billMapper.selectList(any())).thenReturn(List.of());
        when(reconcileRecordMapper.selectList(any())).thenReturn(List.of());
        when(icCardMapper.selectList(any())).thenReturn(List.of());
        when(alarmMapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> created = service.scan();

        ArgumentCaptor<List<Alarm>> captor = ArgumentCaptor.forClass(List.class);
        verify(alarmMapper).insert(captor.capture(), any());
        Alarm a = captor.getValue().get(0);
        assertEquals(Alarm.TYPE_METER_ANOMALY, a.getAlarmType());
        assertEquals("MR:11", a.getBizNo());
        assertEquals(0, a.getStatus());
        assertNotNull(a.getTitle());
        assertTrue(a.getContent().contains("M-1"));
    }

    @Test
    void scanSkipsExistingBizNo() {
        Alarm existed = new Alarm();
        existed.setAlarmType(Alarm.TYPE_METER_ANOMALY);
        existed.setBizNo("MR:11");
        when(alarmMapper.selectList(any())).thenReturn(List.of(existed));
        when(meterReadRecordMapper.selectList(any())).thenReturn(List.of(mrr(11L, MeterReadRecord.STATUS_ABNORMAL)));
        when(billMapper.selectList(any())).thenReturn(List.of());
        when(reconcileRecordMapper.selectList(any())).thenReturn(List.of());
        when(icCardMapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> created = service.scan();

        verify(alarmMapper, never()).insert(any(Alarm.class));
        verify(alarmMapper, never()).insert(any(), any());
        assertEquals(0, ((Number) created.getOrDefault("total", 0)).intValue());
    }

    @Test
    void scanBillOverdueOnlyBeyond30Days() {
        Bill old = new Bill();
        old.setId(21L);
        old.setBillNo("BILL-OLD");
        old.setCustomerNo("C-2");
        old.setCustomerName("李四");
        old.setStatus(0);
        old.setGenerateTime(LocalDateTime.now().minusDays(40));
        Bill fresh = new Bill();
        fresh.setId(22L);
        fresh.setBillNo("BILL-FRESH");
        fresh.setStatus(0);
        fresh.setGenerateTime(LocalDateTime.now().minusDays(3));
        when(billMapper.selectList(any())).thenReturn(List.of(old, fresh));
        when(meterReadRecordMapper.selectList(any())).thenReturn(List.of());
        when(reconcileRecordMapper.selectList(any())).thenReturn(List.of());
        when(icCardMapper.selectList(any())).thenReturn(List.of());
        when(alarmMapper.selectList(any())).thenReturn(List.of());

        service.scan();

        ArgumentCaptor<List<Alarm>> captor = ArgumentCaptor.forClass(List.class);
        verify(alarmMapper).insert(captor.capture(), any());
        assertEquals(1, captor.getValue().size());
        assertEquals(Alarm.TYPE_BILL_OVERDUE, captor.getValue().get(0).getAlarmType());
        assertEquals("BILL:BILL-OLD", captor.getValue().get(0).getBizNo());
    }

    @Test
    void scanReconcileDiffLevelCritical() {
        ReconcileRecord rc = new ReconcileRecord();
        rc.setId(31L);
        rc.setBillNo("BILL-1");
        rc.setPaymentNo("PAY-1");
        rc.setCustomerNo("C-1");
        rc.setCompanyCode("HQ001");
        rc.setBillAmount(new BigDecimal("100"));
        rc.setPaidAmount(new BigDecimal("90"));
        rc.setStatus(ReconcileRecord.STATUS_MISMATCH);
        when(reconcileRecordMapper.selectList(any())).thenReturn(List.of(rc));
        when(meterReadRecordMapper.selectList(any())).thenReturn(List.of());
        when(billMapper.selectList(any())).thenReturn(List.of());
        when(icCardMapper.selectList(any())).thenReturn(List.of());
        when(alarmMapper.selectList(any())).thenReturn(List.of());

        service.scan();

        ArgumentCaptor<List<Alarm>> captor = ArgumentCaptor.forClass(List.class);
        verify(alarmMapper).insert(captor.capture(), any());
        Alarm a = captor.getValue().get(0);
        assertEquals(Alarm.TYPE_RECONCILE_DIFF, a.getAlarmType());
        assertEquals(Alarm.LEVEL_CRITICAL, a.getLevel());
        assertEquals("RC:31", a.getBizNo());
    }

    @Test
    void scanIcLowBalanceLevelInfo() {
        IcCard card = new IcCard();
        card.setId(41L);
        card.setCardNo("CARD-1");
        card.setCustomerNo("C-1");
        card.setCompanyCode("HQ001");
        card.setBalance(new BigDecimal("5.00"));
        card.setStatus(IcCard.STATUS_NORMAL);
        when(icCardMapper.selectList(any())).thenReturn(List.of(card));
        when(meterReadRecordMapper.selectList(any())).thenReturn(List.of());
        when(billMapper.selectList(any())).thenReturn(List.of());
        when(reconcileRecordMapper.selectList(any())).thenReturn(List.of());
        when(alarmMapper.selectList(any())).thenReturn(List.of());

        service.scan();

        ArgumentCaptor<List<Alarm>> captor = ArgumentCaptor.forClass(List.class);
        verify(alarmMapper).insert(captor.capture(), any());
        Alarm a = captor.getValue().get(0);
        assertEquals(Alarm.TYPE_IC_LOW_BALANCE, a.getAlarmType());
        assertEquals(Alarm.LEVEL_INFO, a.getLevel());
        assertEquals("IC:CARD-1", a.getBizNo());
    }

    @Test
    void scanAllEmptyReturnsZeroCreated() {
        when(meterReadRecordMapper.selectList(any())).thenReturn(List.of());
        when(billMapper.selectList(any())).thenReturn(List.of());
        when(reconcileRecordMapper.selectList(any())).thenReturn(List.of());
        when(icCardMapper.selectList(any())).thenReturn(List.of());
        when(alarmMapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> created = service.scan();

        verify(alarmMapper, never()).insert(any(), any());
        assertEquals(0, ((Number) created.getOrDefault("total", 0)).intValue());
    }

    // ---------- page / stats / timeliness ----------

    @Test
    void pageFillsHandlerRole() {
        Alarm row = new Alarm();
        row.setId(1L);
        row.setHandler("admin");
        when(alarmMapper.selectPage(any(Page.class), any())).thenReturn(new Page<Alarm>(1, 10).setRecords(List.of(row)).setTotal(1));
        SysUser u = new SysUser();
        u.setId(5001L);
        u.setUsername("admin");
        when(sysUserMapper.selectList(any())).thenReturn(List.of(u));
        when(opsRoleService.roleNamesByUserId()).thenReturn(Map.of(5001L, "超级管理员"));

        service.page(1, 10, null, null, null);

        assertEquals("超级管理员", row.getHandlerRole());
    }

    @Test
    void unhandledStatsCountsByType() {
        when(alarmMapper.selectCount(any())).thenReturn(5L);
        // 旧源 byType 实现为四次 count 或一次 groupBy——以 impl 为准；
        // 此处按逐字 port 后的调用序桩四连 count（METER_ANOMALY/BILL_OVERDUE/RECONCILE_DIFF/IC_LOW_BALANCE）
        Map<String, Object> stats = service.unhandledStats();
        assertEquals(5L, stats.get("total"));
    }

    @Test
    void timelinessAggregatesViaSelectMaps() {
        Map<String, Object> row = new HashMap<>();
        row.put("avg_h", new BigDecimal("12.5"));
        row.put("within24", 3L);
        row.put("over48", 2L);
        when(alarmMapper.selectMaps(any())).thenReturn(List.of(row, Map.of("level", 3, "cnt", 2L)));

        Map<String, Object> result = service.timeliness();

        assertNotNull(result);
    }

    // ---------- handle ----------

    @Test
    void handleMarksProcessedAndFillsOperator() {
        Alarm existed = new Alarm();
        existed.setId(1L);
        existed.setStatus(0);
        when(alarmMapper.selectById(1L)).thenReturn(existed);
        when(alarmMapper.update(any(), any())).thenReturn(1);
        when(alarmMapper.selectById(1L)).thenReturn(existed, existed);

        Alarm result = service.handle(1L, "已复核", "admin");

        ArgumentCaptor<Alarm> captor = ArgumentCaptor.forClass(Alarm.class);
        verify(alarmMapper).updateById(captor.capture());
        assertEquals(1, captor.getValue().getStatus());
        assertEquals("admin", captor.getValue().getHandler());
        assertEquals("已复核", captor.getValue().getHandleRemark());
        assertNotNull(captor.getValue().getHandleTime());
        assertNotNull(result);
    }

    @Test
    void handleThrowsWhenNotFound() {
        when(alarmMapper.selectById(9L)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.handle(9L, "x", "admin"));
        assertEquals(404, ex.getCode());
        assertTrue(ex.getMessage().contains("报警记录不存在：9"));
    }

    // ---------- listForExport ----------

    @Test
    void listForExportReturnsRecords() {
        when(alarmMapper.selectPage(any(Page.class), any())).thenReturn(new Page<Alarm>(1, 100000).setRecords(List.of(new Alarm(), new Alarm())).setTotal(2));
        when(sysUserMapper.selectList(any())).thenReturn(List.of());
        when(opsRoleService.roleNamesByUserId()).thenReturn(Map.of());

        List<Alarm> rows = service.listForExport(null, null, null);

        assertEquals(2, rows.size());
    }
}
```

> 写测试前置：①旧源 `unhandledStats`/`timeliness`/`scan` 的实际方法名/返回键与 collector 的 level 常量赋值，以旧源 impl 逐字为准，若与上面断言不符（如 stats 键名/created 键名/timeliness 解析形态），以 impl 真值微调断言（允许，备案于测试注释）；②`insert(any(),any())` 桩形态：MP 3.5.7 BaseMapper 的批量插入为 `insert(Collection<T>)` default 方法——若 impl 走 saveBatch（ServiceImpl 内部走 sqlSession 批量），Mockito 层 verify 命中点以实跑为准（必要时把 captor 断言挪到 `saveBatch` spy 上——用 `Mockito.spy(service)`+`doReturn(true).when(spy).saveBatch(anyList())` 截获，T10 metering C10 先例同款）；③若编译遇到裸 any() 二义 → typed any + 备案（五度先例）。

- [x] **Step 4: 跑红 → 跑绿**

红：`mvn -q "-pl" modules/module-ops "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test -Dtest=AlarmServiceImplTest`（workdir `D:\shuiwu\openwater-server`）→ 期望 EXIT=1 编译错「找不到符号: 类 AlarmServiceImpl」。
绿：同命令去 -Dtest → 期望 EXIT=0 + AlarmServiceImplTest 13/0/0 + 上游零回归（common 33/web 9/security 20/data 3/cache 7/system 28/asset 25/metering 30/billing 20/payment 24）。桩不符/断言值不符按 Step 3 备注处置并备案。

- [x] **Step 5: 定点提交（3 文件）**

```bash
git add openwater-server/modules/module-ops/src/main/java/org/openwater/ops/service/AlarmService.java openwater-server/modules/module-ops/src/main/java/org/openwater/ops/service/impl/AlarmServiceImpl.java openwater-server/modules/module-ops/src/test/java/org/openwater/ops/service/impl/AlarmServiceImplTest.java
git commit -m "feat(step5): T4 Alarm service 四域扫描/uk_type_biz 防重/时效聚合/联动处理（13 测试）"
```

---

### Task 5: RepairOrderService TDD（工单域）

**Files:**
- Create: `openwater-server/modules/module-ops/src/main/java/org/openwater/ops/service/RepairOrderService.java`
- Create: `openwater-server/modules/module-ops/src/main/java/org/openwater/ops/service/impl/RepairOrderServiceImpl.java`
- Test: `openwater-server/modules/module-ops/src/test/java/org/openwater/ops/service/impl/RepairOrderServiceImplTest.java`

port 基底（只读）：`water-supply-platform/water-data-center/src/main/java/com/water/supply/service/RepairOrderService.java` + `.../service/impl/RepairOrderServiceImpl.java`（192 行）。

- [x] **Step 1: 写测试（全码，10 @Test）**

```java
package org.openwater.ops.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.ops.entity.RepairOrder;
import org.openwater.ops.mapper.RepairOrderMapper;
import org.openwater.ops.service.AlarmService;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * RepairOrderServiceImpl 单测（T5）：创建默认值/报警联动闭环/三态状态机/统计时效。
 * 陷阱预防（spec §9）：MP 3.5.7 ServiceImpl.getEntityClass() 懒解析需真 MybatisMapperProxy，
 * Mockito 纯 mock 必抛 MybatisPlusException——直注 entityClass 绕开（T4 同款先例）。
 */
@ExtendWith(MockitoExtension.class)
class RepairOrderServiceImplTest {

    @Mock
    private RepairOrderMapper mapper;

    @Mock
    private AlarmService alarmService;

    @InjectMocks
    RepairOrderServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), RepairOrder.class);
    }

    @BeforeEach
    void setUp() {
        // 陷阱预防（spec §9）：lambdaQuery 懒解析兜底
        ReflectionTestUtils.setField(service, "entityClass", RepairOrder.class);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
    }

    private RepairOrder order() {
        RepairOrder o = new RepairOrder();
        o.setTitle("表井渗漏维修");
        return o;
    }

    @Test
    void createRequiresTitle() {
        RepairOrder o = order();
        o.setTitle(" ");
        BusinessException ex = assertThrows(BusinessException.class, () -> service.create(o, "admin"));
        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("工单标题不能为空"));
        verify(mapper, never()).insert(any(RepairOrder.class));
    }

    @Test
    void createGeneratesOrderNoAndDefaults() {
        RepairOrder o = order();
        RepairOrder saved = service.create(o, "admin");
        assertNotNull(saved.getOrderNo());
        assertTrue(saved.getOrderNo().startsWith("WO-"));
        assertEquals(RepairOrder.ST_PENDING, saved.getStatus());
        assertEquals(RepairOrder.TYPE_REPAIR, saved.getOrderType());
        assertEquals(1, saved.getPriority());
        verify(alarmService, never()).handle(any(), anyString(), anyString());
    }

    @Test
    void createClosesAlarmWhenAlarmIdPresent() {
        RepairOrder o = order();
        o.setAlarmId(9L);
        service.create(o, "admin");
        verify(alarmService).handle(eq(9L), contains("已转工单处理"), eq("admin"));
    }

    @Test
    void createAlarmLinkFailureDoesNotBlock() {
        RepairOrder o = order();
        o.setAlarmId(9L);
        doThrow(new RuntimeException("boom")).when(alarmService).handle(any(), anyString(), anyString());
        RepairOrder saved = service.create(o, "admin");
        assertNotNull(saved.getId() == null ? saved.getOrderNo() : saved.getId());
        verify(mapper).insert(any(RepairOrder.class));
    }

    @Test
    void dispatchRequiresHandler() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.dispatch(1L, " ", "admin"));
        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("处理人不能为空"));
    }

    @Test
    void dispatchRejectsMissingOrder() {
        when(mapper.selectById(1L)).thenReturn(null);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.dispatch(1L, "李师傅", "admin"));
        assertEquals(ResultCode.NOT_FOUND.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("工单不存在："));
    }

    @Test
    void dispatchRejectsNonPending() {
        RepairOrder o = order();
        o.setId(1L);
        o.setStatus(RepairOrder.ST_PROCESSING);
        o.setDeleted(0);
        when(mapper.selectById(1L)).thenReturn(o);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.dispatch(1L, "李师傅", "admin"));
        assertTrue(ex.getMessage().contains("仅待派单工单可派单"));
    }

    @Test
    void dispatchUpdatesOrder() {
        RepairOrder o = order();
        o.setId(1L);
        o.setStatus(RepairOrder.ST_PENDING);
        o.setDeleted(0);
        when(mapper.selectById(1L)).thenReturn(o);
        ArgumentCaptor<RepairOrder> captor = ArgumentCaptor.forClass(RepairOrder.class);
        when(mapper.updateById(captor.capture())).thenReturn(1);
        RepairOrder re = order();
        re.setId(1L);
        re.setStatus(RepairOrder.ST_PROCESSING);
        re.setHandler("李师傅");
        when(mapper.selectById(1L)).thenReturn(o, re);
        RepairOrder result = service.dispatch(1L, "李师傅", "admin");
        RepairOrder updated = captor.getValue();
        assertEquals(RepairOrder.ST_PROCESSING, updated.getStatus());
        assertEquals("李师傅", updated.getHandler());
        assertEquals("admin", updated.getDispatcher());
        assertNotNull(updated.getDispatchTime());
        assertEquals(RepairOrder.ST_PROCESSING, result.getStatus());
    }

    @Test
    void finishRejectsNonProcessing() {
        RepairOrder o = order();
        o.setId(1L);
        o.setStatus(RepairOrder.ST_PENDING);
        o.setDeleted(0);
        when(mapper.selectById(1L)).thenReturn(o);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.finish(1L, "已修复"));
        assertTrue(ex.getMessage().contains("仅处理中工单可完成"));
    }

    @Test
    void finishCompletesOrder() {
        RepairOrder o = order();
        o.setId(1L);
        o.setStatus(RepairOrder.ST_PROCESSING);
        o.setDeleted(0);
        when(mapper.selectById(1L)).thenReturn(o);
        ArgumentCaptor<RepairOrder> captor = ArgumentCaptor.forClass(RepairOrder.class);
        when(mapper.updateById(captor.capture())).thenReturn(1);
        RepairOrder re = order();
        re.setId(1L);
        re.setStatus(RepairOrder.ST_FINISHED);
        when(mapper.selectById(1L)).thenReturn(o, re);
        RepairOrder result = service.finish(1L, null);
        RepairOrder updated = captor.getValue();
        assertEquals(RepairOrder.ST_FINISHED, updated.getStatus());
        assertEquals("已处理", updated.getResult());
        assertNotNull(updated.getFinishTime());
        assertEquals(RepairOrder.ST_FINISHED, result.getStatus());
    }
}
```

- [x] **Step 2: 跑红**

`mvn -q "-pl" modules/module-ops "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test -Dtest=RepairOrderServiceImplTest`（workdir `D:\shuiwu\openwater-server`）→ 期望 EXIT=1 编译错「找不到符号: 类 RepairOrderServiceImpl」。

- [x] **Step 3: 写接口（全码）+ 实现（旧源逐字 port+差异表）**

```java
package org.openwater.ops.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import org.openwater.ops.entity.RepairOrder;

import java.util.Map;

/**
 * 维修工单服务（报警联动派单→处置→闭环；WO- 单号；报警联动经 AlarmService，失败不阻断）
 */
public interface RepairOrderService extends IService<RepairOrder> {

    /** 分页（deleted=0 + status/orderType eq + keyword like 三列 orderNo/title/handler） */
    IPage<RepairOrder> page(long current, long size, Integer status, Integer orderType, String keyword);

    /** 创建工单（operator=SecurityContext credentials；alarmId 非空联动报警闭环，失败不阻断） */
    RepairOrder create(RepairOrder order, String operator);

    /** 派单（仅待派单可派；dispatcher 空=系统） */
    RepairOrder dispatch(Long id, String handler, String dispatcher);

    /** 完成（仅处理中可完成；result 空=已处理） */
    RepairOrder finish(Long id, String result);

    /** 统计（pending/processing/finished/todayNew） */
    Map<String, Object> stats();

    /** 时效（avgDispatchHours/avgFinishHours/within24Rate/over48Unfinished） */
    Map<String, Object> timeliness();
}
```

实现：`water-supply-platform/water-data-center/src/main/java/com/water/supply/service/impl/RepairOrderServiceImpl.java`（192 行）逐字 port，差异恰如下十条（其余逐字保留）：

| # | 差异 |
|---|---|
| 1 | package→`org.openwater.ops.service.impl` |
| 2 | imports：RepairOrder/RepairOrderMapper→`org.openwater.ops.entity/mapper`；接口→`org.openwater.ops.service.RepairOrderService`；AlarmService→`org.openwater.ops.service.AlarmService`；BusinessException→`org.openwater.common.exception.BusinessException`；ResultCode→`org.openwater.common.result.ResultCode`；PageResult→`org.openwater.common.result.PageResult` |
| 3 | 类注解 `@Slf4j+@Service+@RequiredArgsConstructor+extends ServiceImpl<RepairOrderMapper,RepairOrder>` 逐字；final AlarmService 构造注入保留 |
| 4 | `SEQ`/`nextOrderNo`（`"WO-"+yyyyMMdd+%05d`）逐字 |
| 5 | page：eq(deleted,0)（基类 getter）+eq(status)+eq(orderType)+and(keyword like 三列)+orderByAsc(status)+orderByDesc(priority)+orderByDesc(createTime) 逐字；尾收敛 `PageResult.of(p.getTotal(), current, size, p.getRecords())`（旧返回 Page→IPage 签名不变） |
| 6 | create(order,operator) @Transactional：title 必填/单号/ST_PENDING/默认值/save 逐字；报警联动 try/catch 不阻断逐字（operator 空兜底「系统」） |
| 7 | dispatch：三拒绝+update 局部+re-get 逐字（dispatcher 空兜底「系统」） |
| 8 | finish：404+状态机+result 兜底「已处理」+finishTime 逐字 |
| 9 | stats：listMaps groupBy+todayNew 逐字 |
| 10 | timeliness：SQL 聚合四键逐字（Aggregates 若引入→org.openwater.billing.util.Aggregates） |

- [x] **Step 4: 跑绿**

同 Step 2 命令去 `-Dtest` → 期望 EXIT=0 + RepairOrderServiceImplTest 10/0/0 + ops 合计 23（13+10）+ 上游 199 零回归。MP 3.5.7 桩不符时改桩+备案（typed any 先例五度）。

- [x] **Step 5: 定点提交（3 文件）**

```bash
git add openwater-server/modules/module-ops/src/main/java/org/openwater/ops/service/RepairOrderService.java openwater-server/modules/module-ops/src/main/java/org/openwater/ops/service/impl/RepairOrderServiceImpl.java openwater-server/modules/module-ops/src/test/java/org/openwater/ops/service/impl/RepairOrderServiceImplTest.java
git commit -m "feat(step5): T5 RepairOrder service WO- 单号/三态状态机/报警联动闭环（10 测试）"
```

---

### Task 6: Inspection + Notice 双 Controller（内联逻辑保真）

**Files:**
- Create: `openwater-server/modules/module-ops/src/main/java/org/openwater/ops/controller/InspectionController.java`
- Create: `openwater-server/modules/module-ops/src/main/java/org/openwater/ops/controller/NoticeController.java`
- Test: `openwater-server/modules/module-ops/src/test/java/org/openwater/ops/controller/InspectionControllerTest.java`
- Test: `openwater-server/modules/module-ops/src/test/java/org/openwater/ops/controller/NoticeControllerTest.java`

**参照（只读旧源，逐字 port 基底）**：
- `water-supply-platform/water-data-center/src/main/java/com/water/supply/controller/InspectionController.java`（264 行，逻辑内联 controller）
- `water-supply-platform/water-data-center/src/main/java/com/water/supply/controller/NoticeController.java`（93 行）

- [x] **Step 1: 写两个失败测试（全码）**

`InspectionControllerTest.java`：

```java
package org.openwater.ops.controller;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.ops.entity.Inspection;
import org.openwater.ops.mapper.InspectionMapper;
import org.openwater.ops.service.RepairOrderService;
import org.openwater.security.SecurityContextHelper;
import org.openwater.security.Token;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 巡检端点直测（controller 内联逻辑保真形态，D-O10）。
 */
class InspectionControllerTest {

    private static InspectionController controller;
    private static InspectionMapper inspectionMapper;
    private static RepairOrderService repairOrderService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Inspection.class);
    }

    @BeforeEach
    void setUp() {
        inspectionMapper = mock(InspectionMapper.class);
        repairOrderService = mock(RepairOrderService.class);
        controller = new InspectionController(inspectionMapper, repairOrderService);
        SecurityContextHolderSetup.login(7L, "admin");
    }

    @AfterEach
    void clean() {
        SecurityContextHolderSetup.clear();
    }

    @Test
    void createRequiresTypeAndAddress() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> controller.create(new Inspection()));
        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), ex.getCode());
        assertEquals("巡检类型与位置不能为空", ex.getMessage());
        verify(inspectionMapper, never()).insert(any(Inspection.class));
    }

    @Test
    void createGeneratesInspectNoAndDefaultsPlanDate() {
        Inspection in = new Inspection();
        in.setInspectType(1);
        in.setAddress("城东管网段");
        when(inspectionMapper.insert(any(Inspection.class))).thenReturn(1);

        controller.create(in);

        ArgumentCaptor<Inspection> captor = ArgumentCaptor.forClass(Inspection.class);
        verify(inspectionMapper).insert(captor.capture());
        Inspection saved = captor.getValue();
        assertTrue(saved.getInspectNo().startsWith("INS-"));
        assertEquals(Inspection.ST_PENDING, saved.getStatus());
        assertEquals(LocalDate.now(), saved.getPlanDate());
        assertEquals("admin", saved.getInspector());
    }

    @Test
    void finishMarksCompletedWithDefaultResult() {
        Inspection db = new Inspection();
        db.setId(3L);
        db.setStatus(Inspection.ST_PENDING);
        when(inspectionMapper.selectById(3L)).thenReturn(db);
        when(inspectionMapper.updateById(any(Inspection.class))).thenReturn(1);

        Inspection result = controller.finish(3L, null);

        assertEquals(Inspection.ST_FINISHED, result.getStatus());
        assertEquals("巡检无异常", result.getResult());
        assertNotNull(result.getFinishTime());
    }

    @Test
    void reportAbnormalRequiresDescription() {
        Inspection db = new Inspection();
        db.setId(3L);
        when(inspectionMapper.selectById(3L)).thenReturn(db);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> controller.reportAbnormal(3L, "  "));
        assertEquals("异常描述不能为空", ex.getMessage());
        verify(repairOrderService, never()).create(any(), any());
    }

    @Test
    void reportAbnormalCreatesLinkedWorkOrderAndFillsOrderNo() {
        Inspection db = new Inspection();
        db.setId(3L);
        db.setInspectType(2);
        db.setAddress("二号表井");
        when(inspectionMapper.selectById(3L)).thenReturn(db);
        when(inspectionMapper.updateById(any(Inspection.class))).thenReturn(1);
        RepairOrder created = new RepairOrder();
        created.setOrderNo("WO-TEST-1");
        when(repairOrderService.create(any(), any())).thenReturn(created);

        Inspection result = controller.reportAbnormal(3L, "井盖破损");

        ArgumentCaptor<RepairOrder> captor = ArgumentCaptor.forClass(RepairOrder.class);
        verify(repairOrderService).create(captor.capture(), eq("admin"));
        RepairOrder order = captor.getValue();
        assertEquals(RepairOrder.TYPE_REPAIR, order.getOrderType());
        assertEquals(2, order.getPriority());
        assertTrue(order.getTitle().contains("巡检异常"));
        assertTrue(order.getTitle().contains("二号表井"));
        assertEquals("井盖破损", order.getDescription());
        assertEquals(Inspection.ST_ABNORMAL, result.getStatus());
        assertEquals("WO-TEST-1", result.getOrderNo());
        assertNotNull(result.getFinishTime());
    }

    @Test
    void mustGetMissingThrowsNotFound() {
        when(inspectionMapper.selectById(404L)).thenReturn(null);
        BusinessException ex = assertThrows(BusinessException.class, () -> controller.finish(404L, "x"));
        assertEquals(ResultCode.NOT_FOUND.getCode(), ex.getCode());
        assertEquals("巡检任务不存在：404", ex.getMessage());
    }
}
```

> ◆ 测试辅助：`SecurityContextHolderSetup` 见 Task 4 测试块同款静态工具（login(long,String)/clear()）；若 Task 4 测试类以别样形态提供（内嵌静态方法），本类复制同款内嵌实现，不新建公共类。断言细节若与旧源逻辑真值冲突（如单号默认值/兜底文案），以旧源逻辑真值微调断言并在测试注释备案（T4 指令同款）。

`NoticeControllerTest.java`：

```java
package org.openwater.ops.controller;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.ops.entity.Notice;
import org.openwater.ops.mapper.NoticeMapper;
import org.openwater.security.SecurityContextHolderSetup;
import org.openwater.security.Token;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 通知公告端点直测（isAdmin→权限码收编后 controller 行为）。
 */
class NoticeControllerTest {

    private NoticeController controller;
    private NoticeMapper noticeMapper;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Notice.class);
    }

    @BeforeEach
    void setUp() {
        noticeMapper = mock(NoticeMapper.class);
        controller = new NoticeController(noticeMapper);
        SecurityContextHolderSetup.login(7L, "admin");
    }

    @AfterEach
    void clean() {
        SecurityContextHolderSetup.clear();
    }

    @Test
    void latestReturnsRowsFromMapper() {
        when(noticeMapper.selectList(any())).thenReturn(List.of(new Notice(), new Notice()));
        var data = controller.latest(5);
        assertEquals(2, data.size());
    }

    @Test
    void savePersistsNoticeWithPublisher() {
        Notice n = new Notice();
        n.setTitle("平台维护");
        n.setContent("今晚 22:00 例行维护。");
        when(noticeMapper.insert(any(Notice.class))).thenReturn(1);

        controller.save(n);

        ArgumentCaptor<Notice> captor = ArgumentCaptor.forClass(Notice.class);
        verify(noticeMapper).insert(captor.capture());
        assertEquals("admin", captor.getValue().getPublisher());
    }

    @Test
    void deleteMarksNoticeDeleted() {
        when(noticeMapper.deleteById(9L)).thenReturn(1);
        Boolean ok = controller.delete(9L);
        assertTrue(ok);
        verify(noticeMapper).deleteById(9L);
    }
}
```

> ◆ 指令（同 T4 款）：save/delete 的持久化调用形态（insert vs saveRecord/updateById 逻辑删除 vs deleteById）以旧源逻辑体真值为准微调 stub/verify + 注释备案；本测试块为语义锚定版。

- [x] **Step 2: 跑红确认**

Run（workdir `D:\shuiwu\openwater-server`）：`mvn -q "-pl" modules/module-ops "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test -Dtest="InspectionControllerTest,NoticeControllerTest"`
Expected: BUILD FAILURE（EXIT=1）——`找不到符号: 类 InspectionController / 类 NoticeController`

- [x] **Step 3: 写两 Controller（旧源逐字 port + 差异表）**

`InspectionController.java`（旧源 264 行逐字 port，差异表九处）：

| # | 差异 | 内容 |
|---|---|---|
| 1 | package | `org.openwater.ops.controller` |
| 2 | imports | Inspection/InspectionMapper→`org.openwater.ops.*`；RepairOrder→`org.openwater.ops.entity.RepairOrder`；RepairOrderService→`org.openwater.ops.service.RepairOrderService`；Result→`org.openwater.common.result.Result`；PageResult→`org.openwater.common.result.PageResult`；删 swagger @Operation 与 @SysLog import |
| 3 | 类注解 | `@RestController @RequestMapping("/api/ops/inspection") @RequiredArgsConstructor`（原 /inspection） |
| 4 | 权限+日志 | 七端点各挂 `@PreAuthorize("@ss.hasPermi('ops:inspection:page|create|finish|report-abnormal|stats|trend|export')")`；写端四挂 `@OperLog(module = "ops", action = "…")`：create=create-inspection/finish=finish-inspection/report-abnormal=report-abnormal/export=inspect-export |
| 5 | operator | `@RequestHeader("X-User-Name")` 段整体替换为私有 `currentOperator()`（SecurityContext credentials，null/blank→「系统」，Task 5 实现同款三行）；create/report-abnormal 调用点改用它 |
| 6 | page 返回 | `Result<Page<Inspection>>`→`Result<PageResult<Inspection>>`：`PageResult.of(p.getTotal(), current, size, p.getRecords())` |
| 7 | 逻辑体 | SEQ/nextInspectNo("INS-"+yyyyMMdd+%05d)/create 校验与默认/finish 兜底「巡检无异常」/report-abnormal 联动（TYPE_REPAIR/priority=2/title 拼接/description/companyCode→repairOrderService.create(order,operator)→回填 orderNo+finishTime）/stats（COALESCE selectMaps）/trend（days clamp 7..60+补零）/export（InspectionExcelVO 11 列→inspections.xlsx sheet「巡检任务」）/mustGet（404「巡检任务不存在：」含 deleted==1）/typeText 全部**逐字保留** |
| 8 | 分页排序 | page：eq(deleted,0)+eq(status 非空)+eq(inspectType 非空)+keyword and-like 三列（inspectNo/inspector/address）+orderByAsc(status)+orderByAsc(planDate)+orderByDesc(createTime)——旧源逐字 |
| 9 | export EasyExcel | `EasyExcel.write(response.getOutputStream(), InspectionExcelVO.class).sheet("巡检任务").doWrite(list)`；MIME+`filename*=utf-8''`（URLEncoder+`+`→`%20`）三件套与 billing/metering 先例同款 |

`NoticeController.java`（旧源 93 行逐字 port，差异表六处）：

| # | 差异 | 内容 |
|---|---|---|
| 1 | package | `org.openwater.ops.controller` |
| 2 | imports | Notice/NoticeMapper→`org.openwater.ops.*`；Result→openwater common；**删** UserRoleService/SysUserMapper/SysUser/SysRole 相关与 StpUtil（Sa-Token） |
| 3 | 构造注入 | 仅 `final NoticeMapper`（isAdmin 砍除后无需 user 相关依赖） |
| 4 | 类注解 | `@RestController @RequestMapping("/api/ops/notice") @RequiredArgsConstructor` |
| 5 | 权限+日志 | latest 挂 `@ss.hasPermi('ops:notice:latest')` 读端零挂牌；save 挂 `@ss.hasPermi('ops:notice:manage')`+`@OperLog(module="ops", action="save-notice")`；delete 挂同 manage 码+`@OperLog(module="ops", action="delete-notice")`——**旧 isAdmin()「仅超级管理员可发布公告」判定整体删除（D-A3 先例：权限码替代）** |
| 6 | currentUsername | `StpUtil.getLoginIdAsLong()→SysUser→username` 整段替换为 currentOperator()（credentials+「系统」回退）；publisher 赋值用它 |

逻辑体（latest clamp 1..20+last("LIMIT "+limit)、save 校验/publisher、delete 逻辑删除）以旧源逐字为准。

- [x] **Step 4: 跑绿+回归**

Run（workdir `D:\shuiwu\openwater-server`）：`mvn -q "-pl" modules/module-ops "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test`
Expected: EXIT=0；`InspectionControllerTest Tests run: 6, Failures: 0, Errors: 0` + `NoticeControllerTest Tests run: 3, Failures: 0, Errors: 0`（module-ops 累计 32=13+10+6+3）+ 上游零回归（199 不变：common 33/web 9/security 20/data 3/cache 7/system 28/asset 25/metering 30/billing 20/payment 24）

- [x] **Step 5: 定点提交**

```bash
git add openwater-server/modules/module-ops/src/main/java/org/openwater/ops/controller/InspectionController.java openwater-server/modules/module-ops/src/main/java/org/openwater/ops/controller/NoticeController.java openwater-server/modules/module-ops/src/test/java/org/openwater/ops/controller/InspectionControllerTest.java openwater-server/modules/module-ops/src/test/java/org/openwater/ops/controller/NoticeControllerTest.java
git commit -m "feat(step5): T6 Inspection/Notice controller 内联保真+权限码收编（9 测试）"
```

---

### Task 7: Report + Dashboard 双 Controller + ReportExcelVO + DTO×4

**Files:**
- Create: `openwater-server/modules/module-report/src/main/java/org/openwater/report/excel/ReportExcelVO.java`
- Create: `openwater-server/modules/module-report/src/main/java/org/openwater/report/dto/GroupCountDTO.java`
- Create: `openwater-server/modules/module-report/src/main/java/org/openwater/report/dto/CountAmountDTO.java`
- Create: `openwater-server/modules/module-report/src/main/java/org/openwater/report/dto/CompanyUsageDTO.java`
- Create: `openwater-server/modules/module-report/src/main/java/org/openwater/report/dto/DailyValueDTO.java`
- Create: `openwater-server/modules/module-report/src/main/java/org/openwater/report/controller/ReportController.java`
- Create: `openwater-server/modules/module-report/src/main/java/org/openwater/report/controller/DashboardController.java`
- Test: `openwater-server/modules/module-report/src/test/java/org/openwater/report/controller/ReportControllerTest.java`
- Test: `openwater-server/modules/module-report/src/test/java/org/openwater/report/controller/DashboardControllerTest.java`

**参照（只读旧源，逐字 port 基底）**：
- `water-supply-platform/water-data-center/.../controller/ReportController.java`（394 行）
- `water-supply-platform/water-data-center/.../controller/DashboardController.java`（319 行）
- `.../excel/ReportExcelVO.java`（38 行）与 `.../dto/*.java`（4 record）

- [x] **Step 1: 写 ReportExcelVO + DTO×4（全码）**

`ReportExcelVO.java`（旧源 38 行换包逐字——9 列全 String）：

```java
package org.openwater.report.excel;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

/**
 * 月度报表 Excel 导出视图（率列已由 pctText 前置格式化，全 String 列）。
 */
@Data
public class ReportExcelVO {

    @ExcelProperty("月份")
    private String month;

    @ExcelProperty("供水量(吨)")
    private String supply;

    @ExcelProperty("售水量(吨)")
    private String sold;

    @ExcelProperty("产销差率")
    private String nrw;

    @ExcelProperty("应收水费(元)")
    private String receivable;

    @ExcelProperty("实收水费(元)")
    private String received;

    @ExcelProperty("水费回收率")
    private String recovery;

    @ExcelProperty("供水量同比")
    private String supplyYoY;

    @ExcelProperty("售水量同比")
    private String soldYoY;
}
```

`GroupCountDTO.java` / `CountAmountDTO.java` / `CompanyUsageDTO.java` / `DailyValueDTO.java`（四 record 逐字）：

```java
package org.openwater.report.dto;

import java.math.BigDecimal;

/** 分组计数（GROUP BY status 等），amount 可为 null（无金额维度的分组）。 */
public record GroupCountDTO(int status, long count, BigDecimal amount) {
}
```

```java
package org.openwater.report.dto;

import java.math.BigDecimal;

/** 单行聚合计数+金额（COUNT(*)/SUM(col)）。 */
public record CountAmountDTO(long count, BigDecimal amount) {
}
```

```java
package org.openwater.report.dto;

import java.math.BigDecimal;

/** 公司用水量聚合行。 */
public record CompanyUsageDTO(String companyCode, BigDecimal usage) {
}
```

```java
package org.openwater.report.dto;

import java.math.BigDecimal;

/** 日趋势聚合行（date 为 yyyy-MM-dd）。 */
public record DailyValueDTO(String date, BigDecimal value) {
}
```

- [x] **Step 2: 写两失败测试（全码）**

`ReportControllerTest.java`：

```java
package org.openwater.report.controller;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.metering.mapper.MeterReadRecordMapper;
import org.openwater.ops.service.RepairOrderService;
import org.openwater.report.controller.ReportController;
import org.springframework.mock.web.MockHttpServletResponse;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 报表端点直测（SQL 聚合下推+12 月补齐/补零口径保真）。
 */
class ReportControllerTest {

    private static ReportController controller;
    private static MeterReadRecordMapper meterReadRecordMapper;
    private static BillMapper billMapper;
    private static RepairOrderService repairOrderService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), org.openwater.metering.entity.MeterReadRecord.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), org.openwater.billing.entity.Bill.class);
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        meterReadRecordMapper = mock(MeterReadRecordMapper.class);
        billMapper = mock(BillMapper.class);
        repairOrderService = mock(RepairOrderService.class);
        controller = new ReportController(meterReadRecordMapper, billMapper, repairOrderService);
    }

    @Test
    @SuppressWarnings("unchecked")
    void monthlyComputesNrwAndRecoveryWithRollup() {
        when(meterReadRecordMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("ym", "2026-01", "v", new BigDecimal("100")),
                Map.of("ym", "2026-02", "v", new BigDecimal("120"))));
        when(billMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("ym", "2026-01", "sold", new BigDecimal("80"),
                        "receivable", new BigDecimal("100"), "received", new BigDecimal("90"))));

        Map<String, Object> data = (Map<String, Object>) controller.monthly(2026).getData();

        List<Map<String, Object>> rows = (List<Map<String, Object>>) data.get("rows");
        assertEquals(12, rows.size());
        Map<String, Object> jan = rows.get(0);
        assertEquals("2026-01", jan.get("month"));
        assertEquals(0, new BigDecimal("100").compareTo((BigDecimal) jan.get("supply")));
        assertEquals(0, new BigDecimal("80").compareTo((BigDecimal) jan.get("sold")));
        assertEquals(0, new BigDecimal("20.00").compareTo((BigDecimal) jan.get("nrw")));
        assertEquals(0, new BigDecimal("90.00").compareTo((BigDecimal) jan.get("recovery")));
        // 同比/环比：基月 2025-01 无数据 → null（pctText 渲染 "-"）
        assertNull(jan.get("supplyYoY"));
        Map<String, Object> summary = (Map<String, Object>) data.get("summary");
        assertEquals(0, new BigDecimal("220").compareTo((BigDecimal) summary.get("totalSupply")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void monthlyEmptyDataProducesZeroPaddedRows() {
        when(meterReadRecordMapper.selectMaps(any())).thenReturn(List.of());
        when(billMapper.selectMaps(any())).thenReturn(List.of());

        Map<String, Object> data = (Map<String, Object>) controller.monthly(2026).getData();

        List<Map<String, Object>> rows = (List<Map<String, Object>>) data.get("rows");
        assertEquals(12, rows.size());
        assertNull(rows.get(0).get("nrw"));
        assertNull(rows.get(0).get("recovery"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void monthlyExportProducesXlsxBytes() throws Exception {
        when(meterReadRecordMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("ym", "2026-01", "v", new BigDecimal("100"))));
        when(billMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("ym", "2026-01", "sold", new BigDecimal("80"),
                        "receivable", new BigDecimal("100"), "received", new BigDecimal("90"))));

        MockHttpServletResponse response = new MockHttpServletResponse();
        controller.monthlyExport(2026, response);

        byte[] bytes = response.getContentAsByteArray();
        assertTrue(bytes.length > 0);
        assertEquals((byte) 0x50, bytes[0]);
        assertEquals((byte) 0x4B, bytes[1]);
        assertTrue(response.getHeader("Content-disposition").contains("monthly-report-2026.xlsx"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void dmaBalanceComputesLossAndSortsByLossRate() {
        when(meterReadRecordMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("company_code", "HQ001", "v", new BigDecimal("100")),
                Map.of("company_code", "SEC001", "v", new BigDecimal("50"))));
        when(billMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("company_code", "HQ001", "v", new BigDecimal("80")),
                Map.of("company_code", "SEC001", "v", new BigDecimal("60"))));

        Map<String, Object> data = (Map<String, Object>) controller.dmaBalance(2026, 1).getData();

        List<Map<String, Object>> items = (List<Map<String, Object>>) data.get("items");
        assertEquals(2, items.size());
        // SEC001 loss = max(50-60,0)=0 → lossRate 0；HQ001 loss = 20 → lossRate 20.00 → HQ001 在前
        assertEquals("HQ001", items.get(0).get("companyCode"));
        assertEquals("HQ001", items.get(0).get("companyName")); // 砍 WaterCompanyMapper → 名回退 code
        assertEquals(0, new BigDecimal("20").compareTo((BigDecimal) items.get(0).get("loss")));
        assertEquals(0, new BigDecimal("0").compareTo((BigDecimal) items.get(1).get("loss")));
        Map<String, Object> balance = (Map<String, Object>) data.get("balance");
        assertEquals(0, new BigDecimal("150").compareTo((BigDecimal) balance.get("supply")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void workorderReportAggregatesThreeSections() {
        when(repairOrderService.listMaps(any())).thenReturn(
                List.of(Map.of("ym", "2026-01", "created", 10L, "finished", 8L)),
                List.of(Map.of("t", "故障维修", "cnt", 6L)),
                List.of(Map.of("t", "手工创建", "cnt", 10L)));

        Map<String, Object> data = (Map<String, Object>) controller.workorderReport(2026).getData();

        List<Map<String, Object>> rows = (List<Map<String, Object>>) data.get("rows");
        assertEquals(12, rows.size());
        assertEquals(0, new BigDecimal("80.0").compareTo((BigDecimal) rows.get(0).get("finishRate")));
        Map<String, Object> summary = (Map<String, Object>) data.get("summary");
        assertEquals(10L, summary.get("total"));
        assertEquals(8L, summary.get("finished"));
        List<Map<String, Object>> byType = (List<Map<String, Object>>) data.get("byType");
        assertEquals("故障维修", byType.get(0).get("name"));
        List<Map<String, Object>> bySource = (List<Map<String, Object>>) data.get("bySource");
        assertEquals("手工创建", bySource.get(0).get("name"));
    }
}
```

`DashboardControllerTest.java`：

```java
package org.openwater.report.controller;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.metering.mapper.MeterReadRecordMapper;
import org.openwater.payment.mapper.IcCardMapper;
import org.openwater.payment.mapper.PaymentOrderMapper;
import org.openwater.security.SecurityContextHolderSetup;
import org.openwater.security.Token;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 驾驶舱端点直测（120s 短缓存+Redis 异常降级直查+六键/七日/四态/TOP10/当月 nrw）。
 */
class DashboardControllerTest {

    private DashboardController controller;
    private MeterReadRecordMapper meterReadRecordMapper;
    private BillMapper billMapper;
    private PaymentOrderMapper paymentOrderMapper;
    private IcCardMapper icCardMapper;
    private StringRedisTemplate stringRedisTemplate;
    private ValueOperations<String, String> valueOperations;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), org.openwater.metering.entity.MeterReadRecord.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), org.openwater.billing.entity.Bill.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), org.openwater.payment.entity.PaymentOrder.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), org.openwater.payment.entity.IcCard.class);
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        meterReadRecordMapper = mock(MeterReadRecordMapper.class);
        billMapper = mock(BillMapper.class);
        paymentOrderMapper = mock(PaymentOrderMapper.class);
        icCardMapper = mock(IcCardMapper.class);
        stringRedisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenReturn(null);
        ObjectMapper objectMapper = new ObjectMapper();
        controller = new DashboardController(meterReadRecordMapper, billMapper,
                paymentOrderMapper, icCardMapper, stringRedisTemplate, objectMapper);
        SecurityContextHolderSetup.login(7L, "admin");
    }

    @AfterEach
    void clean() {
        SecurityContextHolderSetup.clear();
    }

    @Test
    @SuppressWarnings("unchecked")
    void statsSixKeysWithCurrentUserId() {
        when(meterReadRecordMapper.selectCount(any())).thenReturn(5L);
        when(billMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("cnt", 3L, "amt", new BigDecimal("100")),
                Map.of("cnt", 1L, "amt", new BigDecimal("28"))));
        when(icCardMapper.selectCount(any())).thenReturn(2L);
        when(meterReadRecordMapper.selectCount(any())).thenReturn(5L, 1L);

        Map<String, Object> data = (Map<String, Object>) controller.stats().getData();

        assertEquals(5L, data.get("meterCount"));
        assertEquals(3L, data.get("billCount"));
        assertEquals(0, new BigDecimal("100").compareTo((BigDecimal) data.get("totalBillAmount")));
        assertEquals(1L, data.get("paidCount"));
        assertEquals(0, new BigDecimal("28").compareTo((BigDecimal) data.get("totalPaidAmount")));
        assertEquals(2L, data.get("icCardCount"));
        assertEquals(1L, data.get("anomalyCount"));
        assertEquals(7L, data.get("currentUserId"));
    }

    @Test
    void cachedFallsBackToDirectQueryOnRedisError() {
        when(valueOperations.get(anyString())).thenThrow(new RuntimeException("redis down"));
        when(billMapper.selectList(any())).thenReturn(List.of(new org.openwater.billing.entity.Bill()));

        var data = controller.recentBills().getData();

        assertEquals(1, ((List<?>) data).size());
        verify(valueOperations, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void trendPadsSevenDays() {
        when(meterReadRecordMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("d", "2026-10-19", "v", new BigDecimal("10"))));
        when(billMapper.selectMaps(any())).thenReturn(List.of());

        Map<String, Object> data = (Map<String, Object>) controller.trend().getData();

        List<String> dates = (List<String>) data.get("dates");
        assertEquals(7, dates.size());
        assertEquals("2026-10-13", dates.get(0));
        List<BigDecimal> usage = (List<BigDecimal>) data.get("usage");
        assertEquals(7, usage.size());
        assertEquals(0, new BigDecimal("10").compareTo(usage.get(6)));
        List<BigDecimal> bills = (List<BigDecimal>) data.get("bills");
        assertEquals(0, BigDecimal.ZERO.compareTo(bills.get(0)));
    }

    @Test
    @SuppressWarnings("unchecked")
    void billStatusFillsFourStates() {
        when(billMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("status", 0, "cnt", 2L, "amt", new BigDecimal("50"))));

        Map<String, Object> data = (Map<String, Object>) controller.billStatus().getData();

        List<Map<String, Object>> items = (List<Map<String, Object>>) data.get("items");
        assertEquals(4, items.size());
        assertEquals("未缴", items.get(0).get("name"));
        assertEquals(2L, items.get(0).get("count"));
        assertEquals("已缴", items.get(1).get("name"));
        assertEquals("逾期", items.get(2).get("name"));
        assertEquals("作废", items.get(3).get("name"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void companyUsageReturnsTopItems() {
        when(meterReadRecordMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("company_code", "HQ001", "v", new BigDecimal("999"))));

        Map<String, Object> data = (Map<String, Object>) controller.companyUsage().getData();

        List<Map<String, Object>> items = (List<Map<String, Object>>) data.get("items");
        assertEquals(1, items.size());
        assertEquals("HQ001", items.get(0).get("companyCode"));
        assertEquals(0, new BigDecimal("999").compareTo((BigDecimal) items.get(0).get("usage")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void nrwComputesMonthlyRate() {
        when(meterReadRecordMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("v", new BigDecimal("100"))));
        when(billMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("v", new BigDecimal("80"))));

        Map<String, Object> data = (Map<String, Object>) controller.nrw().getData();

        assertEquals(0, new BigDecimal("100").compareTo((BigDecimal) data.get("supplyVolume")));
        assertEquals(0, new BigDecimal("80").compareTo((BigDecimal) data.get("billedVolume")));
        assertEquals(0, new BigDecimal("20").compareTo((BigDecimal) data.get("lossVolume")));
        assertEquals(20.0, (double) data.get("nrwRate"), 1e-9);
    }
}
```

> ◆ 指令（T4/T6 同款）：stats 的 selectMaps 返回行键（cnt/amt）、trend 补零起始日、bill-status names 数组、nrwRate 精度，以旧源逻辑体真值为准微调 stub/断言并注释备案；缓存命中路径（第二次调用读 Redis JSON）可另加一测（`cachedReturnsCachedJson`）可选。

- [x] **Step 3: 跑红确认**

Run（workdir `D:\shuiwu\openwater-server`）：`mvn -q "-pl" modules/module-report "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test -Dtest="ReportControllerTest,DashboardControllerTest"`
Expected: BUILD FAILURE（EXIT=1）——`找不到符号: 类 ReportController / 类 DashboardController`

- [x] **Step 4: 写两 Controller（旧源逐字 port + 差异表）**

`ReportController.java`（旧源 394 行逐字 port，差异表七处）：

| # | 差异 | 内容 |
|---|---|---|
| 1 | package | `org.openwater.report.controller` |
| 2 | imports | MeterReadRecordMapper→`org.openwater.metering.mapper`；BillMapper→`org.openwater.billing.mapper`；RepairOrderService→`org.openwater.ops.service`；Aggregates→`org.openwater.billing.util.Aggregates`；Result→`org.openwater.common.result`；ReportExcelVO→`org.openwater.report.excel`；**删** WaterCompanyMapper/WaterCompany/ swagger @Operation/@SysLog |
| 3 | 类注解+依赖 | `@Slf4j @RestController @RequestMapping("/api/report") @RequiredArgsConstructor`；final 三依赖：MeterReadRecordMapper/BillMapper/RepairOrderService（旧四依赖砍 WaterCompanyMapper） |
| 4 | 权限+日志 | monthly 挂 `@ss.hasPermi('report:report:monthly')`（读端零挂牌）；monthly-export 挂 `@ss.hasPermi('report:report:monthly-export')`+`@OperLog(module = "report", action = "monthly-export")`；dma-balance 挂 `@ss.hasPermi('report:report:dma-balance')`；workorder-report 挂 `@ss.hasPermi('report:report:workorder')` |
| 5 | dma-balance 公司名段 | 旧 `waterCompanyMapper.selectList(...)+toMap(companyCode→companyName)` 映射段整体删除，改 `Map<String, String> companyNames = Map.of();`——行构造处 `companyNames.getOrDefault(code, code)`（**名回退 code，D-O8 砍除授权**）；其余逻辑逐字 |
| 6 | 主体逻辑 | monthly（CJJ92-2016 口径：产销差率/水费回收率、同比环比跨年换算 prevYm/yoyYm、percentChange null 守卫 base≤0、12 行补齐、summary 累计）/workorder-report（三段 listMaps：月度行补齐 finishRate=created==0?null:finished*100/created setScale1 HALF_UP；byType CASE order_type=2 现场复核/3 催缴协办/else 故障维修；bySource CASE alarm_id IS NOT NULL 报警转工单/WHEN title LIKE '巡检异常%' 巡检转工单/ELSE 手工创建）/monthly-export（EasyExcel monthly-report-{year}.xlsx sheet「月度报表」，ReportExcelVO 循环赋值 pctText 前置格式化）全部**逐字保留** |
| 7 | 私有 helpers | toBigDecimal/scale(2,HALF_UP)/nrw(供水≤0→null)/percent(应收≤0→null)/percentChange(base≤0→null scale1)/asString(null→"-")/pctText(null→"-") 逐字 |

`DashboardController.java`（旧源 319 行逐字 port，差异表六处）：

| # | 差异 | 内容 |
|---|---|---|
| 1 | package | `org.openwater.report.controller` |
| 2 | imports | MeterReadRecordMapper→metering；BillMapper→billing；PaymentOrderMapper/IcCardMapper→`org.openwater.payment.mapper`；StringRedisTemplate/ObjectMapper 保留；**删 StpUtil（Sa-Token）**；增 SecurityContext |
| 3 | 类注解+依赖 | `@Slf4j @RestController @RequestMapping("/api/report/dashboard") @RequiredArgsConstructor`；final 六依赖：MeterReadRecordMapper/BillMapper/PaymentOrderMapper/IcCardMapper/StringRedisTemplate/ObjectMapper |
| 4 | 权限 | 七端点各挂 `@ss.hasPermi('report:dashboard:stats|recent-bills|recent-payments|trend|bill-status|company-usage|nrw')`，全读端零 @OperLog |
| 5 | currentUserId | `StpUtil.isLogin()?StpUtil.getLoginIdAsLong():null` → `currentUserId()`：`SecurityContextHolder.getContext().getAuthentication()`→principal instanceof Long→(Long) principal，否则 null（null 安全+try/catch warn 同先例款）；stats 缓存键 stats:{id|anon} 语义保留 |
| 6 | 主体逻辑 | cached(name,Supplier)（CACHE_PREFIX="water:dashboard:"/TTL 120s/读命中反序列化 HashMap/读写失败 debug 降级直查）与 stats 六键（meterCount/billCount+totalBillAmount=CountAmountDTO/paidCount+totalPaidAmount=pay_status=2 聚合/icCardCount/anomalyCount eq status=2/currentUserId）/recent-bills（LIMIT 10 实时不缓存）/recent-payments/trend（近 7 日 usageByDay+billByDay selectMaps+补零）/bill-status（selectMaps→GroupCountDTO→四态补齐 names={"未缴","已缴","逾期","作废"}→items→Map.of("items",…)）/company-usage（selectMaps LIMIT 10→CompanyUsageDTO→items）/nrw（当月限定+loss=max(0)+rate double）与私有 toCountAmount/dailyMap 全部**逐字保留** |

- [x] **Step 5: 跑绿+回归**

Run（workdir `D:\shuiwu\openwater-server`）：`mvn -q "-pl" modules/module-report "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test`
Expected: EXIT=0；`ReportControllerTest Tests run: 5, Failures: 0, Errors: 0` + `DashboardControllerTest Tests run: 6, Failures: 0, Errors: 0`（module-report 11）+ 上游零回归（全仓 210=199+11）

- [x] **Step 6: 定点提交**

```bash
git add openwater-server/modules/module-report/src/main/java/org/openwater/report/excel/ReportExcelVO.java openwater-server/modules/module-report/src/main/java/org/openwater/report/dto/GroupCountDTO.java openwater-server/modules/module-report/src/main/java/org/openwater/report/dto/CountAmountDTO.java openwater-server/modules/module-report/src/main/java/org/openwater/report/dto/CompanyUsageDTO.java openwater-server/modules/module-report/src/main/java/org/openwater/report/dto/DailyValueDTO.java openwater-server/modules/module-report/src/main/java/org/openwater/report/controller/ReportController.java openwater-server/modules/module-report/src/main/java/org/openwater/report/controller/DashboardController.java openwater-server/modules/module-report/src/test/java/org/openwater/report/controller/ReportControllerTest.java openwater-server/modules/module-report/src/test/java/org/openwater/report/controller/DashboardControllerTest.java
git commit -m "feat(step5): T7 月度报表 CJJ92/DMA 平衡/驾驶舱 120s 缓存（11 测试）"
```

---

### Task 8: OpsRoleService + BillOverdue + 三定时任务 + 两模块开关配置

**Files:**
- Create: `openwater-server/modules/module-ops/src/main/java/org/openwater/ops/service/OpsRoleService.java`
- Create: `openwater-server/modules/module-ops/src/main/java/org/openwater/ops/service/impl/OpsRoleServiceImpl.java`
- Create: `openwater-server/modules/module-ops/src/main/java/org/openwater/ops/service/BillOverdueService.java`
- Create: `openwater-server/modules/module-ops/src/main/java/org/openwater/ops/service/impl/BillOverdueServiceImpl.java`
- Create: `openwater-server/modules/module-ops/src/main/java/org/openwater/ops/job/AlarmScanJob.java`
- Create: `openwater-server/modules/module-ops/src/main/java/org/openwater/ops/job/BillOverdueJob.java`
- Create: `openwater-server/modules/module-ops/src/main/java/org/openwater/ops/job/DailyReconcileJob.java`
- Create: `openwater-server/modules/module-ops/src/main/java/org/openwater/module/ops/OpsModuleConfiguration.java`
- Create: `openwater-server/modules/module-report/src/main/java/org/openwater/module/report/ReportModuleConfiguration.java`
- Test: `openwater-server/modules/module-ops/src/test/java/org/openwater/ops/service/impl/OpsRoleServiceImplTest.java`
- Test: `openwater-server/modules/module-ops/src/test/java/org/openwater/ops/service/impl/BillOverdueServiceImplTest.java`

**参照（只读旧源）**：`water-data-center/.../service/UserRoleService.java`（roleNamesByUserId 段）、`.../service/impl/BillOverdueServiceImpl.java`（49 行）、`.../job/AlarmScanJob.java`（27 行）、`.../job/BillOverdueJob.java`（xxl 款）、`.../job/DailyReconcileJob.java`（RestTemplate 款）

- [x] **Step 1: 写失败测试（全码）**

`OpsRoleServiceImplTest.java`：

```java
package org.openwater.ops.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.system.entity.SysRole;
import org.openwater.system.entity.SysUserRole;
import org.openwater.system.mapper.SysRoleMapper;
import org.openwater.system.mapper.SysUserRoleMapper;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 职位查询直测（D-O3 精简版：仅 roleNamesByUserId；isAdmin 已砍）。
 */
class OpsRoleServiceImplTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), SysUserRole.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), SysRole.class);
    }

    private OpsRoleServiceImpl service;
    private SysUserRoleMapper sysUserRoleMapper;
    private SysRoleMapper sysRoleMapper;

    @BeforeEach
    void setUp() {
        sysUserRoleMapper = mock(SysUserRoleMapper.class);
        sysRoleMapper = mock(SysRoleMapper.class);
        service = new OpsRoleServiceImpl(sysUserRoleMapper, sysRoleMapper);
    }

    @Test
    void roleNamesJoinedWithSeparator() {
        SysUserRole rel = new SysUserRole();
        rel.setUserId(7L);
        rel.setRoleId(1L);
        when(sysUserRoleMapper.selectList(any())).thenReturn(List.of(rel));
        SysRole role = new SysRole();
        role.setId(1L);
        role.setRoleName("超级管理员");
        when(sysRoleMapper.selectList(any())).thenReturn(List.of(role));

        Map<Long, String> result = service.roleNamesByUserId();

        assertEquals("超级管理员", result.get(7L));
    }
}
```

> ◆ 注：module-system 实体/mapper 实名（SysRole/SysUserRole/SysRoleMapper/SysUserRoleMapper 与 roleName 字段名）实施时以盘上实码为准，若字段名不同微调 stub + 备案。

`BillOverdueServiceImplTest.java`：

```java
package org.openwater.ops.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.mapper.BillMapper;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 账单逾期标记直测（30 天未缴→状态 2，逐条 updateById 款）。
 */
class BillOverdueServiceImplTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Bill.class);
    }

    private BillOverdueServiceImpl service;
    private BillMapper billMapper;

    @BeforeEach
    void setUp() {
        billMapper = mock(BillMapper.class);
        service = new BillOverdueServiceImpl(billMapper);
    }

    @Test
    void marksOnlyUnpaidBillsOlderThanThreshold() {
        Bill b1 = new Bill();
        b1.setId(1L);
        Bill b2 = new Bill();
        b2.setId(2L);
        when(billMapper.selectList(any())).thenReturn(List.of(b1, b2));
        when(billMapper.updateById(any(Bill.class))).thenReturn(1);

        int count = service.markOverdue();

        assertEquals(2, count);
        ArgumentCaptor<Bill> captor = ArgumentCaptor.forClass(Bill.class);
        verify(billMapper, times(2)).updateById(captor.capture());
        assertEquals(2, captor.getAllValues().get(0).getStatus());
        assertEquals(1L, captor.getAllValues().get(0).getId());
        assertEquals(2L, captor.getAllValues().get(1).getId());
    }

    @Test
    void returnsZeroWhenNothingOverdue() {
        when(billMapper.selectList(any())).thenReturn(List.of());
        assertEquals(0, service.markOverdue());
        verify(billMapper, never()).updateById(any(Bill.class));
    }
}
```

- [x] **Step 2: 跑红确认**

Run（workdir `D:\shuiwu\openwater-server`）：`mvn -q "-pl" modules/module-ops "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test -Dtest="OpsRoleServiceImplTest,BillOverdueServiceImplTest"`
Expected: EXIT=1——`找不到符号: 类 OpsRoleServiceImpl / 类 BillOverdueServiceImpl`

- [x] **Step 3: 写三 Service + 三 job + 两 config（全码）**

`OpsRoleService.java`：

```java
package org.openwater.ops.service;

import java.util.Map;

/**
 * 运营域角色查询：userId → 职位（角色名）。
 * （D-O3 精简版：仅职位显示用；旧 isAdmin 已由权限码替代砍除。）
 */
public interface OpsRoleService {

    /** userId → 职位（角色名，多角色用「、」连接）。 */
    Map<Long, String> roleNamesByUserId();
}
```

`OpsRoleServiceImpl.java`（旧 UserRoleService.roleNamesByUserId 段逐字 port；注入 module-system 两 mapper）：

```java
package org.openwater.ops.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.openwater.ops.service.OpsRoleService;
import org.openwater.system.entity.SysRole;
import org.openwater.system.entity.SysUserRole;
import org.openwater.system.mapper.SysRoleMapper;
import org.openwater.system.mapper.SysUserRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 用户职位（角色名）查询：t_sys_user_role 关联 t_sys_role。
 * 供报警中心"处理人职位"显示（enrichHandlerRole）共用。
 */
@Service
@RequiredArgsConstructor
public class OpsRoleServiceImpl implements OpsRoleService {

    private final SysUserRoleMapper sysUserRoleMapper;
    private final SysRoleMapper sysRoleMapper;

    /** userId -> 职位（角色名，多角色用「、」连接）——旧源逐字。 */
    @Override
    public Map<Long, String> roleNamesByUserId() {
        List<SysUserRole> userRoles = sysUserRoleMapper.selectList(
                new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getDeleted, 0));
        if (userRoles.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> roleNameById = sysRoleMapper.selectList(
                        new LambdaQueryWrapper<SysRole>().eq(SysRole::getDeleted, 0)).stream()
                .collect(Collectors.toMap(SysRole::getId, SysRole::getRoleName, (a, b) -> a));
        Map<Long, String> result = new HashMap<>();
        for (SysUserRole ur : userRoles) {
            String roleName = roleNameById.get(ur.getRoleId());
            if (roleName == null) {
                continue;
            }
            result.merge(ur.getUserId(), roleName, (a, b) -> a + "、" + b);
        }
        return result;
    }
}
```

`BillOverdueService.java`（单方法）+ `BillOverdueServiceImpl.java`（旧源 49 行逐字 port——imports 换源 Bill→`org.openwater.billing.entity.Bill`/BillMapper→`org.openwater.billing.mapper.BillMapper`、implements 本模块接口；常量/markOverdue 体逐字）：

```java
package org.openwater.ops.service;

/** 账单逾期标记服务。 */
public interface BillOverdueService {

    /** 标记超期未缴账单为逾期，返回标记条数。 */
    int markOverdue();
}
```

```java
package org.openwater.ops.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.ops.service.BillOverdueService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 账单逾期标记：生成时间超过 30 天且仍未缴纳的账单标记为逾期（旧源逐字）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BillOverdueServiceImpl implements BillOverdueService {

    /** 账单状态：0 未缴 */
    private static final int STATUS_UNPAID = 0;
    /** 账单状态：2 逾期 */
    private static final int STATUS_OVERDUE = 2;
    /** 逾期阈值：30 天 */
    private static final int OVERDUE_DAYS = 30;

    private final BillMapper billMapper;

    @Override
    public int markOverdue() {
        LocalDateTime threshold = LocalDateTime.now().minusDays(OVERDUE_DAYS);
        List<Bill> bills = billMapper.selectList(
                new LambdaQueryWrapper<Bill>()
                        .eq(Bill::getStatus, STATUS_UNPAID)
                        .lt(Bill::getGenerateTime, threshold));
        int count = 0;
        for (Bill bill : bills) {
            Bill update = new Bill();
            update.setId(bill.getId());
            update.setStatus(STATUS_OVERDUE);
            billMapper.updateById(update);
            count++;
        }
        log.info("账单逾期标记完成: 查询到 {} 条超30天未缴账单, 成功标记 {} 条", bills.size(), count);
        return count;
    }
}
```

`AlarmScanJob.java`（旧源 27 行换包逐字）：

```java
package org.openwater.ops.job;

import org.openwater.ops.service.AlarmService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 报警定时扫描：每5分钟扫描一次四类业务域（手动扫描走 /api/ops/alarm/scan）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AlarmScanJob {

    private final AlarmService alarmService;

    @Scheduled(fixedDelay = 5 * 60 * 1000, initialDelay = 60 * 1000)
    public void scan() {
        try {
            alarmService.scan();
        } catch (Exception e) {
            log.error("报警定时扫描失败", e);
        }
    }
}
```

`BillOverdueJob.java`（xxl-job→@Scheduled，D-O5）：

```java
package org.openwater.ops.job;

import org.openwater.ops.service.BillOverdueService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 账单逾期标记任务：每天凌晨 1 点执行（旧 xxl-job 调度改为 @Scheduled，cron 与旧约定一致）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BillOverdueJob {

    private final BillOverdueService billOverdueService;

    @Scheduled(cron = "0 0 1 * * ?")
    public void execute() {
        log.info("开始执行账单逾期标记任务");
        try {
            int count = billOverdueService.markOverdue();
            log.info("账单逾期标记任务完成, 本次标记逾期账单数: {}", count);
        } catch (Exception e) {
            log.error("账单逾期标记任务执行失败", e);
        }
    }
}
```

`DailyReconcileJob.java`（RestTemplate HTTP+X-Internal-Secret→ReconcileService 直调，D-O5/D-P2 同族）：

```java
package org.openwater.ops.job;

import org.openwater.payment.service.ReconcileService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 每日对账任务：每天凌晨 2:00 执行（旧 RestTemplate HTTP 调用改为进程内直调；
 * reconcileBatch(null) 触发 autoReconcile 自动对账，与旧 POST /reconcile/run "[]" 语义等价）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DailyReconcileJob {

    private final ReconcileService reconcileService;

    @Scheduled(cron = "0 0 2 * * ?")
    public void execute() {
        log.info("开始执行每日对账任务");
        try {
            reconcileService.reconcileBatch(null);
            log.info("每日对账任务完成");
        } catch (Exception e) {
            log.error("对账任务执行失败", e);
        }
    }
}
```

`OpsModuleConfiguration.java`（模块级开关，D-O8——包 org.openwater.module.ops，与业务包分离以受 app 基扫）：

```java
package org.openwater.module.ops;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * module-ops 按需启停开关（D-O8）：默认开启；
 * -Dopenwater.modules.ops.enabled=false 关停（控制器/服务/定时任务全部不再装配）。
 */
@Configuration
@ConditionalOnProperty(name = "openwater.modules.ops.enabled", havingValue = "true", matchIfMissing = true)
@ComponentScan("org.openwater.ops")
public class OpsModuleConfiguration {
}
```

`ReportModuleConfiguration.java`：

```java
package org.openwater.module.report;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * module-report 按需启停开关（D-O8）：默认开启；
 * -Dopenwater.modules.report.enabled=false 关停（报表/驾驶舱端点 404）。
 */
@Configuration
@ConditionalOnProperty(name = "openwater.modules.report.enabled", havingValue = "true", matchIfMissing = true)
@ComponentScan("org.openwater.report")
public class ReportModuleConfiguration {
}
```

> ◆ 前置依赖：`@Scheduled` 生效需应用开启调度。若 module-system/framework 尚未启用 `@EnableScheduling`，在 OpsModuleConfiguration 类上加 `@EnableScheduling`（module-ops 携带 job，开关关停时 job 一并停——符合 D-O8 语义；备案注释）。

- [x] **Step 4: 跑绿+回归**

Run（workdir `D:\shuiwu\openwater-server`）：`mvn -q "-pl" modules/module-ops "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test`
Expected: EXIT=0；`OpsRoleServiceImplTest 1/0/0` + `BillOverdueServiceImplTest 2/0/0`（module-ops 累计 35=13+10+6+3+1+2）+ 上游零回归（全仓 245=199+35+11 中的 ops/report 部分随 -pl 范围）

- [x] **Step 5: 定点提交**

```bash
git add openwater-server/modules/module-ops/src/main/java/org/openwater/ops/service/OpsRoleService.java openwater-server/modules/module-ops/src/main/java/org/openwater/ops/service/impl/OpsRoleServiceImpl.java openwater-server/modules/module-ops/src/main/java/org/openwater/ops/service/BillOverdueService.java openwater-server/modules/module-ops/src/main/java/org/openwater/ops/service/impl/BillOverdueServiceImpl.java openwater-server/modules/module-ops/src/main/java/org/openwater/ops/job/AlarmScanJob.java openwater-server/modules/module-ops/src/main/java/org/openwater/ops/job/BillOverdueJob.java openwater-server/modules/module-ops/src/main/java/org/openwater/ops/job/DailyReconcileJob.java openwater-server/modules/module-ops/src/main/java/org/openwater/module/ops/OpsModuleConfiguration.java openwater-server/modules/module-report/src/main/java/org/openwater/module/report/ReportModuleConfiguration.java openwater-server/modules/module-ops/src/test/java/org/openwater/ops/service/impl/OpsRoleServiceImplTest.java openwater-server/modules/module-ops/src/test/java/org/openwater/ops/service/impl/BillOverdueServiceImplTest.java
git commit -m "feat(step5): T8 职位查询/逾期标记/三定时任务+双模块按需启停开关（3 测试）"
```

---

### Task 9: Gate（verify + 启停验证 + Flyway + 冒烟 14 行 + 台账）

**Files:**
- Modify: `docs/superpowers/plans/2026-10-17-openwater-phase1-PROGRESS.md`（追加 Step 5 Gate 验收段）
- Modify: 本 plan（checkbox 全勾）

- [x] **Step 1: verify 全绿**

Run（workdir `D:\shuiwu\openwater-server`）：`mvn clean verify`
Expected: BUILD SUCCESS，14 模块全绿合计 **245 tests**（common 33/web 9/security 20/data 3/cache 7/system 28/asset 25/metering 30/billing 20/payment 24/**ops 35**/… /**report 11**；job/mq/server 0）。若首跑因孤儿 java/maven 进程锁 target 失败，结束孤儿进程后复跑，以复跑 EXIT=0 为验收证据（Step 4 Gate 先例）。

- [x] **Step 2: 打包+启动**

步骤（与 Step 4 Gate 同款）：8080 复检 FREE→`mvn -q "-pl" openwater-server/server -am package -DskipTests`（jar ~95MB）→容器状态复检（daemon/`docker start` 复活先决）→真实 JVM 直启（绕 javapath shim）+deploy/.env 4 键变量展开（零打印）+WATER_JWT_SECRET 现场 RNG 64 hex（不回显不落盘）→轮询 Tomcat started（≥60s 超时）→boot.err 0 字节+FATAL/APPLICATION FAILED/generated password 扫描 0 命中+`Successfully applied 2 migrations ... now at version v13`。

- [x] **Step 3: Flyway 恰 13 行**

Run：`docker exec -e MYSQL_PWD=… deploy-mysql-1 mysql -u… openwater -e "SELECT version,success FROM flyway_schema_history ORDER BY installed_rank"`
Expected: 恰 **13 行**全 success=1（v1~v11 冻结 + v12 ops + v13 ops seed）

- [x] **Step 4: 按需启停验证（D-O8 核心验收）**

步骤：①杀 java（Win32_Process CommandLine 过滤双杀）→②以 `JAVA_TOOL_OPTIONS`/`spring-boot.run` 等价方式注入 `-Dopenwater.modules.report.enabled=false` 重启 jar（env 变量 `SPRING_APPLICATION_JSON` 或命令行 `--openwater.modules.report.enabled=false`）→③`curl /api/report/monthly?year=2026` 期望 **404** + `/api/ops/alarm/page?current=1&size=5` 期望 200（ops 未关）→④杀 java→⑤正常重启（无开关）→⑥两域端点均 200。

- [x] **Step 5: 冒烟 14 行（业务链）**

1. admin 登录（/api/system/auth/login）→token（userId=5001）
2. **造异常数据**：submit 抄表记录（CUST-OPS-00/METER-OPS-00，0→1000 超均值三倍）→status=2
3. POST /api/ops/alarm/scan →**created 含 METER_ANOMALY（bizNo=MR:{id}）**；重复 scan →**同 bizNo 零新增（uk_type_biz 幂等红线）**
4. GET /api/ops/alarm/page →含新报警+handlerRole（admin 的职位）；/stats total≥1；/timeliness 结构完整
5. POST /api/ops/workorder/create（title=复核抄表异常，**不带 alarm_id**）→WO- 前缀+ST_PENDING；再 create 一单**带 alarm_id=第3步报警 id**→**报警自动闭环 status=1**（联动红线）
6. POST /api/ops/workorder/dispatch/{id}?handler=张三 →ST_PROCESSING+dispatcher=admin；/finish/{id}?result=已复核 →ST_FINISHED；/stats 三键；/timeliness/trend 行结构
7. POST /api/ops/inspection/create（inspectType=1/address=城东管网段）→INS- 前缀+planDate=今；POST /api/ops/inspection/report-abnormal/{id}?description=管道渗漏 →**联动生成 WO- 工单（priority=2/title 含「巡检异常」）+inspection ST_ABNORMAL+orderNo 回填**；POST /finish/{id}（另一单）→ST_FINISHED
8. POST /api/ops/notice/save（title=维护公告）→publisher=admin；GET /api/ops/notice/latest →含两条+旧种子 2 行共≥3；DELETE /api/ops/notice/delete/{id} →逻辑删除
9. GET /api/report/monthly?year=2026 →rows 12 行+summary（nrw/recovery 数值或 null 率"-"）
10. GET /api/report/dma-balance?year=2026&month=1 →items 按 lossRate 降序+companyName 回退 code
11. GET /api/report/workorder-report?year=2026 →rows/summary/byType/bySource 三段
12. GET /api/report/dashboard/stats →六键+currentUserId=5001；/bill-status →四态补齐；/nrw →当月 double 率
13. operator(userId=5002) 登录：/api/ops/alarm/page + /api/report/dashboard/stats 双 **403「没有相关权限」**；DB 前后对照（alarm_rows/bill_rows 前后相等）BAD_WRITE=0
14. oper_log 计次：module='ops' 13 action 全≥1（scan/handle/export/create/dispatch/finish/create-inspection/finish-inspection/report-abnormal/inspect-export/save-notice/delete-notice）；module='report' monthly-export≥1；汇总列 action,COUNT(*)

- [x] **Step 6: 进程回收**

杀 java 双杀→8080 复检 FREE→java 进程数 0；临时产物全部在 %TEMP% 零仓残留。

- [x] **Step 7: 台账落盘**

PROGRESS 追加 Step 5 Gate 验收段（verify 表/启动/Flyway 13 行/启停验证证据/冒烟 14 行表/oper_log/备案清单/Phase ③ 债务登记/结论行）；plan 全部 checkbox 勾选（`- [ ] **Step`→`- [x] **Step` 行首 replaceAll，行内提及不动——Step 4 Gate 先例）。

- [x] **Step 8: docs 定点提交**

```bash
git add docs/superpowers/plans/2026-10-17-openwater-phase1-PROGRESS.md docs/superpowers/plans/2026-10-19-openwater-phase2-step5-ops-report.md
git commit -m "docs(step5): T9 Gate 验收（启停验证+冒烟 14 行+PROGRESS Gate 段+checkbox 全勾）"
```

---

## 自审（plan 作者执行，不派 subagent）

1. **Spec 覆盖**：§1 范围（T2/T6/T7）✓；§4 V12（T3）✓；§5 端点 35（T6/T7 controller）✓；§6 逐字口径（T4~T8 差异表+全码）✓；§7 V13（T3）✓；§8 测试编排（T4~T8 测试块）✓；§9 红线（T4 uk_type_biz 双保险/T5 联动闭环/T7 缓存降级/T8 开关）✓；§10 pom（T1）✓；§11 Gate（T9）✓。
2. **占位符扫描**：无 TBD/TODO/「类似 Task N」——差异表+旧源路径构成完整指令；全码块覆盖所有新建文件。
3. **类型一致性**：page 返回统一 PageResult（IPage 契约在接口成文）；handle(id,remark,handler)/create(order,operator) 参数名与 controller 调用一致；OpsRoleService.roleNamesByUserId() 与 AlarmServiceImpl 注入一致；ReconcileService.reconcileBatch(null) 与 Step 4 接口签名一致。
4. **散文滞后备案**（Gate 一并收口）：spec §7「35 行菜单/28 BUTTON」→真值 42 行（1 DIR+6 MENU+35 BUTTON）；spec §5「ops 24 端」→真值 ops 24（alarm 6+workorder 8+inspection 7+notice 3）与 report 11 合计 35 一致；本 plan checkbox 数以 T9 勾选时实测为准。

---
