# OpenWater Phase ② Step 3：module-billing（账单+阶梯+催缴）Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development（三段式：实现→spec 评审→quality 评审）task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 旧仓账单域（water-service-billing + data-center 催缴）开源化为 `openwater-module-billing`，含账单生成/核销/回滚/阶梯计费/欠费催缴，资金链红线（R-B1~R-B5）测试与 Gate 必测。

**Architecture:** 与 module-metering 同构：实体继承 MpBaseEntity + ServiceImpl + 逐字 port 产品码；billing→metering（WaterPriceTierMapper 计费单源）+ billing→asset（CustomerMapper 地址回填）+ billing→module-system（@OperLog）三单向依赖；催缴逻辑保持 controller 层旧形态（UrgeController 直注入 Mapper）。

**Tech Stack:** Java17 / Spring Boot 3 / MyBatis-Plus 3.5.7 / Flyway / MySQL8 / EasyExcel 3.3.3 / Mockito / JUnit5

**上游口径**：spec=`docs/superpowers/specs/2026-10-18-openwater-phase2-step3-billing.md`（D-B1~D-B8 已批；本文内联块为唯一实现口径，散文数字与内联块冲突时**以内联块为准**——T4/T5/T7 三度先例）。

---

## 全局纪律（每个 subagent 任务书必含）

1. **禁 `git add -A`/`git add .`**：仓库含大量旧仓脏文件；只定点 `git add <本任务文件>`，commit 前 `git status --short` 复核暂存区仅本任务文件。
2. **迁移冻结**：V1~V7 一行不可改；本步只新建 V8/V9。
3. **禁区**：不启动应用（T7 Gate 除外）；不动 water-supply-platform/、module-asset、module-metering、framework 全部内容（只读参照）。
4. **不勾 plan checkbox**（Gate 统一勾）；不改 spec/plan/PROGRESS（T7 除外）。
5. **测试命令模板**（workdir `D:\shuiwu\openwater-server`，pwsh 参数加引号）：
   `mvn -q "-pl" modules/module-billing "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test`
   （本地 .m2 无 org.openwater SNAPSHOT 兄弟模块，必须 -am；T1 编译用 compile 同款）
6. **spec §9 陷阱预防授权**：MP 3.5.7 ServiceImpl.getEntityClass() 懒解析在 Mockito 纯 mock 下必抛 MybatisPlusException——测试按实际陷阱现场选用 `ReflectionTestUtils.setField(service,"entityClass",X.class)` + 预防注释 + @BeforeAll `TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), X.class)`（T4/T5 先例）。
7. **commit message 逐字用各任务 Step 文案**；报告 A~E 格式 + 末行 RESPONSE: PASS/FAIL/DONE。
8. **OpenWater 惯例**：`Result.success(T)` / `Result` 为 @Data（getData 可用）；`PageResult.of(total, current, size, records)`；`BusinessException(ResultCode, String)` = org.openwater.common.exception；`@OperLog(module=…, action=…)` = org.openwater.system.log.OperLog；`@PreAuthorize("@ss.hasPermi('…')")`。

---

### Task 1: 骨架 pom 接线（billing，含 T1-depMgmt 教训固化）

**Files:**
- Create: `openwater-server/modules/module-billing/pom.xml`（以 `modules/module-metering/pom.xml` 为模板复制改写）
- Modify: `openwater-server/pom.xml`（modules 段 + dependencyManagement 段）
- Modify: `openwater-server/server/pom.xml`（dependencies 段）

- [ ] **Step 1: 复制 metering pom 为 billing pom 并按差异表改写**

以 `openwater-server/modules/module-metering/pom.xml` 全文为基底（先读它），仅做以下 6 处改写（其余行——XML 头/parent/relativePath 注释/六件套依赖/module-system 依赖及其注释/easyexcel 3.3.3 块及其注释/lombok/starter-test——逐字保留）：

| # | 位置 | 原文 | 改为 |
|---|---|---|---|
| 1 | artifactId | `<artifactId>openwater-module-metering</artifactId>` | `<artifactId>openwater-module-billing</artifactId>` |
| 2 | name | `<name>OpenWater :: Modules :: Metering</name>` | `<name>OpenWater :: Modules :: Billing</name>` |
| 3 | description | `<description>仪表计量模块：阶梯水价配置与抄表记录（幂等三元组/EasyExcel 导入导出）</description>` | `<description>账单模块：账单生成/核销/回滚/阶梯计费/欠费催缴（幂等 uk/核销原子/违约金保真）</description>` |
| 4 | easyexcel 块前注释 | （提及 metering 的字样若有，改 billing；无则不动） | 同左 |
| 5 | module-system 依赖块**之后**追加 | — | 下方 XML 块 A |
| 6 | （同位置续） | — | 下方 XML 块 B |

XML 块 A（跨模块计费单源，插在 module-system 依赖之后、easyexcel 之前）：

```xml
        <!-- 跨模块单源（D-B1，单向无环）：module-metering 的 WaterPriceTier/WaterPriceTierMapper
             —— BillingServiceImpl.calculateTieredWaterFee 阶梯计费唯一数据源，砍除旧仓重复实体 -->
        <dependency>
            <groupId>org.openwater</groupId>
            <artifactId>openwater-module-metering</artifactId>
        </dependency>
```

XML 块 B（跨模块地址回填源，紧随块 A）：

```xml
        <!-- 跨模块单源（D-B1，单向无环）：module-asset 的 Customer/CustomerMapper
             —— UrgeController.toUrgeRows 催缴地址批量回填 -->
        <dependency>
            <groupId>org.openwater</groupId>
            <artifactId>openwater-module-asset</artifactId>
        </dependency>
```

- [ ] **Step 2: 根 pom `<modules>` 加行**

在 `openwater-server/pom.xml` 的 `<module>modules/module-metering</module>` 行之后加：

```xml
        <module>modules/module-billing</module>
```

- [ ] **Step 3: 根 pom `<dependencyManagement>` 加条目（T1 教训：缺此行 server 无版本声明无法解析，首跑即红——本次直接写入 plan）**

在根 pom 中 `openwater-module-metering` 的 depMgmt 条目（含其上注释行）之后，追加同款两条：

```xml
        <!-- 内部模块（供下游依赖声明使用）：module-billing 于 Phase ② Step 3 接线;缺此行则 server 的无版本兄弟风格声明无法解析 -->
        <dependency>
            <groupId>org.openwater</groupId>
            <artifactId>openwater-module-billing</artifactId>
            <version>${project.version}</version>
        </dependency>
```

- [ ] **Step 4: server pom 加依赖行**

在 `openwater-server/server/pom.xml` 中 `openwater-module-metering` 依赖行（含其上注释行）之后追加：

```xml
        <!-- Phase ② Step 3 接线：module-billing（账单/核销/回滚/催缴）随 fat jar 扫描装配（scanBasePackages=org.openwater） -->
        <dependency>
            <groupId>org.openwater</groupId>
            <artifactId>openwater-module-billing</artifactId>
        </dependency>
```

- [ ] **Step 5: 编译验证**

Run: `mvn -q "-pl" modules/module-billing -am compile`（workdir `openwater-server`）
Expected: 零输出（-q 下无 ERROR），exit 0——billing pom 的跨模块依赖（metering/asset）解析成功。

- [ ] **Step 6: 定点 commit**

```bash
git add openwater-server/modules/module-billing/pom.xml openwater-server/pom.xml openwater-server/server/pom.xml
git status --short   # 复核暂存区仅 3 个 pom
git commit -m "feat(step3): T1 module-billing 骨架 pom 接线（+metering/asset 跨模块单源 + depMgmt 教训固化）"
```

---

### Task 2: Bill 实体 + Mapper + 两 ExcelVO + Aggregates

**Files:**
- Create: `openwater-server/modules/module-billing/src/main/java/org/openwater/billing/entity/Bill.java`
- Create: `openwater-server/modules/module-billing/src/main/java/org/openwater/billing/mapper/BillMapper.java`
- Create: `openwater-server/modules/module-billing/src/main/java/org/openwater/billing/excel/BillExcelVO.java`
- Create: `openwater-server/modules/module-billing/src/main/java/org/openwater/billing/excel/UrgeExcelVO.java`
- Create: `openwater-server/modules/module-billing/src/main/java/org/openwater/billing/util/Aggregates.java`

- [ ] **Step 1: Bill.java 全文**

```java
package org.openwater.billing.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 账单实体（业务列逐字平射旧 com.water.supply.entity.Bill；基列五件套继承 MpBaseEntity）。
 * 幂等自然键：uk_bill_natural(customer_no, bill_month)——重放/并发兜底见 BillingServiceImpl。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_bill")
public class Bill extends MpBaseEntity {

    /** 状态:0未缴 */
    public static final int STATUS_UNPAID = 0;
    /** 状态:1已缴 */
    public static final int STATUS_PAID = 1;
    /** 状态:2逾期 */
    public static final int STATUS_OVERDUE = 2;
    /** 状态:3作废 */
    public static final int STATUS_CANCELLED = 3;

    private String billNo;

    private String customerNo;

    private String customerName;

    private String companyCode;

    /** 账单月份 */
    private LocalDate billMonth;

    /** 用水量 */
    private BigDecimal usageAmount;

    /** 水费 */
    private BigDecimal waterFee;

    /** 污水处理费 */
    private BigDecimal sewageFee;

    /** 附加费 */
    private BigDecimal extraFee;

    /** 应收金额 */
    private BigDecimal totalAmount;

    /** 已收金额 */
    private BigDecimal paidAmount;

    /** 状态:0未缴 1已缴 2逾期 3作废 */
    private Integer status;

    /** 出账时间 */
    private LocalDateTime generateTime;

    /** 平铺 by 列：无自动填充（spec §6，t_meter_read_record 同款） */
    private Long createBy;

    private Long updateBy;
}
```

- [ ] **Step 2: BillMapper.java + BillExcelVO.java 全文**

`org/openwater/billing/mapper/BillMapper.java`：

```java
package org.openwater.billing.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.billing.entity.Bill;

/** 账单 Mapper（@MapperScan("org.openwater.**.mapper") 全局注册，asset/metering 同款空接口） */
public interface BillMapper extends BaseMapper<Bill> {
}
```

`org/openwater/billing/excel/BillExcelVO.java`（旧源 13 列逐字）：

```java
package org.openwater.billing.excel;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.format.DateTimeFormat;
import com.alibaba.excel.annotation.format.NumberFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 账单 Excel 导出视图
 */
@Data
public class BillExcelVO {

    @ExcelProperty("账单号")
    private String billNo;

    @ExcelProperty("用户编号")
    private String customerNo;

    @ExcelProperty("用户名")
    private String customerName;

    @ExcelProperty("所属公司")
    private String companyCode;

    @ExcelProperty("账单月份")
    @DateTimeFormat("yyyy-MM")
    private LocalDate billMonth;

    @ExcelProperty("用水量(吨)")
    @NumberFormat("#.##")
    private BigDecimal usageAmount;

    @ExcelProperty("水费(元)")
    @NumberFormat("#.00")
    private BigDecimal waterFee;

    @ExcelProperty("污水处理费(元)")
    @NumberFormat("#.00")
    private BigDecimal sewageFee;

    @ExcelProperty("附加费(元)")
    @NumberFormat("#.00")
    private BigDecimal extraFee;

    @ExcelProperty("应收金额(元)")
    @NumberFormat("#.00")
    private BigDecimal totalAmount;

    @ExcelProperty("已收金额(元)")
    @NumberFormat("#.00")
    private BigDecimal paidAmount;

    @ExcelProperty("账单状态")
    private String statusText;

    @ExcelProperty("出账时间")
    @DateTimeFormat("yyyy-MM-dd HH:mm:ss")
    private LocalDateTime generateTime;
}
```

- [ ] **Step 3: UrgeExcelVO.java 全文（旧源 11 String 列逐字）**

```java
package org.openwater.billing.excel;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

/**
 * 欠费催缴单 Excel 导出视图
 */
@Data
public class UrgeExcelVO {

    @ExcelProperty("户号")
    private String customerNo;

    @ExcelProperty("户名")
    private String customerName;

    @ExcelProperty("用水地址")
    private String address;

    @ExcelProperty("账单号")
    private String billNo;

    @ExcelProperty("出账日期")
    private String generateTime;

    @ExcelProperty("逾期天数")
    private String overdueDays;

    @ExcelProperty("用水量(吨)")
    private String usageAmount;

    @ExcelProperty("欠费本金(元)")
    private String unpaidAmount;

    @ExcelProperty("违约金(元)")
    private String lateFee;

    @ExcelProperty("应缴合计(元)")
    private String totalDue;

    @ExcelProperty("缴费截止日")
    private String payDeadline;
}
```

- [ ] **Step 4: Aggregates.java 全文（旧源逐字，仅换包 D-B5）**

```java
package org.openwater.billing.util;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** 聚合查询结果转换：selectMaps 行 → 基本类型，null 一律按 0 处理（对应原 reduce(ZERO) 语义） */
public final class Aggregates {

    private Aggregates() {
    }

    /** 取聚合结果集首行；无行返回 null（COUNT/SUM 单行聚合语义） */
    public static Map<String, Object> first(List<Map<String, Object>> rows) {
        return rows == null || rows.isEmpty() ? null : rows.get(0);
    }

    public static long asLong(Object v) {
        return v == null ? 0L : Long.parseLong(String.valueOf(v));
    }

    public static BigDecimal asDecimal(Object v) {
        return v == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(v));
    }
}
```

- [ ] **Step 5: 编译验证**

Run: `mvn -q "-pl" modules/module-billing -am compile`
Expected: 零输出，exit 0。

- [ ] **Step 6: 定点 commit**

```bash
git add openwater-server/modules/module-billing/src/main/java/org/openwater/billing/entity/Bill.java openwater-server/modules/module-billing/src/main/java/org/openwater/billing/mapper/BillMapper.java openwater-server/modules/module-billing/src/main/java/org/openwater/billing/excel/BillExcelVO.java openwater-server/modules/module-billing/src/main/java/org/openwater/billing/excel/UrgeExcelVO.java openwater-server/modules/module-billing/src/main/java/org/openwater/billing/util/Aggregates.java
git status --short
git commit -m "feat(step3): T2 Bill 实体+Mapper+账单/催缴 ExcelVO+Aggregates（幂等 uk_bill_natural 注释备案）"
```

---

### Task 3: V8 两表 DDL + V9 种子

**Files:**
- Create: `openwater-server/server/src/main/resources/db/migration/V8__billing.sql`
- Create: `openwater-server/server/src/main/resources/db/migration/V9__billing_seed.sql`

- [ ] **Step 1: V8__billing.sql 全文（spec §4 逐字）**

```sql
-- =============================================================
-- V8: 账单表（module-billing）
-- 业务列逐字转录自 water-supply-platform/sql/init.sql L125~151（t_bill）
-- 基列五件套归一（D-M7 同款）：t_bill 保留旧 create_by/update_by（平铺无自动填充）、
--   补 version INT 归一 MpBaseEntity 五件套
-- id 策略：DDL 声明 AUTO_INCREMENT，实体 ASSIGN_ID 显式雪花携 id（自增休眠，V4 同款声明）
-- uk_bill_no / uk_bill_natural 旧名逐字保留；普通索引按规约前缀化 idx_bill_*
-- 本文件只写，由 Flyway 启动 apply
-- =============================================================
DROP TABLE IF EXISTS `t_bill`;
CREATE TABLE `t_bill` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `bill_no`       VARCHAR(64)  NOT NULL COMMENT '账单号',
    `customer_no`   VARCHAR(64)  NOT NULL COMMENT '用户编号',
    `customer_name` VARCHAR(64)  DEFAULT NULL COMMENT '用户名',
    `company_code`  VARCHAR(64)  NOT NULL COMMENT '所属公司编码',
    `bill_month`    DATE         DEFAULT NULL COMMENT '账单月份',
    `usage_amount`  DECIMAL(12,2) DEFAULT 0 COMMENT '用水量',
    `water_fee`     DECIMAL(12,2) DEFAULT 0 COMMENT '水费',
    `sewage_fee`    DECIMAL(12,2) DEFAULT 0 COMMENT '污水处理费',
    `extra_fee`     DECIMAL(12,2) DEFAULT 0 COMMENT '附加费',
    `total_amount`  DECIMAL(12,2) DEFAULT 0 COMMENT '应收金额',
    `paid_amount`   DECIMAL(12,2) DEFAULT 0 COMMENT '已收金额',
    `status`        TINYINT      DEFAULT 0 COMMENT '状态:0未缴 1已缴 2逾期 3作废',
    `generate_time` DATETIME     DEFAULT NULL COMMENT '出账时间',
    -- 统一基列
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `create_by`     BIGINT       DEFAULT NULL,
    `update_by`     BIGINT       DEFAULT NULL,
    `deleted`       TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`       INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_bill_no` (`bill_no`),
    UNIQUE KEY `uk_bill_natural` (`customer_no`, `bill_month`),
    KEY `idx_bill_customer_no` (`customer_no`),
    KEY `idx_bill_company_code` (`company_code`),
    KEY `idx_bill_status` (`status`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='账单';
```

- [ ] **Step 2: V9__billing_seed.sql 全文（菜单 11 行 47xx + role_menu 11 对 + 逾期演示 1 行；版式照 V7__metering_seed.sql：列序一致、续行前置空格、NULL 字面量）**

```sql
-- =============================================================
-- V9: 账单模块种子（module-billing）
-- 菜单 11 行（47xx 段，列序照 V5/V7）：4700 DIR 账单管理 + 4710 账单 MENU(6 BUTTON) + 4720 催缴 MENU(2 BUTTON)
-- role_menu：admin 2001 全授 11 对；operator 2002 零授（403 负检查样本）
-- 逾期演示账单 1 行（demo-bill-overdue.sql 逐字，D-B8）
-- 本文件只写，由 Flyway 启动 apply
-- =============================================================
INSERT INTO t_sys_menu (id,parent_id,name,path,component,icon,sort,menu_type,perm) VALUES
 (4700, 0, '账单管理', '/billing', NULL, 'money', 40, 1, NULL),
 (4710, 4700, '账单查询', '/billing/bill', 'billing/bill/index', 'tickets', 1, 2, NULL),
 (4711, 4710, '生成账单', NULL, NULL, NULL, 1, 3, 'billing:bill:generate'),
 (4712, 4710, '批量生成', NULL, NULL, NULL, 2, 3, 'billing:bill:generate-batch'),
 (4713, 4710, '账单核销', NULL, NULL, NULL, 3, 3, 'billing:bill:settle'),
 (4714, 4710, '账单回滚', NULL, NULL, NULL, 4, 3, 'billing:bill:rollback'),
 (4715, 4710, '账单列表', NULL, NULL, NULL, 5, 3, 'billing:bill:query'),
 (4716, 4710, '账单导出', NULL, NULL, NULL, 6, 3, 'billing:bill:export'),
 (4720, 4700, '催缴管理', '/billing/urge', 'billing/urge/index', 'bell', 2, 2, NULL),
 (4721, 4720, '催缴查询', NULL, NULL, NULL, 1, 3, 'billing:urge:query'),
 (4722, 4720, '催缴导出', NULL, NULL, NULL, 2, 3, 'billing:urge:export');

INSERT INTO t_sys_role_menu (role_id, menu_id) VALUES
 (2001, 4700), (2001, 4710), (2001, 4711), (2001, 4712), (2001, 4713),
 (2001, 4714), (2001, 4715), (2001, 4716), (2001, 4720), (2001, 4721),
 (2001, 4722);

-- 催缴演示数据：一笔逾期账单（2026-06-01出账，未缴）
INSERT INTO `t_bill` (`id`, `bill_no`, `customer_no`, `customer_name`, `company_code`, `bill_month`, `usage_amount`, `water_fee`, `sewage_fee`, `extra_fee`, `total_amount`, `paid_amount`, `status`, `generate_time`, `create_time`, `update_time`, `deleted`, `version`) VALUES
(900000000000002001, 'BILL-URGE-DEMO-001', 'CUST-002', '李四', 'SEC001', '2026-05-01', 80.00, 200.00, 0.00, 0.00, 200.00, 0.00, 0, '2026-06-01 00:00:00', '2026-06-01 00:00:00', '2026-06-01 00:00:00', 0, 0);
```

- [ ] **Step 3: 定点 commit**

```bash
git add openwater-server/server/src/main/resources/db/migration/V8__billing.sql openwater-server/server/src/main/resources/db/migration/V9__billing_seed.sql
git status --short
git commit -m "feat(step3): T3 V8 t_bill DDL + V9 菜单/催缴演示种子（幂等 uk_bill_natural 逐字保留）"
```

---

### Task 4: TDD BillingService（旧 9 测带入 + 阶梯计费 6 新测 = 15 测试）

**Files:**
- Test: `openwater-server/modules/module-billing/src/test/java/org/openwater/billing/service/impl/BillingServiceImplTest.java`
- Create: `openwater-server/modules/module-billing/src/main/java/org/openwater/billing/service/BillingService.java`
- Create: `openwater-server/modules/module-billing/src/main/java/org/openwater/billing/service/impl/BillingServiceImpl.java`

- [ ] **Step 1: 写失败测试（全文）**

```java
package org.openwater.billing.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.billing.entity.Bill;
import org.openwater.common.exception.BusinessException;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.metering.entity.WaterPriceTier;
import org.openwater.metering.mapper.WaterPriceTierMapper;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BillingServiceImplTest {
    @Mock BillMapper mapper;
    @Mock WaterPriceTierMapper waterPriceTierMapper;
    @InjectMocks BillingServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        // lambdaQuery（settleBill/rollbackBill/listForExport）SFunction 列解析需 TableInfo 列缓存（T4 metering 同款）
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Bill.class);
    }

    @BeforeEach
    void setUp() {
        // 陷阱预防（spec §9）：MP 3.5.7 ServiceImpl.getEntityClass() 懒解析需从 baseMapper 解包真
        // MybatisMapperProxy，Mockito 纯 mock 必抛 MybatisPlusException；直注 entityClass 绕开
        // （MeterReadServiceImplTest / PriceTierServiceImplTest 全仓先例）。
        ReflectionTestUtils.setField(service, "entityClass", Bill.class);
    }

    @Test
    void returnsExistingBillForSameCustomerAndBillMonth() {
        Bill existing = bill();
        when(mapper.selectOne(any())).thenReturn(existing);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        Bill result = service.generateBill(bill());

        assertSame(existing, result);
        verify(mapper, never()).insert(any());
    }

    private Bill bill() {
        Bill bill = new Bill();
        bill.setCustomerNo("C-1");
        bill.setBillMonth(LocalDate.of(2026, 1, 1));
        bill.setWaterFee(BigDecimal.valueOf(20));
        return bill;
    }

    @Test
    void settleBillAtomicallyAccumulatesAndReturnsUpdated() {
        Bill bill = bill();
        bill.setBillNo("B-1");
        bill.setPaidAmount(BigDecimal.TEN);
        bill.setTotalAmount(BigDecimal.valueOf(100));
        when(mapper.update(isNull(), any())).thenReturn(1);
        when(mapper.selectOne(any())).thenReturn(bill);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        Bill result = service.settleBill("B-1", BigDecimal.TEN);

        assertSame(bill, result);
        verify(mapper).update(isNull(), any());
    }

    @Test
    void settleBillThrowsWhenBillNotExists() {
        when(mapper.selectOne(any())).thenReturn(null);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class, () -> service.settleBill("B-nope", BigDecimal.TEN));
    }

    @Test
    void settleBillRejectsNegativeAmount() {
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
        assertThrows(BusinessException.class, () -> service.settleBill("B-1", BigDecimal.valueOf(-1)));
    }

    @Test
    void settleBillRejectsCancelledBillBeforeUpdating() {
        Bill cancelled = bill();
        cancelled.setBillNo("B-cancelled");
        cancelled.setStatus(3);
        cancelled.setPaidAmount(BigDecimal.ZERO);
        cancelled.setTotalAmount(BigDecimal.valueOf(100));
        when(mapper.selectOne(any())).thenReturn(cancelled);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class,
                () -> service.settleBill("B-cancelled", BigDecimal.TEN));
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void settleBillRejectsAmountThatWouldExceedTotal() {
        Bill bill = bill();
        bill.setBillNo("B-overpay");
        bill.setStatus(0);
        bill.setPaidAmount(BigDecimal.valueOf(80));
        bill.setTotalAmount(BigDecimal.valueOf(100));
        when(mapper.selectOne(any())).thenReturn(bill);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class,
                () -> service.settleBill("B-overpay", BigDecimal.valueOf(30)));
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void rollbackBillRejectsCancelledBillBeforeUpdating() {
        Bill cancelled = bill();
        cancelled.setBillNo("B-cancelled");
        cancelled.setStatus(3);
        cancelled.setPaidAmount(BigDecimal.valueOf(50));
        cancelled.setTotalAmount(BigDecimal.valueOf(100));
        when(mapper.selectOne(any())).thenReturn(cancelled);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class,
                () -> service.rollbackBill("B-cancelled", BigDecimal.TEN));
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void rollbackBillDecrementByRefundAmount() {
        Bill bill = bill();
        bill.setBillNo("B-1");
        bill.setPaidAmount(BigDecimal.ZERO);
        when(mapper.update(isNull(), any())).thenReturn(1);
        when(mapper.selectOne(any())).thenReturn(bill);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        Bill result = service.rollbackBill("B-1", BigDecimal.valueOf(30));

        assertSame(bill, result);
        verify(mapper).update(isNull(), any());
    }

    @Test
    void rollbackBillReturnsNullWhenNotExists() {
        when(mapper.selectOne(any())).thenReturn(null);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertNull(service.rollbackBill("B-missing", BigDecimal.valueOf(30)));
        verify(mapper, never()).update(any(), any());
    }

    // ==================== 阶梯计费（D-B6 新增：旧仓零单测的红线级函数 R-B5） ====================

    private WaterPriceTier tier(String name, String min, String max, String price) {
        WaterPriceTier t = new WaterPriceTier();
        t.setTierName(name);
        if (min != null) t.setMinTon(new BigDecimal(min));
        if (max != null) t.setMaxTon(new BigDecimal(max));
        t.setPricePerTon(new BigDecimal(price));
        return t;
    }

    @Test
    void tieredFeeReturnsZeroWhenNoTiers() {
        when(waterPriceTierMapper.selectList(any())).thenReturn(List.of());

        BigDecimal fee = service.calculateTieredWaterFee(BigDecimal.valueOf(100), "HQ001");

        assertEquals(0, BigDecimal.ZERO.compareTo(fee));
    }

    @Test
    void tieredFeeSingleUnlimitedTier() {
        when(waterPriceTierMapper.selectList(any()))
                .thenReturn(List.of(tier("一档", "0", null, "3")));

        BigDecimal fee = service.calculateTieredWaterFee(BigDecimal.valueOf(10), "HQ001");

        assertEquals(0, new BigDecimal("30.00").compareTo(fee));
    }

    @Test
    void tieredFeeThreeTierSeedUsage250() {
        when(waterPriceTierMapper.selectList(any())).thenReturn(List.of(
                tier("第一档", "0", "180", "2.8"),
                tier("第二档", "180", "260", "3.8"),
                tier("第三档", "260", null, "5.6")));

        // 180×2.8 + 70×3.8 = 504 + 266 = 770
        BigDecimal fee = service.calculateTieredWaterFee(BigDecimal.valueOf(250), "HQ001");

        assertEquals(0, new BigDecimal("770.00").compareTo(fee));
    }

    @Test
    void tieredFeeThreeTierSeedUsage300() {
        when(waterPriceTierMapper.selectList(any())).thenReturn(List.of(
                tier("第一档", "0", "180", "2.8"),
                tier("第二档", "180", "260", "3.8"),
                tier("第三档", "260", null, "5.6")));

        // 180×2.8 + 80×3.8 + 40×5.6 = 504 + 304 + 224 = 1032
        BigDecimal fee = service.calculateTieredWaterFee(BigDecimal.valueOf(300), "HQ001");

        assertEquals(0, new BigDecimal("1032.00").compareTo(fee));
    }

    @Test
    void tieredFeeBoundaryUsage180OnlyFirstTier() {
        when(waterPriceTierMapper.selectList(any())).thenReturn(List.of(
                tier("第一档", "0", "180", "2.8"),
                tier("第二档", "180", "260", "3.8"),
                tier("第三档", "260", null, "5.6")));

        // 恰用满第一档：180×2.8 = 504
        BigDecimal fee = service.calculateTieredWaterFee(BigDecimal.valueOf(180), "HQ001");

        assertEquals(0, new BigDecimal("504.00").compareTo(fee));
    }

    @Test
    void tieredFeeCrossTierUsage200() {
        when(waterPriceTierMapper.selectList(any())).thenReturn(List.of(
                tier("第一档", "0", "180", "2.8"),
                tier("第二档", "180", "260", "3.8"),
                tier("第三档", "260", null, "5.6")));

        // 180×2.8 + 20×3.8 = 504 + 76 = 580
        BigDecimal fee = service.calculateTieredWaterFee(BigDecimal.valueOf(200), "HQ001");

        assertEquals(0, new BigDecimal("580.00").compareTo(fee));
    }
}
```

- [ ] **Step 2: 跑红**

Run: `mvn -q "-pl" modules/module-billing "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test`
Expected: BUILD FAILURE，编译错 `找不到符号: 类 BillingServiceImpl`（TDD 红）。

- [ ] **Step 3: 写接口 + 实现（全文）**

`org/openwater/billing/service/BillingService.java`：

```java
package org.openwater.billing.service;

import com.baomidou.mybatisplus.extension.service.IService;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.excel.BillExcelVO;

import java.math.BigDecimal;
import java.util.List;

/**
 * 账单服务
 */
public interface BillingService extends IService<Bill> {

    /**
     * 根据抄表记录生成账单
     */
    Bill generateBill(Bill bill);

    /**
     * 批量生成账单
     */
    List<Bill> generateBatch(List<Bill> bills);

    /**
     * 核销/缴费（更新已收金额与状态）
     */
    Bill settleBill(String billNo, BigDecimal paidAmount);

    /**
     * 回滚账单（退款联动）：按退款金额递减已缴金额并重算状态；账单不存在时静默成功返回 null
     */
    Bill rollbackBill(String billNo, BigDecimal refundAmount);

    /**
     * 导出账单列表（转为 Excel VO）
     */
    List<BillExcelVO> listForExport(Integer status);
}
```

`org/openwater/billing/service/impl/BillingServiceImpl.java`（旧源 237 行逐字 port，仅包/实体/Mapper 换 OpenWater 源）：

```java
package org.openwater.billing.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.openwater.billing.entity.Bill;
import org.openwater.common.exception.BusinessException;
import org.openwater.billing.excel.BillExcelVO;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.common.result.ResultCode;
import org.openwater.billing.service.BillingService;
import org.openwater.metering.entity.WaterPriceTier;
import org.openwater.metering.mapper.WaterPriceTierMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 账单服务实现
 *
 * <p>逐字 port 自 water-service-billing（Step 3 spec §6）。@RequiredArgsConstructor 保留旧款：
 * baseMapper 走 ServiceImpl 继承注入（与 T4/T5 构造器注入款型差异备案）；跨模块
 * WaterPriceTierMapper 来自 module-metering（D-B1 单向依赖）。
 * 单号款式 D-B3：BILL-yyyyMMdd+%05d+3 位随机（不改 asset CA 款），uk_bill_no 兜底。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BillingServiceImpl extends ServiceImpl<BillMapper, Bill> implements BillingService {

    private final WaterPriceTierMapper waterPriceTierMapper;

    private static final AtomicLong BILL_SEQ = new AtomicLong(System.currentTimeMillis() % 100000);

    private static String nextBillNo() {
        // 追加 3 位随机段，降低多实例部署时进程内序列重复造成单号冲突的概率（数据库唯一约束最终兜底）
        return "BILL-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd")) +
                String.format("%05d", BILL_SEQ.incrementAndGet() % 100000) +
                String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }

    private BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Bill generateBill(Bill bill) {
        if (bill == null) {
            throw new BusinessException(ResultCode.BILLING_FAILED, "账单信息不能为空");
        }
        if (bill.getCustomerNo() == null || bill.getCustomerNo().isBlank() || bill.getBillMonth() == null) {
            throw new BusinessException(ResultCode.BILLING_FAILED, "账单幂等键缺失：用户编号/账单月份不能为空");
        }
        Bill existing = findByNaturalKey(bill);
        if (existing != null) return existing;
        // 若调用方未填水费且提供了用量，则按阶梯水价自动计算
        if (bill.getWaterFee() == null && bill.getUsageAmount() != null
                && bill.getUsageAmount().compareTo(BigDecimal.ZERO) > 0) {
            bill.setWaterFee(calculateTieredWaterFee(bill.getUsageAmount(), bill.getCompanyCode()));
        }
        if (bill.getWaterFee() == null) {
            throw new BusinessException(ResultCode.BILLING_FAILED, "水费不能为空");
        }
        if (bill.getBillNo() == null || bill.getBillNo().isBlank()) {
            bill.setBillNo(nextBillNo());
        }
        BigDecimal total = BigDecimal.ZERO;
        total = total.add(nvl(bill.getWaterFee()));
        total = total.add(nvl(bill.getSewageFee()));
        total = total.add(nvl(bill.getExtraFee()));
        bill.setTotalAmount(total);
        if (bill.getPaidAmount() == null) {
            bill.setPaidAmount(BigDecimal.ZERO);
        }
        bill.setStatus(0);
        bill.setGenerateTime(LocalDateTime.now());
        try {
            this.save(bill);
            log.info("账单生成成功: billNo={}, total={}", bill.getBillNo(), total);
            return bill;
        } catch (DataIntegrityViolationException ex) {
            existing = findByNaturalKey(bill);
            if (existing != null) return existing;
            throw new BusinessException(ResultCode.BILLING_FAILED, "账单保存失败");
        }
    }

    private Bill findByNaturalKey(Bill bill) {
        return baseMapper.selectOne(new QueryWrapper<Bill>()
                .eq("customer_no", bill.getCustomerNo()).eq("bill_month", bill.getBillMonth())
                .eq("deleted", 0));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<Bill> generateBatch(List<Bill> bills) {
        if (bills == null || bills.isEmpty()) {
            return List.of();
        }
        for (Bill bill : bills) {
            generateBill(bill);
        }
        return bills;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Bill settleBill(String billNo, BigDecimal paidAmount) {
        if (paidAmount == null || paidAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(ResultCode.BILLING_FAILED, "核销金额不能为负");
        }
        Bill bill = this.lambdaQuery().eq(Bill::getBillNo, billNo).one();
        if (bill == null) {
            throw new BusinessException(ResultCode.BILLING_FAILED, "账单不存在：" + billNo);
        }
        if (bill.getStatus() != null && (bill.getStatus() == 1 || bill.getStatus() == 3)) {
            // 状态 1=已缴清、3=已作废：不可再核销
            throw new BusinessException(ResultCode.BILLING_FAILED, "账单当前状态不可核销：" + billNo);
        }
        BigDecimal paid = bill.getPaidAmount() == null ? BigDecimal.ZERO : bill.getPaidAmount();
        BigDecimal total = bill.getTotalAmount() == null ? BigDecimal.ZERO : bill.getTotalAmount();
        if (paid.add(paidAmount).compareTo(total) > 0) {
            throw new BusinessException(ResultCode.BILLING_FAILED, "核销金额超过应缴金额：" + billNo);
        }
        // 原子累加核销金额，避免并发/多次部分缴费时 read-modify-write 相互覆盖（R-B2）
        int rows = baseMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<Bill>()
                        .eq("bill_no", billNo).eq("deleted", 0)
                        .in("status", 0, 2)
                        .setSql("paid_amount = IFNULL(paid_amount, 0) + {0}", paidAmount)
                        // 已缴清才置 1；未缴清保持原状态（0=未缴/2=逾期），避免把逾期单错误降级
                        .setSql("status = CASE WHEN IFNULL(paid_amount, 0) + {0} >= IFNULL(total_amount, 0) THEN 1 ELSE status END", paidAmount));
        if (rows == 0) {
            throw new BusinessException(ResultCode.BILLING_FAILED, "账单状态已变化，请刷新后重试：" + billNo);
        }
        return this.lambdaQuery().eq(Bill::getBillNo, billNo).one();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Bill rollbackBill(String billNo, BigDecimal refundAmount) {
        Bill bill = this.lambdaQuery().eq(Bill::getBillNo, billNo).one();
        if (bill == null) {
            // 账单不存在时保持直接支付场景的兼容语义，由支付侧完成退款记录
            log.warn("回滚账单未找到(按成功处理): billNo={}", billNo);
            return null;
        }
        if (bill.getStatus() != null && bill.getStatus() == 3) {
            // 已作废单不可回滚
            throw new BusinessException(ResultCode.BILLING_FAILED, "账单已作废不可回滚：" + billNo);
        }
        BigDecimal amt = refundAmount == null ? BigDecimal.ZERO : refundAmount;
        // 按退款金额递减已缴金额（此前清零会抹掉其他支付单的已缴记录）（R-B3）
        // 备案（旧源语义瑕疵逐字保留）：已缴单回滚后 status 保持 1 不自动降级，Phase ③ 债务台账记录
        baseMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<Bill>()
                        .eq("bill_no", billNo).eq("deleted", 0)
                        .setSql("paid_amount = GREATEST(IFNULL(paid_amount, 0) - {0}, 0)", amt)
                        .setSql("status = CASE WHEN GREATEST(IFNULL(paid_amount, 0) - {0}, 0) >= IFNULL(total_amount, 0) THEN 1 ELSE status END", amt));
        log.info("账单已回滚: billNo={}, refundAmount={}", billNo, amt);
        return this.lambdaQuery().eq(Bill::getBillNo, billNo).one();
    }

    @Override
    public List<BillExcelVO> listForExport(Integer status) {
        List<Bill> list = this.lambdaQuery()
                .eq(status != null, Bill::getStatus, status)
                .orderByDesc(Bill::getGenerateTime)
                .list();
        java.util.ArrayList<BillExcelVO> result = new java.util.ArrayList<>(list.size());
        for (Bill b : list) {
            BillExcelVO vo = new BillExcelVO();
            vo.setBillNo(b.getBillNo());
            vo.setCustomerNo(b.getCustomerNo());
            vo.setCustomerName(b.getCustomerName());
            vo.setCompanyCode(b.getCompanyCode());
            vo.setBillMonth(b.getBillMonth());
            vo.setUsageAmount(b.getUsageAmount());
            vo.setWaterFee(b.getWaterFee());
            vo.setSewageFee(b.getSewageFee());
            vo.setExtraFee(b.getExtraFee());
            vo.setTotalAmount(b.getTotalAmount());
            vo.setPaidAmount(b.getPaidAmount());
            vo.setStatusText(statusText(b.getStatus()));
            vo.setGenerateTime(b.getGenerateTime());
            result.add(vo);
        }
        return result;
    }

    private static String statusText(Integer status) {
        if (status == null) return "-";
        return switch (status) {
            case 0 -> "未缴";
            case 1 -> "已缴";
            case 2 -> "逾期";
            case 3 -> "作废";
            default -> String.valueOf(status);
        };
    }

    /**
     * 阶梯水价计费：按各档位与用量的交集分段计费（R-B5；D-B6：保留 public 且不进接口，测试直调）
     */
    public BigDecimal calculateTieredWaterFee(BigDecimal usage, String companyCode) {
        List<WaterPriceTier> tiers = waterPriceTierMapper.selectList(
                new LambdaQueryWrapper<WaterPriceTier>()
                        .eq(WaterPriceTier::getStatus, 1)
                        .eq(WaterPriceTier::getDeleted, 0)
                        .and(w -> w.isNull(WaterPriceTier::getCompanyCode)
                                .or().eq(WaterPriceTier::getCompanyCode, companyCode == null ? "" : companyCode))
                        .orderByAsc(WaterPriceTier::getMinTon));
        if (tiers.isEmpty()) {
            return BigDecimal.ZERO;
        }
        BigDecimal fee = BigDecimal.ZERO;
        BigDecimal remaining = usage;
        BigDecimal prevMax = BigDecimal.ZERO;
        for (WaterPriceTier tier : tiers) {
            if (remaining.compareTo(BigDecimal.ZERO) <= 0) break;
            BigDecimal tierMin = tier.getMinTon() == null ? BigDecimal.ZERO : tier.getMinTon();
            BigDecimal tierMax = tier.getMaxTon(); // null = 无上限
            BigDecimal cap = tierMax == null ? usage : tierMax.min(usage);
            BigDecimal overlap = cap.subtract(prevMax);
            if (overlap.compareTo(BigDecimal.ZERO) > 0) {
                fee = fee.add(overlap.multiply(tier.getPricePerTon()));
                remaining = remaining.subtract(overlap);
            }
            prevMax = tierMax == null ? usage : tierMax;
        }
        return fee.setScale(2, java.math.RoundingMode.HALF_UP);
    }
}
```

- [ ] **Step 4: 跑绿**

Run: `mvn -q "-pl" modules/module-billing "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test`
Expected: `Tests run: 15, Failures: 0, Errors: 0`（旧 9 + 新 6；metering 30 零回归）；EXIT=0。
若遇 MP 懒解析异常（MybatisPlusException: Unable to get MybatisMapperProxy）→ 按 Step 1 已置的 entityClass 预防处理，不改产品码。

- [ ] **Step 5: 定点 commit**

```bash
git add openwater-server/modules/module-billing/src/main/java/org/openwater/billing/service/BillingService.java openwater-server/modules/module-billing/src/main/java/org/openwater/billing/service/impl/BillingServiceImpl.java openwater-server/modules/module-billing/src/test/java/org/openwater/billing/service/impl/BillingServiceImplTest.java
git status --short
git commit -m "feat(step3): T4 Billing service 幂等重放/核销原子/退款回滚/阶梯计费（旧 9 测带入+阶梯 6 新测）"
```

---

### Task 5: TDD UrgeController（旧 1 测带入 + 违约金红线 4 新测 = 5 测试）

**Files:**
- Test: `openwater-server/modules/module-billing/src/test/java/org/openwater/billing/controller/UrgeControllerTest.java`
- Create: `openwater-server/modules/module-billing/src/main/java/org/openwater/billing/controller/UrgeController.java`

- [ ] **Step 1: 写失败测试（全文）**

```java
package org.openwater.billing.controller;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.asset.mapper.CustomerMapper;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.mapper.BillMapper;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UrgeControllerTest {

    private final BillMapper billMapper = mock(BillMapper.class);
    private final CustomerMapper customerMapper = mock(CustomerMapper.class);
    private final UrgeController controller = new UrgeController(billMapper, customerMapper);

    @BeforeAll
    static void initTableInfo() {
        // 陷阱预防（spec §9）：buildWrapper 的 LambdaQueryWrapper SFunction 解析需 TableInfo 列缓存
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Bill.class);
    }

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(controller, "overdueDays", 30);
        ReflectionTestUtils.setField(controller, "lateFeeDailyRate", new java.math.BigDecimal("0.001"));
    }

    private Bill bill(String total, String paid, LocalDateTime generateTime) {
        Bill b = new Bill();
        b.setBillNo("B-TEST");
        b.setCustomerNo("C-TEST");
        b.setCompanyCode("HQ001");
        b.setTotalAmount(total == null ? null : new BigDecimal(total));
        b.setPaidAmount(paid == null ? null : new BigDecimal(paid));
        b.setGenerateTime(generateTime);
        return b;
    }

    private Page<Bill> pageOf(Bill... bills) {
        Page<Bill> page = new Page<>(1, 10);
        page.setRecords(List.of(bills));
        page.setTotal(bills.length);
        return page;
    }

    @Test
    @SuppressWarnings("unchecked")
    void pageSummaryAggregatesViaSql() {
        // 旧仓 UrgeSummaryTest 逐字带入（selectMaps 桩→summary 断言）
        when(billMapper.selectPage(any(), any())).thenReturn(new Page<>());
        when(billMapper.selectMaps(any())).thenReturn(List.of(Map.of(
                "cnt", 3L,
                "unpaid", new java.math.BigDecimal("300.00"),
                "late_fee", new java.math.BigDecimal("9.00"))));

        Map<String, Object> data = controller.page(1, 10, null, null).getData();

        Map<String, Object> summary = (Map<String, Object>) data.get("summary");
        assertThat(summary.get("count")).isEqualTo(3L);
        assertThat((java.math.BigDecimal) summary.get("totalUnpaid")).isEqualByComparingTo("300.00");
        assertThat((java.math.BigDecimal) summary.get("totalLateFee")).isEqualByComparingTo("9.00");
        assertThat((java.math.BigDecimal) summary.get("totalDue")).isEqualByComparingTo("309.00");
    }

    // ==================== 违约金红线 R-B4（D-B6 同批新增） ====================

    @Test
    @SuppressWarnings("unchecked")
    void lateFeeCappedAtUnpaidPrincipal() {
        // unpaid=200, rate=0.5, days=100 → 裸违约金 10000 → LEAST 封顶 200.00
        ReflectionTestUtils.setField(controller, "lateFeeDailyRate", new BigDecimal("0.5"));
        Bill b = bill("200.00", "0.00", LocalDateTime.now().minusDays(100));
        when(billMapper.selectPage(any(), any())).thenReturn(pageOf(b));
        when(billMapper.selectMaps(any())).thenReturn(List.of());
        when(customerMapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> data = controller.page(1, 10, null, null).getData();
        List<UrgeController.UrgeRow> rows = (List<UrgeController.UrgeRow>) data.get("records");

        assertThat(rows).hasSize(1);
        UrgeController.UrgeRow row = rows.get(0);
        assertThat(row.getUnpaidAmount()).isEqualByComparingTo("200.00");
        assertThat(row.getLateFee()).isEqualByComparingTo("200.00"); // 封顶=本金
        assertThat(row.getTotalDue()).isEqualByComparingTo("400.00");
    }

    @Test
    @SuppressWarnings("unchecked")
    void lateFeeZeroWhenFullyPaid() {
        Bill b = bill("100.00", "100.00", LocalDateTime.now().minusDays(50));
        when(billMapper.selectPage(any(), any())).thenReturn(pageOf(b));
        when(billMapper.selectMaps(any())).thenReturn(List.of());
        when(customerMapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> data = controller.page(1, 10, null, null).getData();
        UrgeController.UrgeRow row = ((List<UrgeController.UrgeRow>) data.get("records")).get(0);

        assertThat(row.getUnpaidAmount()).isEqualByComparingTo("0.00");
        assertThat(row.getLateFee()).isEqualByComparingTo("0.00");
        assertThat(row.getTotalDue()).isEqualByComparingTo("0.00");
    }

    @Test
    @SuppressWarnings("unchecked")
    void lateFeeZeroWhenOverdueDaysZero() {
        Bill b = bill("100.00", "0.00", LocalDateTime.now());
        when(billMapper.selectPage(any(), any())).thenReturn(pageOf(b));
        when(billMapper.selectMaps(any())).thenReturn(List.of());
        when(customerMapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> data = controller.page(1, 10, null, null).getData();
        UrgeController.UrgeRow row = ((List<UrgeController.UrgeRow>) data.get("records")).get(0);

        assertThat(row.getOverdueDays()).isEqualTo(0L);
        assertThat(row.getLateFee()).isEqualByComparingTo("0.00");
        assertThat(row.getTotalDue()).isEqualByComparingTo("100.00");
    }

    @Test
    void pageExposesUrgeConfigKeys() {
        when(billMapper.selectPage(any(), any())).thenReturn(new Page<>());
        when(billMapper.selectMaps(any())).thenReturn(List.of());

        Map<String, Object> data = controller.page(1, 10, null, null).getData();

        Map<String, Object> config = (Map<String, Object>) data.get("config");
        assertThat(config.get("overdueDays")).isEqualTo(30);
        assertThat((BigDecimal) config.get("lateFeeDailyRate")).isEqualByComparingTo("0.001");
        assertThat(config.get("payDeadlineDays")).isEqualTo(15);
    }
}
```

- [ ] **Step 2: 跑红**

Run: `mvn -q "-pl" modules/module-billing "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test -Dtest=UrgeControllerTest`
Expected: BUILD FAILURE，编译错 `找不到符号: 类 UrgeController`。

- [ ] **Step 3: 写 UrgeController（全文，旧源 237 行逐字 port：路由 /urge→/api/billing/urge；@SysLog/@Operation→@PreAuthorize+@OperLog；未用 import DateTimeFormatter 砍除备案；Customer/CustomerMapper 用 module-asset 源 D-B1）**

```java
package org.openwater.billing.controller;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.openwater.asset.entity.Customer;
import org.openwater.asset.mapper.CustomerMapper;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.excel.UrgeExcelVO;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.billing.util.Aggregates;
import org.openwater.common.result.Result;
import org.openwater.system.log.OperLog;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 欠费催缴接口：
 * 欠费本金 = 应收总额 - 已缴金额；
 * 违约金 = 欠费本金 × 日费率 × 逾期天数，封顶不超过欠费本金
 * （《城镇供水价格管理办法》第三十二条 + 《民法典》第585条，默认日千分之一）。
 *
 * <p>逐字 port 自 water-data-center UrgeController（Step 3 spec §6）：controller 层查询
 * 保真（BillMapper/CustomerMapper 直注入）；读端 page 零挂牌（D-M4 同款口径）、export 挂
 * @OperLog（R-B4 违约金口径：行算与 SQL 聚合逐字段一致）。
 */
@Slf4j
@RestController
@RequestMapping("/api/billing/urge")
@RequiredArgsConstructor
public class UrgeController {

    private final BillMapper billMapper;
    private final CustomerMapper customerMapper;

    /** 账单出账多少天后进入催缴 */
    @Value("${water.urge.overdue-days:30}")
    private int overdueDays;

    /** 违约金日费率（默认日千分之一） */
    @Value("${water.urge.late-fee-daily-rate:0.001}")
    private BigDecimal lateFeeDailyRate;

    /** 催缴单缴费宽限期（天） */
    @Value("${water.urge.pay-deadline-days:15}")
    private int payDeadlineDays;

    /** 催缴行视图 */
    @Data
    public static class UrgeRow {
        private Long billId;
        private String billNo;
        private String customerNo;
        private String customerName;
        private String address;
        private String companyCode;
        private LocalDateTime generateTime;
        private BigDecimal usageAmount;
        private BigDecimal totalAmount;
        private BigDecimal paidAmount;
        private BigDecimal unpaidAmount;
        private Long overdueDays;
        private BigDecimal lateFee;
        private BigDecimal totalDue;
    }

    @PreAuthorize("@ss.hasPermi('billing:urge:query')")
    @GetMapping("/page")
    public Result<Map<String, Object>> page(
            @RequestParam(name = "current", defaultValue = "1") long current,
            @RequestParam(name = "size", defaultValue = "10") long size,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "companyCode", required = false) String companyCode) {
        LocalDateTime deadline = LocalDateTime.now().minusDays(overdueDays);
        LambdaQueryWrapper<Bill> w = buildWrapper(deadline, keyword, companyCode);
        Page<Bill> billPage = billMapper.selectPage(new Page<>(current, size), w);

        List<UrgeRow> rows = toUrgeRows(billPage.getRecords());
        Map<String, Object> data = new HashMap<>();
        data.put("records", rows);
        data.put("total", billPage.getTotal());
        // 汇总：当前过滤条件下全部欠费（SQL 聚合，不再全量拉取）
        data.put("summary", summaryOf(deadline, keyword, companyCode));
        data.put("config", Map.of(
                "overdueDays", overdueDays,
                "lateFeeDailyRate", lateFeeDailyRate,
                "payDeadlineDays", payDeadlineDays));
        return Result.success(data);
    }

    @PreAuthorize("@ss.hasPermi('billing:urge:export')")
    @OperLog(module = "billing", action = "export-urge")
    @GetMapping("/export")
    public void export(
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "companyCode", required = false) String companyCode,
            HttpServletResponse response) throws Exception {
        LocalDateTime deadline = LocalDateTime.now().minusDays(overdueDays);
        List<UrgeRow> rows = toUrgeRows(billMapper.selectList(buildWrapper(deadline, keyword, companyCode)));

        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("urge-notice-" + LocalDate.now(), StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");

        String payDeadline = LocalDate.now().plusDays(payDeadlineDays).toString();
        List<UrgeExcelVO> excelRows = new ArrayList<>();
        for (UrgeRow r : rows) {
            UrgeExcelVO vo = new UrgeExcelVO();
            vo.setCustomerNo(r.getCustomerNo());
            vo.setCustomerName(r.getCustomerName());
            vo.setAddress(r.getAddress() == null ? "-" : r.getAddress());
            vo.setBillNo(r.getBillNo());
            vo.setGenerateTime(r.getGenerateTime() == null ? "-" : r.getGenerateTime().toLocalDate().toString());
            vo.setOverdueDays(String.valueOf(r.getOverdueDays()));
            vo.setUsageAmount(r.getUsageAmount() == null ? "0" : r.getUsageAmount().toPlainString());
            vo.setUnpaidAmount(r.getUnpaidAmount().toPlainString());
            vo.setLateFee(r.getLateFee().toPlainString());
            vo.setTotalDue(r.getTotalDue().toPlainString());
            vo.setPayDeadline(payDeadline);
            excelRows.add(vo);
        }
        EasyExcel.write(response.getOutputStream(), UrgeExcelVO.class).sheet("催缴单").doWrite(excelRows);
        log.info("催缴单导出完成: {} 条", excelRows.size());
    }

    private LambdaQueryWrapper<Bill> buildWrapper(LocalDateTime deadline, String keyword, String companyCode) {
        LambdaQueryWrapper<Bill> w = new LambdaQueryWrapper<>();
        w.eq(Bill::getStatus, 0)
                .lt(Bill::getGenerateTime, deadline)
                .eq(Bill::getDeleted, 0)
                .eq(org.springframework.util.StringUtils.hasText(companyCode), Bill::getCompanyCode, companyCode)
                .and(org.springframework.util.StringUtils.hasText(keyword), wr -> wr
                        .like(Bill::getBillNo, keyword)
                        .or().like(Bill::getCustomerNo, keyword)
                        .or().like(Bill::getCustomerName, keyword))
                .orderByAsc(Bill::getGenerateTime);
        return w;
    }

    /** 当前过滤条件下逾期欠费汇总（SQL 聚合；违约金公式与 toUrgeRows 逐字段一致：unpaid×日费率×逾期天数，封顶本金） */
    private Map<String, Object> summaryOf(LocalDateTime deadline, String keyword, String companyCode) {
        String u = "ROUND(GREATEST(IFNULL(total_amount,0) - IFNULL(paid_amount,0), 0), 2)";
        String days = "DATEDIFF(CURDATE(), DATE(IFNULL(generate_time, NOW())))";
        String fee = "LEAST(ROUND(" + u + " * " + lateFeeDailyRate.toPlainString() + " * " + days + ", 2), " + u + ")";
        QueryWrapper<Bill> w = new QueryWrapper<Bill>()
                .select("COUNT(*) AS cnt",
                        "IFNULL(SUM(" + u + "), 0) AS unpaid",
                        "IFNULL(SUM(" + fee + "), 0) AS late_fee")
                .eq("status", 0)
                .lt("generate_time", deadline)
                .eq("deleted", 0)
                .eq(StringUtils.hasText(companyCode), "company_code", companyCode)
                .and(StringUtils.hasText(keyword), wr -> wr
                        .like("bill_no", keyword)
                        .or().like("customer_no", keyword)
                        .or().like("customer_name", keyword));
        Map<String, Object> r = Aggregates.first(billMapper.selectMaps(w));
        BigDecimal unpaid = Aggregates.asDecimal(r == null ? null : r.get("unpaid"));
        BigDecimal lateFee = Aggregates.asDecimal(r == null ? null : r.get("late_fee"));
        Map<String, Object> summary = new HashMap<>();
        summary.put("count", r == null ? 0L : Aggregates.asLong(r.get("cnt")));
        summary.put("totalUnpaid", unpaid.setScale(2, RoundingMode.HALF_UP));
        summary.put("totalLateFee", lateFee.setScale(2, RoundingMode.HALF_UP));
        summary.put("totalDue", unpaid.add(lateFee).setScale(2, RoundingMode.HALF_UP));
        return summary;
    }

    /** 账单 → 催缴行（含违约金试算），并批量补齐客户地址 */
    private List<UrgeRow> toUrgeRows(List<Bill> bills) {
        List<UrgeRow> rows = new ArrayList<>(bills.size());
        for (Bill b : bills) {
            UrgeRow row = new UrgeRow();
            row.setBillId(b.getId());
            row.setBillNo(b.getBillNo());
            row.setCustomerNo(b.getCustomerNo());
            row.setCustomerName(b.getCustomerName());
            row.setCompanyCode(b.getCompanyCode());
            row.setGenerateTime(b.getGenerateTime());
            row.setUsageAmount(b.getUsageAmount());
            row.setTotalAmount(b.getTotalAmount());
            BigDecimal paid = b.getPaidAmount() == null ? BigDecimal.ZERO : b.getPaidAmount();
            BigDecimal total = b.getTotalAmount() == null ? BigDecimal.ZERO : b.getTotalAmount();
            BigDecimal unpaid = total.subtract(paid).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            row.setPaidAmount(paid);
            row.setUnpaidAmount(unpaid);
            long days = 0;
            if (b.getGenerateTime() != null) {
                days = java.time.temporal.ChronoUnit.DAYS.between(b.getGenerateTime().toLocalDate(), LocalDate.now());
            }
            row.setOverdueDays(days);
            // 违约金 = 本金 × 日费率 × 逾期天数，封顶不超本金
            BigDecimal fee = unpaid.multiply(lateFeeDailyRate)
                    .multiply(BigDecimal.valueOf(days))
                    .setScale(2, RoundingMode.HALF_UP);
            row.setLateFee(fee.min(unpaid));
            row.setTotalDue(unpaid.add(row.getLateFee()));
            rows.add(row);
        }
        // 批量补客户地址
        List<String> nos = rows.stream().map(UrgeRow::getCustomerNo)
                .filter(no -> no != null && !no.isBlank()).distinct().toList();
        if (!nos.isEmpty()) {
            Map<String, Customer> byNo = customerMapper.selectList(
                            new LambdaQueryWrapper<Customer>().in(Customer::getCustomerNo, nos)).stream()
                    .collect(Collectors.toMap(Customer::getCustomerNo, Function.identity(), (a, b) -> a));
            for (UrgeRow row : rows) {
                Customer c = row.getCustomerNo() == null ? null : byNo.get(row.getCustomerNo());
                if (c != null) {
                    row.setAddress(c.getAddress());
                }
            }
        }
        return rows;
    }
}
```

- [ ] **Step 4: 跑绿**

Run: `mvn -q "-pl" modules/module-billing "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test`
Expected: `UrgeControllerTest Tests run: 5, Failures: 0` + `BillingServiceImplTest Tests run: 15, Failures: 0` + metering 30 零回归；EXIT=0。

- [ ] **Step 5: 定点 commit**

```bash
git add openwater-server/modules/module-billing/src/main/java/org/openwater/billing/controller/UrgeController.java openwater-server/modules/module-billing/src/test/java/org/openwater/billing/controller/UrgeControllerTest.java
git status --short
git commit -m "feat(step3): T5 催缴 UrgeController 违约金试算/SQL 聚合汇总/地址回填（旧 1 测带入+红线 4 新测）"
```

---

### Task 6: BillingController（6 端点）

**Files:**
- Create: `openwater-server/modules/module-billing/src/main/java/org/openwater/billing/controller/BillingController.java`

- [ ] **Step 1: 写 BillingController 全文（旧源 89 行逐字 port：/billing→/api/billing；@SysLog/@Operation/@InternalApi→@PreAuthorize+@OperLog；Result&lt;Page&gt;→Result&lt;PageResult&gt; 备案；swagger import 砍除）**

```java
package org.openwater.billing.controller;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.excel.BillExcelVO;
import org.openwater.billing.service.BillingService;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.Result;
import org.openwater.system.log.OperLog;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletResponse;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 账单业务接口（spec §5 端点矩阵 #1~#6：D-B2 旧 @InternalApi 收编为登录+权限码；
 * 核销/回滚为资金链端点 R-B2/R-B3，Step 4 payment 服务层直调 BillingService 不走 HTTP）。
 *
 * <p>鉴权：方法级 {@code @PreAuthorize("@ss.hasPermi(...)")}（bean "ss"；operator 未授
 * billing:* → 403 负检查样本）。权限码唯一事实源=V9__billing_seed.sql BUTTON 行。
 */
@RestController
@RequestMapping("/api/billing")
@RequiredArgsConstructor
public class BillingController {

    private final BillingService billingService;

    @PreAuthorize("@ss.hasPermi('billing:bill:generate')")
    @OperLog(module = "billing", action = "generate-bill")
    @PostMapping("/generate")
    public Result<Bill> generate(@RequestBody Bill bill) {
        return Result.success(billingService.generateBill(bill));
    }

    @PreAuthorize("@ss.hasPermi('billing:bill:generate-batch')")
    @OperLog(module = "billing", action = "generate-batch")
    @PostMapping("/generate-batch")
    public Result<List<Bill>> generateBatch(@RequestBody List<Bill> bills) {
        return Result.success(billingService.generateBatch(bills));
    }

    @PreAuthorize("@ss.hasPermi('billing:bill:settle')")
    @OperLog(module = "billing", action = "settle-bill")
    @PostMapping("/settle")
    public Result<Bill> settle(@RequestParam String billNo,
                               @RequestParam BigDecimal paidAmount) {
        return Result.success(billingService.settleBill(billNo, paidAmount));
    }

    @PreAuthorize("@ss.hasPermi('billing:bill:rollback')")
    @OperLog(module = "billing", action = "rollback-bill")
    @PostMapping("/rollback")
    public Result<Bill> rollback(@RequestParam String billNo,
                                 @RequestParam(required = false) BigDecimal refundAmount) {
        return Result.success(billingService.rollbackBill(billNo, refundAmount));
    }

    @PreAuthorize("@ss.hasPermi('billing:bill:query')")
    @GetMapping("/page")
    public Result<PageResult<Bill>> page(@RequestParam(name = "current", defaultValue = "1") long current,
                                         @RequestParam(name = "size", defaultValue = "10") long size,
                                         @RequestParam(name = "status", required = false) Integer status) {
        Page<Bill> p = billingService.lambdaQuery()
                .eq(status != null, Bill::getStatus, status)
                .orderByDesc(Bill::getGenerateTime)
                .page(new Page<>(current, size));
        return Result.success(PageResult.of(p.getTotal(), current, size, p.getRecords()));
    }

    @PreAuthorize("@ss.hasPermi('billing:bill:export')")
    @OperLog(module = "billing", action = "export-bill")
    @GetMapping("/export")
    public void export(HttpServletResponse response,
                       @RequestParam(name = "status", required = false) Integer status) throws Exception {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("bills", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");
        List<BillExcelVO> data = billingService.listForExport(status);
        EasyExcel.write(response.getOutputStream(), BillExcelVO.class).sheet("账单列表").doWrite(data);
    }
}
```

- [ ] **Step 2: 编译验证**

Run: `mvn -q "-pl" modules/module-billing -am compile`
Expected: 零输出，exit 0。

- [ ] **Step 3: 模块回归**

Run: `mvn -q "-pl" modules/module-billing "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test`
Expected: billing 20（15+5）+ metering 30 全绿零回归；EXIT=0。

- [ ] **Step 4: 定点 commit**

```bash
git add openwater-server/modules/module-billing/src/main/java/org/openwater/billing/controller/BillingController.java
git status --short
git commit -m "feat(step3): T6 BillingController 6 端点（@ss.hasPermi 6/6 + @OperLog 5 写端含 export D-M4 同款）"
```

---

### Task 7: Gate（verify + 启动 + Flyway + 冒烟 12 行 + 台账）

**Files:**
- Modify: `docs/superpowers/plans/2026-10-18-openwater-phase2-step3-billing.md`（勾 checkbox）
- Modify: `docs/superpowers/plans/2026-10-17-openwater-phase1-PROGRESS.md`（追加 Step 3 Gate 验收段）

- [ ] **Step 1: `mvn clean verify` 全绿**

Run: `mvn clean verify`（workdir `openwater-server`）
Expected: **12 模块**全绿（framework×7+server+system/asset/metering/billing），总计 **175/175**（common 33/web 9/security 20/data 3/cache 7/system 28/asset 25/metering 30/billing 20；job/mq/server 0）。注意：实际模块数以根 `<modules>` 清点为准（12，非散文可能旧数）。

- [ ] **Step 2: 打包 + 启动（deploy/.env 凭据注入；WATER_JWT_SECRET 现场 64 hex 不落盘；8080 占用复检；启动后 java 双杀回收）**

```powershell
# 打包
mvn -q "-pl" openwater-server/server "-am" package -DskipTests
# 环境注入（凭据自 deploy/.env 读取，禁打印）；真实 JVM 直启（绕 javapath shim）
$env:MYSQL_HOST="127.0.0.1"; $env:MYSQL_DB="openwater"; $env:REDIS_PORT="16379"
$env:WATER_JWT_SECRET=(-join((1..64)|%{"{0:x}"-f(Get-Random -Max 16)}))
Start-Process -FilePath (Get-Command java).Source -ArgumentList "-jar","server\target\openwater-server-0.1.0-SNAPSHOT.jar" -RedirectStandardOutput boot.out -RedirectStandardError boot.err
# 日志扫描：FATAL/APPLICATION FAILED/generated security password 0 命中；Flyway "now at version v8"/"v9" 命中
# 登录冒烟后：Get-CimInstance Win32_Process 过滤 CommandLine 杀双 java 进程；8080 FREE 复检
```

- [ ] **Step 3: Flyway + 冒烟 12 行（凭据自 deploy/.env；curl.exe；MySQL 取证 `docker exec -e MYSQL_PWD="…" deploy-mysql-1 mysql -u"…" openwater -e "…"` 禁内联 -p）**

| # | 断言 | 命令要点 | 期望 |
|---|---|---|---|
| 1 | admin 登录 | POST /api/auth/login admin/admin123 | token，userId=5001 |
| 2 | 生成账单（阶梯计费） | POST /api/billing/generate {customerNo:"CUST-SM-BILL-00",customerName:"冒烟客户",companyCode:"HQ001",billMonth:"2026-10-01",usageAmount:250} | **waterFee=770.00**（180×2.8+70×3.8）、total=770.00、billNo BILL- 前缀、status=0 |
| 3 | 幂等重放红线 | 同 body 二次 POST | **同 id**（R-B1），page 记录数不增 |
| 4 | 部分核销 | POST /api/billing/settle?billNo=B-xxx&paidAmount=100 | paid=100 status=0 |
| 5 | 超额拒绝 | settle paidAmount=1000 | HTTP 400 + body code 400「核销金额超过应缴金额」（R-B2） |
| 6 | 补足缴清 | settle paidAmount=670 | paid=770 **status=1** |
| 7 | 已缴不可再核销 | 再 settle 100 | 400「账单当前状态不可核销」 |
| 8 | 干净回滚路径 | 生成月 2026-09-01 第二单→settle 50→rollback 50 | paid=0 status=0（R-B3；GREATEST 不穿越 0） |
| 9 | 催缴分页+汇总 | GET /api/billing/urge/page | count=1（demo 单）、totalUnpaid=200.00、totalLateFee=**27.80**（200×0.001×139 天，2026-10-18 基准；日期漂移按 0.001×DATEDIFF 公式重算备案）、config 三键 |
| 10 | 催缴导出 | GET /api/billing/urge/export → 文件头 4 字节 | PK 50 4B 03 04 xlsx，户号 CUST-002 |
| 11 | operator 403 负检查 | operator/123456 登录→generate+settle 各一次 | 双 403「没有相关权限」，t_bill 行数不变（BAD_WRITE=0） |
| 12 | Flyway+oper_log | `SELECT version,success FROM flyway_schema_history`；`SELECT action,COUNT(*) FROM t_sys_oper_log WHERE module='billing' GROUP BY action` | history 恰 **9 行**全 success=1（v1~v9）；6 action（generate/generate-batch/settle/rollback/export-bill/export-urge）各≥1 |

- [ ] **Step 4: 进程回收确认（java 双杀 + 8080 FREE；临时 boot.out/boot.err 清理）**

- [ ] **Step 5: PROGRESS 追加 Step 3 Gate 验收段**（插在 Step 2 Gate 段之后）：verify 结果/启动/Flyway 9 行/冒烟 12 行证据/oper_log 计次/散文滞后备案（模块 12、测试 175=155+20、checkbox 36/36 以实测为准）/遗留（回滚状态不降级瑕疵备案→Phase ③ 债务台账；催缴演示行留库备案；lateFee 日期基准备案）/资金链红线 R-B2/R-B3 首测通过记录

- [ ] **Step 6: 本 plan 36 checkbox 全勾**

- [ ] **Step 7: docs 定点 commit**

```bash
git add docs/superpowers/plans/2026-10-18-openwater-phase2-step3-billing.md docs/superpowers/plans/2026-10-17-openwater-phase1-PROGRESS.md
git status --short
git commit -m "docs(step3): Gate 验收段入 PROGRESS + plan 36 checkbox 全勾（module-billing 收官）"
```

---

## Self-Review 记录

1. **Spec 覆盖**：§1 范围→T1~T6；§4 V8→T3；§5 端点→T5(page/export)+T6(6 端点)；§6 实体/Service/Controller→T2/T4/T5/T6；§7 V9→T3；§8 测试 20→T4(15)+T5(5)；§9 红线→T4 测试+T7 冒烟；§10 pom→T1（depMgmt 已固化入 plan）；§11 冒烟→T7。无缺口。
2. **占位符扫描**：全部步骤含全文代码/精确命令；无 TBD/TODO。
3. **类型一致性**：Bill 字段/常量与 T4/T5/T6 引用一致；WaterPriceTier（metering）/Customer(asset) 引用与 D-B1 依赖一致；Result/PageResult/BusinessException/OperLog 签名与 OpenWater 实码核对一致（Result.getData @Data、PageResult.of(total,current,size,records)）。
