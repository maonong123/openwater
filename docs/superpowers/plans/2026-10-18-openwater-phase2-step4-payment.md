# OpenWater Phase ② Step 4：module-payment（收费/退款/IC卡/对账）Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 账单域之后的资金链收官模块：支付单（创建/成功回调/退款）+ IC 卡（开卡/充值/扣费/挂失/流水）+ 对账（显式批次/自动对账），四表 V10/V11，13 端点 13 权限码。

**Architecture:** 单模块 `modules/module-payment`（org.openwater.payment 平铺：entity×4/mapper×4/service×3/controller×3/excel×1/util×0）。旧三微服务（payment/iccard/reconcile）逐字 port 合一；Feign 换服务层直调（D-P2）；@RedisLock 沿用 starter-cache（D-P1）；currentOperator 改 SecurityContext（D-P4）。

**Tech Stack:** Java 17 + Spring Boot 3 + MyBatis-Plus 3.5.7 + EasyExcel 3.3.3（模块级自管）+ Redisson（starter-cache）+ Mockito 纯单测。

---

## 全局纪律（每个 subagent 任务书必须复述）

1. 仓库含大量旧仓（water-supply-platform/、water-web/）脏文件：**严禁 `git add -A`/`git add .`**，仅定点 add 本任务文件；add 前/commit 前 `git status --short` 复核暂存区集合。
2. V1~V9 迁移冻结不可改；本步只新增 V10__payment.sql / V11__payment_seed.sql（`openwater-server/server/src/main/resources/db/migration/`）。
3. 不连 MySQL/Redis、不启动应用、不手动执行 SQL（Flyway apply 归 T7 Gate）；单测全 Mockito 纯 mock。
4. plan 内联代码块=唯一实现口径（散文数字与内联块冲突时以块为准，三度先例成文）；不勾 plan checkbox、不改 spec/plan 文件（Gate 统一处理）。
5. spec §9 陷阱预防授权：MP 3.5.7 ServiceImpl.getEntityClass() 懒解析在 Mockito 纯 mock 下必抛 MybatisPlusException——测试加 `@BeforeEach ReflectionTestUtils.setField(service,"entityClass",X.class)`+预防注释；SFunction 列解析需 `@BeforeAll TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(),""), X.class)`；桩与实际路由不匹配时改桩+备案注释（先例 a714508/c2ba426/61a77ff/af553bb）。
6. 测试命令模板（workdir `D:\shuiwu\openwater-server`，pwsh 引号）：`mvn -q "-pl" modules/module-payment "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test`。
7. 报告格式 A 完成/B 偏离/C 证据/D 禁区确认/E 遗留，末行 `RESPONSE: PASS/FAIL/DONE`。
8. spec=`docs/superpowers/specs/2026-10-19-openwater-phase2-step4-payment.md`（§5 矩阵/§6 口径/§8 编排/§9 红线/§10 pom/§11 Gate）。

---

### Task 1: 骨架 pom 接线

**Files:**
- Create: `openwater-server/modules/module-payment/pom.xml`
- Modify: `openwater-server/pom.xml`（两处）
- Modify: `openwater-server/server/pom.xml`（一处）

- [ ] **Step 1: 新建 module-payment pom**

以 `modules/module-billing/pom.xml` 全文为基底（先读该文件），按下表差异改写（其余逐字保留含全部注释）：

| # | 位置 | 原文（billing） | 改为（payment） |
|---|---|---|---|
| 1 | artifactId | `<artifactId>openwater-module-billing</artifactId>` | `<artifactId>openwater-module-payment</artifactId>` |
| 2 | name | `<name>OpenWater :: Modules :: Billing</name>` | `<name>OpenWater :: Modules :: Payment</name>` |
| 3 | description | `账单模块：账单生成/核销/回滚/阶梯计费/欠费催缴（幂等 uk/核销原子/违约金保真）` | `收费支付模块：支付单/退款/IC卡/对账（回调幂等/退款回滚/流水余额一致）` |
| 4 | easyexcel 块前注释首行 | `EasyExcel（账单/催缴导出）。` | `EasyExcel（IC卡流水导出）。` |
| 5 | 块 A（module-metering 依赖+注释） | 整块删除 | 替换为块 A′：`<!-- 跨模块单源：module-billing 的 BillingService（D-P2 联动核销/回滚，单向无环 payment→billing） -->` + `<dependency><groupId>org.openwater</groupId><artifactId>openwater-module-billing</artifactId></dependency>`（注释一行紧贴依赖，款式同 billing 块 A） |
| 6 | 块 B（module-asset 依赖+注释） | 整块删除 | （无替代） |

其余保留：XML 头/modelVersion/parent(relativePath 注释逐字)/六件套依赖+注释/module-system 依赖+注释/easyexcel 3.3.3 依赖+偏差注释块/lombok(provided)+注释/starter-test(test)。

- [ ] **Step 2: 根 pom `<modules>` 加行**

在 `<module>modules/module-billing</module>` 行后加（同缩进 4 空格）：

```xml
        <module>modules/module-payment</module>
```

- [ ] **Step 3: 根 pom `<dependencyManagement>` 加条目**

在 billing 条目（注释+dependency 两行式）之后加，同款式仅换名（T1 教训：缺此行 server 无版本声明无法解析，首跑即红——本次直接写入）：

```xml
        <!-- 内部模块（供下游依赖声明使用）：module-payment 于 Phase ② Step 4 接线;缺此行则 server 的无版本兄弟风格声明无法解析 -->
        <dependency>
            <groupId>org.openwater</groupId>
            <artifactId>openwater-module-payment</artifactId>
            <version>${project.version}</version>
        </dependency>
```

- [ ] **Step 4: server pom 加依赖**

在 module-billing 依赖行（含其上注释行）之后加：

```xml
        <!-- Phase ② Step 4 接线：收费支付模块（支付/退款/IC卡/对账）。随 fat jar 扫描装配（scanBasePackages=org.openwater） -->
        <dependency>
            <groupId>org.openwater</groupId>
            <artifactId>openwater-module-payment</artifactId>
        </dependency>
```

- [ ] **Step 5: 编译验证**

Run: `mvn -q "-pl" modules/module-payment -am compile`（workdir `D:\shuiwu\openwater-server`）
Expected: 零输出，exit 0。

- [ ] **Step 6: 定点提交**

```bash
git add openwater-server/modules/module-payment/pom.xml openwater-server/pom.xml openwater-server/server/pom.xml
git status --short   # 复核暂存区恰 3 文件
git commit -m "feat(step4): T1 module-payment 骨架 pom 接线（billing 同款 + module-billing 直调依赖 D-P2）"
```

---

### Task 2: 四实体+四 Mapper+流水导出 VO

**Files:**
- Create: `openwater-server/modules/module-payment/src/main/java/org/openwater/payment/entity/PaymentOrder.java`
- Create: `openwater-server/modules/module-payment/src/main/java/org/openwater/payment/entity/IcCard.java`
- Create: `openwater-server/modules/module-payment/src/main/java/org/openwater/payment/entity/IcCardTrans.java`
- Create: `openwater-server/modules/module-payment/src/main/java/org/openwater/payment/entity/ReconcileRecord.java`
- Create: `openwater-server/modules/module-payment/src/main/java/org/openwater/payment/mapper/PaymentOrderMapper.java`
- Create: `openwater-server/modules/module-payment/src/main/java/org/openwater/payment/mapper/IcCardMapper.java`
- Create: `openwater-server/modules/module-payment/src/main/java/org/openwater/payment/mapper/IcCardTransMapper.java`
- Create: `openwater-server/modules/module-payment/src/main/java/org/openwater/payment/mapper/ReconcileRecordMapper.java`
- Create: `openwater-server/modules/module-payment/src/main/java/org/openwater/payment/excel/IcCardTransExcelVO.java`

- [ ] **Step 1: PaymentOrder 实体**

```java
package org.openwater.payment.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 支付单实体（业务列逐字平射旧 com.water.supply.entity.PaymentOrder；基列五件套继承 MpBaseEntity）。
 * 单号幂等：uk_payment_no——创建重放与回调抢占见 PaymentServiceImpl。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_payment_order")
public class PaymentOrder extends MpBaseEntity {

    /** 状态:0创建 */
    public static final int STATUS_CREATED = 0;
    /** 状态:1支付中 */
    public static final int STATUS_PAYING = 1;
    /** 状态:2成功 */
    public static final int STATUS_SUCCESS = 2;
    /** 状态:3失败 */
    public static final int STATUS_FAILED = 3;
    /** 状态:4退款 */
    public static final int STATUS_REFUNDED = 4;

    /** 支付单号 */
    private String paymentNo;

    /** 账单号 */
    private String billNo;

    /** 用户编号 */
    private String customerNo;

    /** 所属公司编码 */
    private String companyCode;

    /** 支付金额 */
    private BigDecimal payAmount;

    /** 方式:wechat微信 alipay支付宝 bank银行代扣 ic卡 counter柜台 */
    private String payChannel;

    /** 状态:0创建 1支付中 2成功 3失败 4退款 */
    private Integer payStatus;

    /** 第三方交易号 */
    private String tradeNo;

    /** 支付时间 */
    private LocalDateTime payTime;

    /** 平铺 by 列：无自动填充（spec §6，t_meter_read_record 同款） */
    private Long createBy;

    private Long updateBy;
}
```

- [ ] **Step 2: IcCard 实体**

```java
package org.openwater.payment.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * IC卡实体（业务列逐字平射旧 com.water.supply.entity.IcCard；基列五件套继承 MpBaseEntity）。
 * 资金一致性：余额原子更新+同事务流水（saveTrans），@RedisLock 防并发（D-P1）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_ic_card")
public class IcCard extends MpBaseEntity {

    /** 状态:0正常 */
    public static final int STATUS_NORMAL = 0;
    /** 状态:1挂失 */
    public static final int STATUS_LOST = 1;
    /** 状态:2注销 */
    public static final int STATUS_CANCELLED = 2;

    /** 卡号 */
    private String cardNo;

    /** 用户编号 */
    private String customerNo;

    /** 所属公司编码 */
    private String companyCode;

    /** 卡内余额 */
    private BigDecimal balance;

    /** 累计充值 */
    private BigDecimal totalRecharge;

    /** 状态:0正常 1挂失 2注销 */
    private Integer status;

    /** 最近充值时间 */
    private LocalDateTime lastRechargeTime;

    /** 平铺 by 列：无自动填充（spec §6，t_meter_read_record 同款） */
    private Long createBy;

    private Long updateBy;
}
```

- [ ] **Step 3: IcCardTrans 实体（无 by 列，D-P7）**

```java
package org.openwater.payment.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.math.BigDecimal;

/**
 * IC卡资金流水实体（业务列逐字平射旧 com.water.supply.entity.IcCardTrans；基列五件套继承 MpBaseEntity）。
 * D-P7：旧表无 update_time/create_by/update_by——补 update_time+version，不造 by 列。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_ic_card_trans")
public class IcCardTrans extends MpBaseEntity {

    /** 类型:recharge充值 */
    public static final String TYPE_RECHARGE = "recharge";
    /** 类型:consume扣费 */
    public static final String TYPE_CONSUME = "consume";

    /** 卡号 */
    private String cardNo;

    /** 类型:recharge充值 consume扣费 */
    private String transType;

    /** 交易金额 */
    private BigDecimal amount;

    /** 变动前余额 */
    private BigDecimal balanceBefore;

    /** 变动后余额 */
    private BigDecimal balanceAfter;

    /** 操作人 */
    private String operatorName;

    /** 备注 */
    private String remark;
}
```

- [ ] **Step 4: ReconcileRecord 实体**

```java
package org.openwater.payment.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 对账记录实体（业务列逐字平射旧 com.water.supply.entity.ReconcileRecord；基列五件套继承 MpBaseEntity）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_reconcile_record")
public class ReconcileRecord extends MpBaseEntity {

    /** 结果:0待对账 */
    public static final int STATUS_PENDING = 0;
    /** 结果:1一致 */
    public static final int STATUS_CONSISTENT = 1;
    /** 结果:2不一致 */
    public static final int STATUS_MISMATCH = 2;

    /** 对账批次号 */
    private String batchNo;

    /** 账单号 */
    private String billNo;

    /** 支付单号 */
    private String paymentNo;

    /** 用户编号 */
    private String customerNo;

    /** 所属公司编码 */
    private String companyCode;

    /** 应付金额 */
    private BigDecimal billAmount;

    /** 实付金额 */
    private BigDecimal paidAmount;

    /** 差额 */
    private BigDecimal diffAmount;

    /** 结果:0待对账 1一致 2不一致 */
    private Integer status;

    /** 对账时间 */
    private LocalDateTime reconcileTime;

    /** 差异说明 */
    private String remark;

    /** 平铺 by 列：无自动填充（spec §6，t_meter_read_record 同款） */
    private Long createBy;

    private Long updateBy;
}
```

- [ ] **Step 5: 四 Mapper（空接口款）**

```java
package org.openwater.payment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.payment.entity.PaymentOrder;

/** 支付单 Mapper（@MapperScan 全局注册，与 asset/metering/billing 同款空接口） */
public interface PaymentOrderMapper extends BaseMapper<PaymentOrder> {
}
```

```java
package org.openwater.payment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.payment.entity.IcCard;

/** IC卡 Mapper（@MapperScan 全局注册，同款空接口） */
public interface IcCardMapper extends BaseMapper<IcCard> {
}
```

```java
package org.openwater.payment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.payment.entity.IcCardTrans;

/** IC卡资金流水 Mapper（@MapperScan 全局注册，同款空接口） */
public interface IcCardTransMapper extends BaseMapper<IcCardTrans> {
}
```

```java
package org.openwater.payment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.payment.entity.ReconcileRecord;

/** 对账记录 Mapper（@MapperScan 全局注册，同款空接口） */
public interface ReconcileRecordMapper extends BaseMapper<ReconcileRecord> {
}
```

- [ ] **Step 6: IcCardTransExcelVO（9 列逐字）**

```java
package org.openwater.payment.excel;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.format.DateTimeFormat;
import com.alibaba.excel.annotation.format.NumberFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * IC卡流水 Excel 导出视图（旧源 9 列逐字）
 */
@Data
public class IcCardTransExcelVO {

    @ExcelProperty("流水号")
    private String transNo;

    @ExcelProperty("卡号")
    private String cardNo;

    @ExcelProperty("用户编号")
    private String customerNo;

    @ExcelProperty("用户名称")
    private String customerName;

    @ExcelProperty("交易类型")
    private String transTypeText;

    @ExcelProperty("交易金额(元)")
    @NumberFormat("#.00")
    private BigDecimal amount;

    @ExcelProperty("交易前余额(元)")
    @NumberFormat("#.00")
    private BigDecimal balanceBefore;

    @ExcelProperty("交易后余额(元)")
    @NumberFormat("#.00")
    private BigDecimal balanceAfter;

    @ExcelProperty("交易时间")
    @DateTimeFormat("yyyy-MM-dd HH:mm:ss")
    private LocalDateTime transTime;

    @ExcelProperty("备注")
    private String remark;
}
```

- [ ] **Step 7: 编译验证**

Run: `mvn -q "-pl" modules/module-payment -am compile` → 零输出，exit 0。

- [ ] **Step 8: 定点提交**

```bash
git add openwater-server/modules/module-payment/src/main/java/org/openwater/payment/entity/PaymentOrder.java openwater-server/modules/module-payment/src/main/java/org/openwater/payment/entity/IcCard.java openwater-server/modules/module-payment/src/main/java/org/openwater/payment/entity/IcCardTrans.java openwater-server/modules/module-payment/src/main/java/org/openwater/payment/entity/ReconcileRecord.java openwater-server/modules/module-payment/src/main/java/org/openwater/payment/mapper/PaymentOrderMapper.java openwater-server/modules/module-payment/src/main/java/org/openwater/payment/mapper/IcCardMapper.java openwater-server/modules/module-payment/src/main/java/org/openwater/payment/mapper/IcCardTransMapper.java openwater-server/modules/module-payment/src/main/java/org/openwater/payment/mapper/ReconcileRecordMapper.java openwater-server/modules/module-payment/src/main/java/org/openwater/payment/excel/IcCardTransExcelVO.java
git status --short   # 复核暂存区恰 9 文件
git commit -m "feat(step4): T2 支付/IC卡/流水/对账实体+Mapper+ExcelVO（MpBaseEntity 继承，D-P7 无 by 表不造列）"
```

---

### Task 3: V10 四表 DDL + V11 菜单种子

**Files:**
- Create: `openwater-server/server/src/main/resources/db/migration/V10__payment.sql`
- Create: `openwater-server/server/src/main/resources/db/migration/V11__payment_seed.sql`

- [ ] **Step 1: V10__payment.sql（spec §4 全文逐字）**

```sql
-- =============================================================
-- V10: 收费支付四表（module-payment）
-- 业务列逐字转录自 water-supply-platform/sql/init.sql L155~198（t_payment_order/t_ic_card）、
--   L201~225（t_reconcile_record）、upgrade-003-iccard-trans.sql（t_ic_card_trans）
-- 基列五件套归一（D-P7）：三表保留旧 create_by/update_by（平铺无自动填充）、t_ic_card_trans 旧无
--   update_time/by——补 update_time+version 不造 by；四表补 version INT 归一 MpBaseEntity 五件套
-- id 策略：DDL 声明 AUTO_INCREMENT，实体 ASSIGN_ID 显式雪花携 id（自增休眠，V4 同款声明）
-- uk_payment_no/uk_card_no 旧名逐字保留；普通索引按规约前缀化 idx_pay_/idx_ic_/idx_ict_/idx_rc_
-- 本文件只写，由 Flyway 启动 apply
-- =============================================================

DROP TABLE IF EXISTS `t_payment_order`;
CREATE TABLE `t_payment_order` (
    `id`            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    `payment_no`    VARCHAR(64)   NOT NULL COMMENT '支付单号',
    `bill_no`       VARCHAR(64)   DEFAULT NULL COMMENT '账单号',
    `customer_no`   VARCHAR(64)   NOT NULL COMMENT '用户编号',
    `company_code`  VARCHAR(64)   NOT NULL COMMENT '所属公司编码',
    `pay_amount`    DECIMAL(12,2) NOT NULL COMMENT '支付金额',
    `pay_channel`   VARCHAR(16)   DEFAULT NULL COMMENT '方式:wechat微信 alipay支付宝 bank银行代扣 ic卡 counter柜台',
    `pay_status`    TINYINT       DEFAULT 0 COMMENT '状态:0创建 1支付中 2成功 3失败 4退款',
    `trade_no`      VARCHAR(64)   DEFAULT NULL COMMENT '第三方交易号',
    `pay_time`      DATETIME      DEFAULT NULL COMMENT '支付时间',
    -- 统一基列
    `create_time`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `create_by`     BIGINT        DEFAULT NULL,
    `update_by`     BIGINT        DEFAULT NULL,
    `deleted`       TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`       INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_payment_no` (`payment_no`),
    KEY `idx_pay_bill_no` (`bill_no`),
    KEY `idx_pay_customer_no` (`customer_no`),
    KEY `idx_pay_company_code` (`company_code`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='支付单';

DROP TABLE IF EXISTS `t_ic_card`;
CREATE TABLE `t_ic_card` (
    `id`                 BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    `card_no`            VARCHAR(64)   NOT NULL COMMENT '卡号',
    `customer_no`        VARCHAR(64)   NOT NULL COMMENT '用户编号',
    `company_code`       VARCHAR(64)   NOT NULL COMMENT '所属公司编码',
    `balance`            DECIMAL(12,2) DEFAULT 0 COMMENT '卡内余额',
    `total_recharge`     DECIMAL(12,2) DEFAULT 0 COMMENT '累计充值',
    `status`             TINYINT       DEFAULT 0 COMMENT '状态:0正常 1挂失 2注销',
    `last_recharge_time` DATETIME      DEFAULT NULL COMMENT '最近充值时间',
    -- 统一基列
    `create_time`        DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`        DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `create_by`          BIGINT        DEFAULT NULL,
    `update_by`          BIGINT        DEFAULT NULL,
    `deleted`            TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`            INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_card_no` (`card_no`),
    KEY `idx_ic_customer_no` (`customer_no`),
    KEY `idx_ic_company_code` (`company_code`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='IC卡';

DROP TABLE IF EXISTS `t_ic_card_trans`;
CREATE TABLE `t_ic_card_trans` (
    `id`             BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    `card_no`        VARCHAR(64)   NOT NULL COMMENT '卡号',
    `trans_type`     VARCHAR(16)   NOT NULL COMMENT '类型:recharge充值 consume扣费',
    `amount`         DECIMAL(12,2) NOT NULL COMMENT '交易金额',
    `balance_before` DECIMAL(12,2) NOT NULL COMMENT '变动前余额',
    `balance_after`  DECIMAL(12,2) NOT NULL COMMENT '变动后余额',
    `operator_name`  VARCHAR(64)   DEFAULT NULL COMMENT '操作人',
    `remark`         VARCHAR(255)  DEFAULT NULL COMMENT '备注',
    -- 统一基列（D-P7：旧无 update_time/by——补 update_time+version，不造 by 列）
    `create_time`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`    DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `deleted`        TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`        INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    KEY `idx_ict_card_no` (`card_no`),
    KEY `idx_ict_create_time` (`create_time`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='IC卡资金流水';

DROP TABLE IF EXISTS `t_reconcile_record`;
CREATE TABLE `t_reconcile_record` (
    `id`             BIGINT        NOT NULL COMMENT '主键',
    `batch_no`       VARCHAR(64)   DEFAULT NULL COMMENT '对账批次号',
    `bill_no`        VARCHAR(64)   DEFAULT NULL COMMENT '账单号',
    `payment_no`     VARCHAR(64)   DEFAULT NULL COMMENT '支付单号',
    `customer_no`    VARCHAR(64)   NOT NULL COMMENT '用户编号',
    `company_code`   VARCHAR(64)   NOT NULL COMMENT '所属公司编码',
    `bill_amount`    DECIMAL(12,2) DEFAULT 0 COMMENT '应付金额',
    `paid_amount`    DECIMAL(12,2) DEFAULT 0 COMMENT '实付金额',
    `diff_amount`    DECIMAL(12,2) DEFAULT 0 COMMENT '差额',
    `status`         TINYINT       DEFAULT 0 COMMENT '结果:0待对账 1一致 2不一致',
    `reconcile_time` DATETIME      DEFAULT NULL COMMENT '对账时间',
    `remark`         VARCHAR(512)  DEFAULT NULL COMMENT '差异说明',
    -- 统一基列
    `create_time`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`    DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `create_by`      BIGINT        DEFAULT NULL,
    `update_by`      BIGINT        DEFAULT NULL,
    `deleted`        TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`        INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    KEY `idx_rc_batch_no` (`batch_no`),
    KEY `idx_rc_customer_no` (`customer_no`),
    KEY `idx_rc_company_code` (`company_code`),
    KEY `idx_rc_status` (`status`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='对账记录';
```

- [ ] **Step 2: V11__payment_seed.sql（菜单 17 行+role_menu 17 对，列序照 V5/V7/V9）**

```sql
-- =============================================================
-- V11: 收费支付模块种子（module-payment）
-- 菜单 17 行（48xx 段，列序照 V5/V7/V9）：4800 DIR 收费支付 + 4810 支付管理(4 BUTTON)
--   + 4820 IC卡管理(7 BUTTON) + 4830 对账管理(2 BUTTON)；13 权限码=spec §5 矩阵
-- role_menu：admin 2001 全授 17 对；operator 2002 零授（403 负检查样本）
-- 本文件只写，由 Flyway 启动 apply
-- =============================================================
INSERT INTO t_sys_menu (id,parent_id,name,path,component,icon,sort,menu_type,perm) VALUES
 (4800, 0, '收费支付', '/payment', NULL, 'wallet', 50, 1, NULL),
 (4810, 4800, '支付管理', '/payment/pay', 'payment/pay/index', 'credit-card', 1, 2, NULL),
 (4811, 4810, '创建支付单', NULL, NULL, NULL, 1, 3, 'payment:pay:create'),
 (4812, 4810, '支付成功回调', NULL, NULL, NULL, 2, 3, 'payment:pay:success'),
 (4813, 4810, '退款', NULL, NULL, NULL, 3, 3, 'payment:pay:refund'),
 (4814, 4810, '支付单查询', NULL, NULL, NULL, 4, 3, 'payment:pay:query'),
 (4820, 4800, 'IC卡管理', '/payment/iccard', 'payment/iccard/index', 'bank-card', 2, 2, NULL),
 (4821, 4820, '开卡', NULL, NULL, NULL, 1, 3, 'iccard:card:open'),
 (4822, 4820, '充值', NULL, NULL, NULL, 2, 3, 'iccard:card:recharge'),
 (4823, 4820, '扣费', NULL, NULL, NULL, 3, 3, 'iccard:card:consume'),
 (4824, 4820, '挂失', NULL, NULL, NULL, 4, 3, 'iccard:card:loss'),
 (4825, 4820, '卡片查询', NULL, NULL, NULL, 5, 3, 'iccard:card:query'),
 (4826, 4820, '流水查询', NULL, NULL, NULL, 6, 3, 'iccard:trans:query'),
 (4827, 4820, '流水导出', NULL, NULL, NULL, 7, 3, 'iccard:trans:export'),
 (4830, 4800, '对账管理', '/payment/reconcile', 'payment/reconcile/index', 'finished', 3, 2, NULL),
 (4831, 4830, '执行对账', NULL, NULL, NULL, 1, 3, 'reconcile:run:execute'),
 (4832, 4830, '对账查询', NULL, NULL, NULL, 2, 3, 'reconcile:record:query');

INSERT INTO t_sys_role_menu (role_id, menu_id) VALUES
 (2001, 4800), (2001, 4810), (2001, 4811), (2001, 4812), (2001, 4813),
 (2001, 4814), (2001, 4820), (2001, 4821), (2001, 4822), (2001, 4823),
 (2001, 4824), (2001, 4825), (2001, 4826), (2001, 4827), (2001, 4830),
 (2001, 4831), (2001, 4832);
```

- [ ] **Step 3: 定点提交（纯静态落盘，连库归 Gate）**

```bash
git add openwater-server/server/src/main/resources/db/migration/V10__payment.sql openwater-server/server/src/main/resources/db/migration/V11__payment_seed.sql
git status --short   # 复核暂存区恰 2 文件
git commit -m "feat(step4): T3 V10 四表 DDL + V11 菜单种子（回调幂等/流水一致性 DDL 支撑）"
```

---

### Task 4: TDD PaymentService（回调幂等/退款回滚红线）

**Files:**
- Test: `openwater-server/modules/module-payment/src/test/java/org/openwater/payment/service/impl/PaymentServiceImplTest.java`
- Create: `openwater-server/modules/module-payment/src/main/java/org/openwater/payment/service/PaymentService.java`
- Create: `openwater-server/modules/module-payment/src/main/java/org/openwater/payment/service/impl/PaymentServiceImpl.java`

- [ ] **Step 1: 写失败测试（旧 7 测逐字带入+D-P2 适配+新 5 红线测）**

```java
package org.openwater.payment.service.impl;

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
import org.openwater.billing.service.BillingService;
import org.openwater.common.exception.BusinessException;
import org.openwater.payment.entity.PaymentOrder;
import org.openwater.payment.mapper.PaymentOrderMapper;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 支付服务单测：旧 7 测逐字带入（D-P2 适配：BillingClient→BillingService）+
 * 红线新测（R-P1 抢占/回查双路径、R-P2 退款抢占+联动）。
 * 陷阱预防（spec §9）：lambdaQuery 需 entityClass 反射注入+TableInfo 列缓存。
 */
@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    @Mock BillingService billingService;
    @Mock PaymentOrderMapper mapper;
    @InjectMocks PaymentServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), PaymentOrder.class);
    }

    @BeforeEach
    void setUp() {
        // 陷阱预防（spec §9「按实际陷阱现场选用并留预防案」）：MP 3.5.7 ServiceImpl.getEntityClass()
        // 懒解析需从 baseMapper 解包真 MybatisMapperProxy，Mockito 纯 mock 必抛 MybatisPlusException；
        // lambdaQuery（paySuccess/refund）首行即触发，直注 entityClass 绕开（billing T4 同款先例）。
        ReflectionTestUtils.setField(service, "entityClass", PaymentOrder.class);
    }

    @Test
    void paySuccessIdempotentWhenAlreadyPaid() {
        PaymentOrder paid = new PaymentOrder();
        paid.setPaymentNo("P-1");
        paid.setPayStatus(2);
        paid.setTradeNo("T-1");
        paid.setBillNo("B-1");
        when(mapper.selectOne(any())).thenReturn(paid);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        PaymentOrder result = service.paySuccess("P-1", "T-1");

        assertSame(paid, result);
        verify(billingService, never()).settleBill(any(), any());
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void paySuccessRejectsRefundedOrderAndDoesNotReconcileBill() {
        PaymentOrder refunded = new PaymentOrder();
        refunded.setPaymentNo("P-refunded");
        refunded.setPayStatus(4);
        refunded.setPayAmount(BigDecimal.valueOf(100));
        refunded.setBillNo("B-1");
        when(mapper.selectOne(any())).thenReturn(refunded);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class, () -> service.paySuccess("P-refunded", "T-late"));
        verify(billingService, never()).settleBill(any(), any());
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void paySuccessRejectsFailedOrderAndDoesNotReconcileBill() {
        PaymentOrder failed = new PaymentOrder();
        failed.setPaymentNo("P-failed");
        failed.setPayStatus(3);
        failed.setPayAmount(BigDecimal.valueOf(100));
        failed.setBillNo("B-1");
        when(mapper.selectOne(any())).thenReturn(failed);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class, () -> service.paySuccess("P-failed", "T-late"));
        verify(billingService, never()).settleBill(any(), any());
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void paySuccessRejectsBlankTradeNo() {
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class, () -> service.paySuccess("P-1", " "));
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void paySuccessRejectsTradeNoAlreadyBoundToAnotherOrder() {
        PaymentOrder pending = new PaymentOrder();
        pending.setPaymentNo("P-1");
        pending.setPayStatus(0);
        pending.setPayAmount(BigDecimal.valueOf(100));
        PaymentOrder other = new PaymentOrder();
        other.setPaymentNo("P-2");
        other.setPayStatus(2);
        other.setTradeNo("T-1");
        when(mapper.selectOne(any())).thenReturn(pending, other);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class, () -> service.paySuccess("P-1", "T-1"));
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void refundRejectsAmountExceedingPayAmount() {
        PaymentOrder paid = new PaymentOrder();
        paid.setPaymentNo("P-1");
        paid.setPayStatus(2);
        paid.setPayAmount(BigDecimal.valueOf(100));
        when(mapper.selectOne(any())).thenReturn(paid);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class, () -> service.refund("P-1", BigDecimal.valueOf(150)));
        verify(billingService, never()).rollbackBill(any(), any());
    }

    @Test
    void refundIdempotentWhenAlreadyRefunded() {
        PaymentOrder refunded = new PaymentOrder();
        refunded.setPaymentNo("P-1");
        refunded.setPayStatus(4);
        refunded.setPayAmount(BigDecimal.valueOf(100));
        when(mapper.selectOne(any())).thenReturn(refunded);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        PaymentOrder result = service.refund("P-1", BigDecimal.valueOf(100));

        assertSame(refunded, result);
        verify(billingService, never()).rollbackBill(any(), any());
        verify(mapper, never()).update(any(), any());
    }

    // ==================== 红线新测（spec §8：R-P1 抢占/回查、R-P2 退款联动） ====================

    @Test
    void paySuccessClaimsAtomicallyAndSettlesBill() {
        PaymentOrder pending = new PaymentOrder();
        pending.setPaymentNo("P-1");
        pending.setPayStatus(0);
        pending.setPayAmount(BigDecimal.valueOf(100));
        pending.setBillNo("B-1");
        PaymentOrder claimed = new PaymentOrder();
        claimed.setPaymentNo("P-1");
        claimed.setPayStatus(2);
        claimed.setTradeNo("T-1");
        claimed.setPayAmount(BigDecimal.valueOf(100));
        // selectOne 序列：初查 pending / tradeNo 绑定查 null / 抢占后回查 claimed
        when(mapper.selectOne(any())).thenReturn(pending, null, claimed);
        when(mapper.update(any(), any())).thenReturn(1);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        PaymentOrder result = service.paySuccess("P-1", "T-1");

        assertEquals(2, result.getPayStatus());
        verify(billingService).settleBill(eq("B-1"), eq(BigDecimal.valueOf(100)));
    }

    @Test
    void paySuccessClaimRaceReturnsRequeriedSuccess() {
        PaymentOrder pending = new PaymentOrder();
        pending.setPaymentNo("P-1");
        pending.setPayStatus(0);
        pending.setPayAmount(BigDecimal.valueOf(100));
        pending.setBillNo("B-1");
        PaymentOrder other = new PaymentOrder();
        other.setPaymentNo("P-1");
        other.setPayStatus(2);
        other.setTradeNo("T-1");
        // selectOne 序列：初查 pending / 绑定查 null / 抢占失败后回查=他人已成功同交易号 → 幂等兜底
        when(mapper.selectOne(any())).thenReturn(pending, null, other);
        when(mapper.update(any(), any())).thenReturn(0);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        PaymentOrder result = service.paySuccess("P-1", "T-1");

        assertSame(other, result);
        verify(billingService, never()).settleBill(any(), any());
    }

    @Test
    void paySuccessClaimRaceConflictingStateThrows() {
        PaymentOrder pending = new PaymentOrder();
        pending.setPaymentNo("P-1");
        pending.setPayStatus(0);
        pending.setPayAmount(BigDecimal.valueOf(100));
        PaymentOrder conflicting = new PaymentOrder();
        conflicting.setPaymentNo("P-1");
        conflicting.setPayStatus(2);
        conflicting.setTradeNo("T-OTHER");
        when(mapper.selectOne(any())).thenReturn(pending, null, conflicting);
        when(mapper.update(any(), any())).thenReturn(0);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class, () -> service.paySuccess("P-1", "T-1"));
        verify(billingService, never()).settleBill(any(), any());
    }

    @Test
    void refundClaimsAtomicallyAndRollsBackBill() {
        PaymentOrder paid = new PaymentOrder();
        paid.setPaymentNo("P-1");
        paid.setPayStatus(2);
        paid.setPayAmount(BigDecimal.valueOf(100));
        paid.setBillNo("B-1");
        PaymentOrder refunded = new PaymentOrder();
        refunded.setPaymentNo("P-1");
        refunded.setPayStatus(4);
        refunded.setPayAmount(BigDecimal.valueOf(100));
        // selectOne 序列：初查 paid / 终态回查 refunded
        when(mapper.selectOne(any())).thenReturn(paid, refunded);
        when(mapper.update(any(), any())).thenReturn(1);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        PaymentOrder result = service.refund("P-1", BigDecimal.valueOf(50));

        assertEquals(4, result.getPayStatus());
        verify(billingService).rollbackBill(eq("B-1"), eq(BigDecimal.valueOf(50)));
    }

    @Test
    void refundRejectsNonPositiveAmount() {
        PaymentOrder paid = new PaymentOrder();
        paid.setPaymentNo("P-1");
        paid.setPayStatus(2);
        paid.setPayAmount(BigDecimal.valueOf(100));
        when(mapper.selectOne(any())).thenReturn(paid);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class, () -> service.refund("P-1", BigDecimal.ZERO));
        verify(billingService, never()).rollbackBill(any(), any());
    }
}
```

- [ ] **Step 2: 跑红**

Run: `mvn -q "-pl" modules/module-payment "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test -Dtest=PaymentServiceImplTest`
Expected: BUILD FAILURE，`找不到符号: 类 PaymentServiceImpl`（Compilation error）。

- [ ] **Step 3: 写接口+实现（旧源逐字 port + D-P2/D-P7 适配）**

接口 `PaymentService.java`：

```java
package org.openwater.payment.service;

import com.baomidou.mybatisplus.extension.service.IService;
import org.openwater.payment.entity.PaymentOrder;

import java.math.BigDecimal;

/**
 * 支付服务
 */
public interface PaymentService extends IService<PaymentOrder> {

    /**
     * 创建支付单（单号幂等：有 paymentNo 重放返回，无则生成）
     */
    PaymentOrder createPayment(PaymentOrder order);

    /**
     * 支付成功回调（更新状态、联动账单核销）——幂等：同交易号重放直接返回
     */
    PaymentOrder paySuccess(String paymentNo, String tradeNo);

    /**
     * 退款（更新状态、联动账单回滚）——幂等：已退款单直接返回
     */
    PaymentOrder refund(String paymentNo, BigDecimal amount);
}
```

实现 `PaymentServiceImpl.java`（旧源 L1~178 逐字 port，仅三处备案适配：①BillingClient→BillingService ②checkBilling Supplier<Result<?>>→Runnable ③paySuccess javadoc 删 Kafka stale——接口已改；字面量 0/2/4 保留旧款不改常量引用以保逐字）：

```java
package org.openwater.payment.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.openwater.billing.service.BillingService;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.payment.entity.PaymentOrder;
import org.openwater.payment.mapper.PaymentOrderMapper;
import org.openwater.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 支付服务实现（旧源逐字 port；D-P2：Feign BillingClient→BillingService 服务层直调）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentServiceImpl extends ServiceImpl<PaymentOrderMapper, PaymentOrder>
        implements PaymentService {

    private static final AtomicLong PAY_SEQ = new AtomicLong(System.currentTimeMillis() % 100000);

    private final BillingService billingService;

    private static String nextPaymentNo() {
        // 追加 4 位随机段，降低多实例部署时进程内序列重复造成单号冲突的概率（数据库唯一约束最终兜底）
        return "PAY-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) +
                String.format("%04d", (long) (PAY_SEQ.incrementAndGet() % 10000)) +
                String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PaymentOrder createPayment(PaymentOrder order) {
        if (order.getPayAmount() == null || order.getPayAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "支付金额必须大于0");
        }
        if (StringUtils.hasText(order.getPaymentNo())) {
            PaymentOrder existed = this.lambdaQuery()
                    .eq(PaymentOrder::getPaymentNo, order.getPaymentNo())
                    .one();
            if (existed != null) {
                return existed;
            }
        } else {
            order.setPaymentNo(nextPaymentNo());
        }
        order.setPayStatus(0);
        this.save(order);
        return order;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PaymentOrder paySuccess(String paymentNo, String tradeNo) {
        if (!StringUtils.hasText(tradeNo)) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "第三方交易号不能为空");
        }
        PaymentOrder order = this.lambdaQuery().eq(PaymentOrder::getPaymentNo, paymentNo).one();
        if (order == null) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "支付单不存在：" + paymentNo);
        }
        if (order.getPayStatus() != null && order.getPayStatus() == 2) {
            // 幂等：同一支付单的同一交易号重复回调直接返回，防止账单重复核销
            if (tradeNo.equals(order.getTradeNo())) {
                return order;
            }
            // 已成功但交易号不一致，视为异常重复/串单回调，拒绝处理
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "支付单已成功且交易号不一致：" + paymentNo);
        }
        if (order.getPayStatus() != null && order.getPayStatus() != 0 && order.getPayStatus() != 1) {
            // 3=失败、4=已退款等终态不得复活为成功
            throw new BusinessException(ResultCode.PAYMENT_FAILED,
                    "支付单当前状态不可置为成功：" + paymentNo + "，status=" + order.getPayStatus());
        }
        // 交易号唯一绑定：同一第三方交易号不能落到不同的支付单
        PaymentOrder bound = this.lambdaQuery()
                .eq(PaymentOrder::getTradeNo, tradeNo)
                .ne(PaymentOrder::getPaymentNo, paymentNo)
                .one();
        if (bound != null) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "交易号已被其他支付单占用：" + tradeNo);
        }
        // 原子抢占状态：并发回调仅一个请求能进入账单核销
        int claimed = baseMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<PaymentOrder>()
                        .eq("payment_no", paymentNo)
                        .in("pay_status", 0, 1)
                        .set("pay_status", 2)
                        .set("trade_no", tradeNo)
                        .set("pay_time", LocalDateTime.now()));
        if (claimed == 0) {
            PaymentOrder current = this.lambdaQuery().eq(PaymentOrder::getPaymentNo, paymentNo).one();
            if (current != null && current.getPayStatus() != null && current.getPayStatus() == 2
                    && tradeNo.equals(current.getTradeNo())) {
                return current;
            }
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "支付单状态已变化，请刷新后重试：" + paymentNo);
        }
        if (order.getBillNo() != null && !order.getBillNo().isBlank()) {
            BigDecimal paidAmount = order.getPayAmount() == null ? BigDecimal.ZERO : order.getPayAmount();
            // TODO 远端核销成功后若本地事务提交失败，会出现远端已核销/本地未记录的分叉；
            //  彻底解决需引入本地消息表或 TCC，当前以"远端失败即整体回滚+回调可重试"为补偿策略
            checkBilling("账单核销失败",
                    () -> billingService.settleBill(order.getBillNo(), paidAmount));
        }
        log.info("支付成功: paymentNo={}, tradeNo={}", paymentNo, tradeNo);
        return this.lambdaQuery().eq(PaymentOrder::getPaymentNo, paymentNo).one();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PaymentOrder refund(String paymentNo, BigDecimal amount) {
        PaymentOrder order = this.lambdaQuery().eq(PaymentOrder::getPaymentNo, paymentNo).one();
        if (order == null) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "支付单不存在：" + paymentNo);
        }
        // 幂等：已退款单直接返回
        if (order.getPayStatus() != null && order.getPayStatus() == 4) {
            return order;
        }
        if (order.getPayStatus() == null || order.getPayStatus() != 2) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "仅已成功支付的单据可退款");
        }
        BigDecimal payAmount = order.getPayAmount() == null ? BigDecimal.ZERO : order.getPayAmount();
        BigDecimal refundAmount = amount == null ? payAmount : amount;
        if (refundAmount.compareTo(BigDecimal.ZERO) <= 0 || refundAmount.compareTo(payAmount) > 0) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "退款金额非法：必须大于0且不超过支付金额");
        }
        // 原子抢占状态：仅已支付(2)可转已退款(4)，防并发重复退款
        int claimed = baseMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<PaymentOrder>()
                        .eq("payment_no", paymentNo)
                        .eq("pay_status", 2)
                        .set("pay_status", 4));
        if (claimed == 0) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "支付单状态已变化，请刷新后重试");
        }
        if (order.getBillNo() != null && !order.getBillNo().isBlank()) {
            checkBilling("账单回滚失败",
                    () -> billingService.rollbackBill(order.getBillNo(), refundAmount));
        }
        log.info("退款处理: paymentNo={}, amount={}", paymentNo, refundAmount);
        return this.lambdaQuery().eq(PaymentOrder::getPaymentNo, paymentNo).one();
    }

    /**
     * 联动账单服务：服务层失败即抛异常触发事务回滚。
     * D-P2 适配备案：旧 Feign Supplier<Result<?>>+code 检查改为直调——billingService 失败时抛
     * BusinessException（含其 message），rethrow 即保语义；其他异常 wrap PAYMENT_FAILED。
     */
    private void checkBilling(String failPrefix, Runnable call) {
        try {
            call.run();
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, failPrefix + "：" + e.getMessage());
        }
    }
}
```

- [ ] **Step 4: 跑绿+回归**

Run: `mvn -q "-pl" modules/module-payment "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test`
Expected: EXIT=0；`PaymentServiceImplTest Tests run: 12, Failures: 0, Errors: 0`；上游零回归（billing 20/metering 30/asset 25/system 28/common 33/web 9/security 20/cache 7/data 3）。
若桩路由不符（如 selectOne/update 序列桩与 MP 实际调用错位）：按纪律 5 改桩+备案注释，产品码不动。

- [ ] **Step 5: 定点提交**

```bash
git add openwater-server/modules/module-payment/src/main/java/org/openwater/payment/service/PaymentService.java openwater-server/modules/module-payment/src/main/java/org/openwater/payment/service/impl/PaymentServiceImpl.java openwater-server/modules/module-payment/src/test/java/org/openwater/payment/service/impl/PaymentServiceImplTest.java
git status --short   # 复核暂存区恰 3 文件
git commit -m "feat(step4): T4 Payment service 回调幂等/原子抢占/退款回滚联动（12 测试）"
```

---

### Task 5: TDD IcCardService（流水余额一致性红线）

**Files:**
- Test: `openwater-server/modules/module-payment/src/test/java/org/openwater/payment/service/impl/IcCardServiceImplTest.java`
- Create: `openwater-server/modules/module-payment/src/main/java/org/openwater/payment/service/IcCardService.java`
- Create: `openwater-server/modules/module-payment/src/main/java/org/openwater/payment/service/impl/IcCardServiceImpl.java`

- [ ] **Step 1: 写失败测试（旧 2 测逐字带入−HttpServletRequest + 新 5 红线测）**

```java
package org.openwater.payment.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.common.exception.BusinessException;
import org.openwater.payment.entity.IcCard;
import org.openwater.payment.entity.IcCardTrans;
import org.openwater.payment.mapper.IcCardMapper;
import org.openwater.payment.mapper.IcCardTransMapper;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * IC卡服务单测：旧 2 测逐字带入（D-P4 适配：HttpServletRequest mock 删除）+
 * 红线新测（R-P3 原子余额+同事务流水 before/after 链）。
 * 陷阱预防（spec §9）：lambdaQuery 需 entityClass 反射注入+TableInfo 列缓存。
 * @RedisLock 在纯单测不生效（无切面），锁语义由 Gate 冒烟+Redisson 真库承担。
 */
@ExtendWith(MockitoExtension.class)
class IcCardServiceImplTest {

    @Mock IcCardMapper mapper;
    @Mock IcCardTransMapper transMapper;
    @InjectMocks IcCardServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), IcCard.class);
    }

    @BeforeEach
    void setUp() {
        // 陷阱预防（spec §9）：MP 3.5.7 entityClass 懒解析直注（openCard 查重/getByCardNo/listTransForExport 走 lambdaQuery）
        ReflectionTestUtils.setField(service, "entityClass", IcCard.class);
    }

    @Test
    void consumeRejectsLostCardBeforeChangingBalance() {
        IcCard lost = card();
        lost.setStatus(1);
        when(mapper.selectOne(any())).thenReturn(lost);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class,
                () -> service.consume("CARD-1", BigDecimal.TEN));
        verify(mapper, never()).update(isNull(), any());
        verify(transMapper, never()).insert(any());
    }

    @Test
    void rechargeRejectsLostCardBeforeChangingBalance() {
        IcCard lost = card();
        lost.setStatus(1);
        when(mapper.selectOne(any())).thenReturn(lost);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class,
                () -> service.recharge("CARD-1", BigDecimal.TEN));
        verify(mapper, never()).update(isNull(), any());
        verify(transMapper, never()).insert(any());
    }

    // ==================== 红线新测（spec §8：R-P3 流水余额一致性） ====================

    @Test
    void rechargeAccumulatesAtomicallyAndWritesTrans() {
        IcCard tradeable = card();
        IcCard after = card();
        after.setBalance(BigDecimal.valueOf(110));
        after.setTotalRecharge(BigDecimal.valueOf(110));
        // selectOne 序列：ensureTradeable 查 / 充值后回查
        when(mapper.selectOne(any())).thenReturn(tradeable, after);
        when(mapper.update(isNull(), any())).thenReturn(1);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        IcCard result = service.recharge("CARD-1", BigDecimal.TEN);

        assertEquals(0, BigDecimal.valueOf(110).compareTo(result.getBalance()));
        ArgumentCaptor<IcCardTrans> captor = ArgumentCaptor.forClass(IcCardTrans.class);
        verify(transMapper).insert(captor.capture());
        IcCardTrans trans = captor.getValue();
        assertEquals("recharge", trans.getTransType());
        assertEquals(0, BigDecimal.TEN.compareTo(trans.getAmount()));
        assertEquals(0, BigDecimal.valueOf(100).compareTo(trans.getBalanceBefore()));
        assertEquals(0, BigDecimal.valueOf(110).compareTo(trans.getBalanceAfter()));
        assertEquals("IC卡充值", trans.getRemark());
        assertEquals("系统", trans.getOperatorName());
    }

    @Test
    void consumeDeductsConditionallyAndWritesTrans() {
        IcCard tradeable = card();
        IcCard after = card();
        after.setBalance(BigDecimal.valueOf(90));
        when(mapper.selectOne(any())).thenReturn(tradeable, after);
        when(mapper.update(isNull(), any())).thenReturn(1);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        IcCard result = service.consume("CARD-1", BigDecimal.TEN);

        assertEquals(0, BigDecimal.valueOf(90).compareTo(result.getBalance()));
        ArgumentCaptor<IcCardTrans> captor = ArgumentCaptor.forClass(IcCardTrans.class);
        verify(transMapper).insert(captor.capture());
        IcCardTrans trans = captor.getValue();
        assertEquals("consume", trans.getTransType());
        assertEquals(0, BigDecimal.valueOf(100).compareTo(trans.getBalanceBefore()));
        assertEquals(0, BigDecimal.valueOf(90).compareTo(trans.getBalanceAfter()));
        assertEquals("IC卡扣费", trans.getRemark());
    }

    @Test
    void consumeRejectsInsufficientBalance() {
        IcCard tradeable = card();
        when(mapper.selectOne(any())).thenReturn(tradeable);
        when(mapper.update(isNull(), any())).thenReturn(0);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        assertThrows(BusinessException.class,
                () -> service.consume("CARD-1", BigDecimal.TEN));
        verify(transMapper, never()).insert(any());
    }

    @Test
    void openCardRejectsDuplicateCardNo() {
        when(mapper.selectCount(any())).thenReturn(1L);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        IcCard dup = card();
        assertThrows(BusinessException.class, () -> service.openCard(dup));
        verify(mapper, never()).insert(any());
    }

    @Test
    void reportLossMarksCardLost() {
        IcCard tradeable = card();
        when(mapper.selectOne(any())).thenReturn(tradeable);
        when(mapper.updateById(any(IcCard.class))).thenReturn(1);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);

        IcCard result = service.reportLoss("CARD-1");

        assertEquals(1, result.getStatus());
        verify(transMapper, never()).insert(any());
    }

    private IcCard card() {
        IcCard card = new IcCard();
        card.setCardNo("CARD-1");
        card.setStatus(0);
        card.setBalance(BigDecimal.valueOf(100));
        card.setTotalRecharge(BigDecimal.valueOf(100));
        card.setDeleted(0);
        return card;
    }
}
```

- [ ] **Step 2: 跑红**

Run: `mvn -q "-pl" modules/module-payment "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test -Dtest=IcCardServiceImplTest`
Expected: BUILD FAILURE，`找不到符号: 类 IcCardServiceImpl`。

- [ ] **Step 3: 写接口+实现（旧源逐字 port + D-P1/D-P4 适配）**

接口 `IcCardService.java`：

```java
package org.openwater.payment.service;

import com.baomidou.mybatisplus.extension.service.IService;
import org.openwater.payment.entity.IcCard;
import org.openwater.payment.excel.IcCardTransExcelVO;

import java.math.BigDecimal;
import java.util.List;

/**
 * IC卡服务
 */
public interface IcCardService extends IService<IcCard> {

    /**
     * 开卡（卡号查重）
     */
    IcCard openCard(IcCard card);

    /**
     * 充值（原子累加+同事务流水）
     */
    IcCard recharge(String cardNo, BigDecimal amount);

    /**
     * 扣费（条件原子扣减+同事务流水）
     */
    IcCard consume(String cardNo, BigDecimal amount);

    /**
     * 挂失
     */
    IcCard reportLoss(String cardNo);

    /**
     * 导出流水（IN 批量取卡防 N+1）
     */
    List<IcCardTransExcelVO> listTransForExport();
}
```

实现 `IcCardServiceImpl.java`（旧源 L1~204 逐字 port，两处备案适配：①D-P1 @RedisLock 逐字沿用 ②D-P4 currentOperator 改 SecurityContext；字面量 "recharge"/"consume"/0/1 保留旧款）：

```java
package org.openwater.payment.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.openwater.cache.lock.RedisLock;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.payment.entity.IcCard;
import org.openwater.payment.entity.IcCardTrans;
import org.openwater.payment.excel.IcCardTransExcelVO;
import org.openwater.payment.mapper.IcCardMapper;
import org.openwater.payment.mapper.IcCardTransMapper;
import org.openwater.payment.service.IcCardService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * IC卡服务实现（旧源逐字 port；D-P1 RedisLock 沿用；D-P4 currentOperator 改 SecurityContext）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IcCardServiceImpl extends ServiceImpl<IcCardMapper, IcCard> implements IcCardService {

    private final IcCardTransMapper icCardTransMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    @RedisLock(key = "#card.cardNo", prefix = "iccard:open", leaseTime = -1)
    public IcCard openCard(IcCard card) {
        if (card == null || card.getCardNo() == null) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "卡片信息不完整");
        }
        if (card.getBalance() == null) card.setBalance(BigDecimal.ZERO);
        if (card.getTotalRecharge() == null) card.setTotalRecharge(BigDecimal.ZERO);
        long exists = this.lambdaQuery().eq(IcCard::getCardNo, card.getCardNo()).count();
        if (exists > 0) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "卡号已存在：" + card.getCardNo());
        }
        card.setBalance(BigDecimal.ZERO);
        card.setTotalRecharge(BigDecimal.ZERO);
        card.setStatus(0);
        this.save(card);
        return card;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @RedisLock(key = "#cardNo", prefix = "iccard:trade", leaseTime = -1)
    public IcCard recharge(String cardNo, BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "充值金额必须大于0");
        }
        ensureTradeable(getByCardNo(cardNo));
        // 原子累加余额，避免 read-modify-write 在锁意外失效时丢失更新
        int rows = baseMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<IcCard>()
                        .eq("card_no", cardNo).eq("deleted", 0).eq("status", 0)
                        .setSql("balance = IFNULL(balance, 0) + {0}", amount)
                        .setSql("total_recharge = IFNULL(total_recharge, 0) + {0}", amount)
                        .set("last_recharge_time", LocalDateTime.now()));
        if (rows == 0) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "卡片不存在：" + cardNo);
        }
        IcCard card = getByCardNo(cardNo);
        BigDecimal after = card.getBalance() == null ? BigDecimal.ZERO : card.getBalance();
        // 资金流水与余额同事务强一致：流水写失败必须整体回滚，否则对账永远不平
        saveTrans(card, "recharge", amount, after.subtract(amount), after, "IC卡充值");
        log.info("IC卡充值成功: cardNo={}, amount={}", cardNo, amount);
        return card;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @RedisLock(key = "#cardNo", prefix = "iccard:trade", leaseTime = -1)
    public IcCard consume(String cardNo, BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "消费金额必须大于0");
        }
        ensureTradeable(getByCardNo(cardNo));
        // 条件原子扣减：余额不足或卡片不存在时影响行数为 0
        int rows = baseMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<IcCard>()
                        .eq("card_no", cardNo).eq("deleted", 0).eq("status", 0)
                        .apply("IFNULL(balance, 0) >= {0}", amount)
                        .setSql("balance = IFNULL(balance, 0) - {0}", amount));
        if (rows == 0) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "卡内余额不足或卡片不存在");
        }
        IcCard card = getByCardNo(cardNo);
        BigDecimal after = card.getBalance() == null ? BigDecimal.ZERO : card.getBalance();
        // 资金流水与余额同事务强一致：流水写失败必须整体回滚
        saveTrans(card, "consume", amount, after.add(amount), after, "IC卡扣费");
        return card;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @RedisLock(key = "#cardNo", prefix = "iccard:loss", leaseTime = -1)
    public IcCard reportLoss(String cardNo) {
        IcCard card = getByCardNo(cardNo);
        if (card.getCardNo() == null) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "卡片信息不完整");
        }
        if (card.getBalance() == null) card.setBalance(BigDecimal.ZERO);
        if (card.getTotalRecharge() == null) card.setTotalRecharge(BigDecimal.ZERO);
        card.setStatus(1);
        this.updateById(card);
        return card;
    }

    private IcCard getByCardNo(String cardNo) {
        IcCard card = this.lambdaQuery().eq(IcCard::getCardNo, cardNo).one();
        if (card == null) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "卡片不存在：" + cardNo);
        }
        return card;
    }

    private IcCard ensureTradeable(IcCard card) {
        if (card.getStatus() == null || card.getStatus() != 0) {
            throw new BusinessException(ResultCode.IC_CARD_FAILED, "挂失或无效卡片不可交易：" + card.getCardNo());
        }
        return card;
    }

    /**
     * 写资金流水：与余额更新同事务，失败抛出异常触发整体回滚，保证资金流水强一致
     */
    private void saveTrans(IcCard card, String transType, BigDecimal amount,
                           BigDecimal balanceBefore, BigDecimal balanceAfter, String remark) {
        IcCardTrans trans = new IcCardTrans();
        trans.setCardNo(card.getCardNo());
        trans.setTransType(transType);
        trans.setAmount(amount);
        trans.setBalanceBefore(balanceBefore);
        trans.setBalanceAfter(balanceAfter);
        trans.setOperatorName(currentOperator());
        trans.setRemark(remark);
        icCardTransMapper.insert(trans);
    }

    /**
     * 获取当前操作人：取 SecurityContext 登录名（credentials=username），取不到用"系统"
     * （D-P4 备案：旧网关 X-User-Name 透传的模块单体替代，asset operator 取值先例同款）
     */
    private String currentOperator() {
        String operator = null;
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getCredentials() != null) {
                operator = String.valueOf(auth.getCredentials());
            }
        } catch (Exception e) {
            log.warn("获取当前操作人失败: {}", e.getMessage());
        }
        return (operator == null || operator.isBlank()) ? "系统" : operator;
    }

    @Override
    public List<IcCardTransExcelVO> listTransForExport() {
        List<IcCardTrans> list = icCardTransMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<IcCardTrans>()
                        .orderByDesc(IcCardTrans::getCreateTime));
        // 一次 IN 查询批量取卡信息，避免逐条流水查询的 N+1
        java.util.Set<String> cardNos = list.stream()
                .map(IcCardTrans::getCardNo)
                .filter(no -> no != null && !no.isBlank())
                .collect(java.util.stream.Collectors.toSet());
        Map<String, IcCard> cardMap = cardNos.isEmpty() ? Map.of()
                : this.lambdaQuery().in(IcCard::getCardNo, cardNos).list().stream()
                        .collect(Collectors.toMap(IcCard::getCardNo, Function.identity(), (a, b) -> a));
        java.util.ArrayList<IcCardTransExcelVO> result = new java.util.ArrayList<>(list.size());
        for (IcCardTrans t : list) {
            IcCardTransExcelVO vo = new IcCardTransExcelVO();
            vo.setTransNo(String.valueOf(t.getId()));
            vo.setCardNo(t.getCardNo());
            IcCard card = cardMap.get(t.getCardNo());
            vo.setCustomerNo(card != null ? card.getCustomerNo() : null);
            vo.setCustomerName(card != null ? card.getCustomerNo() : "-"); // 表中无 customerName，置占位符
            vo.setTransTypeText("recharge".equals(t.getTransType()) ? "充值" : "扣费");
            vo.setAmount(t.getAmount());
            vo.setBalanceBefore(t.getBalanceBefore());
            vo.setBalanceAfter(t.getBalanceAfter());
            vo.setTransTime(t.getCreateTime());
            vo.setRemark(t.getRemark());
            result.add(vo);
        }
        return result;
    }
}
```

- [ ] **Step 4: 跑绿+回归**

Run: `mvn -q "-pl" modules/module-payment "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test`
Expected: EXIT=0；`IcCardServiceImplTest Tests run: 7, Failures: 0, Errors: 0`；payment 合计 19；上游零回归。
桩路由不符时按纪律 5 改桩+备案（如 selectOne 序列/update 匹配器）。

- [ ] **Step 5: 定点提交**

```bash
git add openwater-server/modules/module-payment/src/main/java/org/openwater/payment/service/IcCardService.java openwater-server/modules/module-payment/src/main/java/org/openwater/payment/service/impl/IcCardServiceImpl.java openwater-server/modules/module-payment/src/test/java/org/openwater/payment/service/impl/IcCardServiceImplTest.java
git status --short   # 复核暂存区恰 3 文件
git commit -m "feat(step4): T5 IcCard service 原子余额/同事务流水/RedisLock 沿用（7 测试）"
```

---

### Task 6: TDD ReconcileService（对账域，旧仓无测试=全新增）

**Files:**
- Test: `openwater-server/modules/module-payment/src/test/java/org/openwater/payment/service/impl/ReconcileServiceImplTest.java`
- Create: `openwater-server/modules/module-payment/src/main/java/org/openwater/payment/service/ReconcileService.java`
- Create: `openwater-server/modules/module-payment/src/main/java/org/openwater/payment/service/impl/ReconcileServiceImpl.java`

- [ ] **Step 1: 写失败测试（全新增 5 测）**

```java
package org.openwater.payment.service.impl;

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
import org.openwater.billing.mapper.BillMapper;
import org.openwater.common.exception.BusinessException;
import org.openwater.payment.entity.PaymentOrder;
import org.openwater.payment.entity.ReconcileRecord;
import org.openwater.payment.mapper.PaymentOrderMapper;
import org.openwater.payment.mapper.ReconcileRecordMapper;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 对账服务单测（旧仓无测试，全新增；spec §8）：
 * dedupe updateById/save 双路径、diff→status、autoReconcile skip 语义。
 * 陷阱预防（spec §9）：dedupe/autoReconcile 走 lambdaQuery。
 */
@ExtendWith(MockitoExtension.class)
class ReconcileServiceImplTest {

    @Mock BillMapper billMapper;
    @Mock PaymentOrderMapper paymentOrderMapper;
    @Mock ReconcileRecordMapper mapper;
    @InjectMocks ReconcileServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), ReconcileRecord.class);
    }

    @BeforeEach
    void setUp() {
        // 陷阱预防（spec §9）：entityClass 直注（dedupe lambdaQuery/autoReconcile status=1 list）
        ReflectionTestUtils.setField(service, "entityClass", ReconcileRecord.class);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
    }

    private ReconcileRecord record(String billNo, String bill, String paid) {
        ReconcileRecord r = new ReconcileRecord();
        r.setBillNo(billNo);
        r.setCustomerNo("C-1");
        r.setCompanyCode("HQ001");
        r.setBillAmount(bill == null ? null : new BigDecimal(bill));
        r.setPaidAmount(paid == null ? null : new BigDecimal(paid));
        return r;
    }

    private Bill bill(String billNo, String total) {
        Bill b = new Bill();
        b.setBillNo(billNo);
        b.setCustomerNo("C-1");
        b.setCompanyCode("HQ001");
        b.setTotalAmount(total == null ? null : new BigDecimal(total));
        return b;
    }

    @Test
    void reconcileBatchComputesConsistentStatus() {
        when(mapper.selectOne(any())).thenReturn(null);

        List<ReconcileRecord> saved = service.reconcileBatch(List.of(record("B-1", "100", "100")));

        assertEquals(1, saved.size());
        assertEquals(0, BigDecimal.ZERO.compareTo(saved.get(0).getDiffAmount()));
        assertEquals(1, saved.get(0).getStatus());
        assertTrue(saved.get(0).getBatchNo().startsWith("BATCH-"));
        verify(mapper).insert(any(ReconcileRecord.class));
    }

    @Test
    void reconcileBatchComputesMismatchStatus() {
        when(mapper.selectOne(any())).thenReturn(null);

        List<ReconcileRecord> saved = service.reconcileBatch(List.of(record("B-1", "100", "80")));

        assertEquals(2, saved.get(0).getStatus());
        assertEquals(0, BigDecimal.valueOf(-20).compareTo(saved.get(0).getDiffAmount()));
    }

    @Test
    void reconcileBatchUpdatesExistingRecordByBillNo() {
        ReconcileRecord existed = record("B-1", "0", "0");
        existed.setId(1L);
        when(mapper.selectOne(any())).thenReturn(existed);
        when(mapper.updateById(any(ReconcileRecord.class))).thenReturn(1);

        List<ReconcileRecord> saved = service.reconcileBatch(List.of(record("B-1", "100", "100")));

        assertEquals(1L, saved.get(0).getId());
        assertEquals(1, saved.get(0).getStatus());
        verify(mapper, never()).insert(any(ReconcileRecord.class));
        verify(mapper).updateById(any(ReconcileRecord.class));
    }

    @Test
    void autoReconcileSkipsUnpaidAndAlreadyReconciledBills() {
        Bill b1 = bill("B-1", "100");
        Bill b2 = bill("B-2", "100");
        Bill b3 = bill("B-3", "100");
        when(billMapper.selectList(any())).thenReturn(List.of(b1, b2, b3));
        PaymentOrder o1 = new PaymentOrder();
        o1.setPaymentNo("P-1");
        o1.setBillNo("B-1");
        o1.setPayAmount(BigDecimal.valueOf(100));
        PaymentOrder o3 = new PaymentOrder();
        o3.setPaymentNo("P-3");
        o3.setBillNo("B-3");
        o3.setPayAmount(BigDecimal.valueOf(90));
        when(paymentOrderMapper.selectList(any())).thenReturn(List.of(o1, o3));
        // 已对平集合：B-3 已 status=1 → 跳过
        ReconcileRecord reconciled = new ReconcileRecord();
        reconciled.setBillNo("B-3");
        reconciled.setStatus(1);
        when(mapper.selectList(any())).thenReturn(List.of(reconciled));

        List<ReconcileRecord> saved = service.reconcileBatch(List.of());

        assertEquals(1, saved.size());
        assertEquals("B-1", saved.get(0).getBillNo());
        assertEquals(0, BigDecimal.valueOf(100).compareTo(saved.get(0).getBillAmount()));
        assertEquals(0, BigDecimal.valueOf(100).compareTo(saved.get(0).getPaidAmount()));
    }

    @Test
    void autoReconcileEmptyBillsReturnsEmpty() {
        when(billMapper.selectList(any())).thenReturn(List.of());

        List<ReconcileRecord> saved = service.reconcileBatch(null);

        assertTrue(saved.isEmpty());
    }
}
```

- [ ] **Step 2: 跑红**

Run: `mvn -q "-pl" modules/module-payment "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test -Dtest=ReconcileServiceImplTest`
Expected: BUILD FAILURE，`找不到符号: 类 ReconcileServiceImpl`。

- [ ] **Step 3: 写接口+实现（旧源逐字 port）**

接口 `ReconcileService.java`：

```java
package org.openwater.payment.service;

import com.baomidou.mybatisplus.extension.service.IService;
import org.openwater.payment.entity.ReconcileRecord;

import java.util.List;

/**
 * 对账服务
 */
public interface ReconcileService extends IService<ReconcileRecord> {

    /**
     * 执行对账（显式批次；空/null 时自动对账扫描已支付账单）
     */
    List<ReconcileRecord> reconcileBatch(List<ReconcileRecord> records);
}
```

实现 `ReconcileServiceImpl.java`（旧源 L1~128 逐字 port，仅包/实体 import 换源：Bill/BillMapper→org.openwater.billing.*；javadoc 注释随源逐字）：

```java
package org.openwater.payment.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.mapper.BillMapper;
import org.openwater.common.exception.BusinessException;
import org.openwater.payment.entity.PaymentOrder;
import org.openwater.payment.entity.ReconcileRecord;
import org.openwater.payment.mapper.PaymentOrderMapper;
import org.openwater.payment.mapper.ReconcileRecordMapper;
import org.openwater.payment.service.ReconcileService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/**
 * 对账服务实现（旧源逐字 port；跨域读 BillMapper——D-P2 依赖 module-billing）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReconcileServiceImpl extends ServiceImpl<ReconcileRecordMapper, ReconcileRecord>
        implements ReconcileService {

    private final BillMapper billMapper;
    private final PaymentOrderMapper paymentOrderMapper;
    private static final AtomicLong BATCH_SEQ = new AtomicLong(System.currentTimeMillis() % 100000);

    private static String nextBatchNo() {
        return "BATCH-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) +
                String.format("%04d", BATCH_SEQ.incrementAndGet() % 10000);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<ReconcileRecord> reconcileBatch(List<ReconcileRecord> records) {
        if (records == null || records.isEmpty()) {
            records = autoReconcile();
        }
        String batchNo = nextBatchNo();
        List<ReconcileRecord> saved = new java.util.ArrayList<>();
        for (ReconcileRecord record : records) {
            BigDecimal bill = record.getBillAmount() == null ? BigDecimal.ZERO : record.getBillAmount();
            BigDecimal paid = record.getPaidAmount() == null ? BigDecimal.ZERO : record.getPaidAmount();
            BigDecimal diff = paid.subtract(bill);
            record.setDiffAmount(diff);
            record.setStatus(diff.compareTo(BigDecimal.ZERO) == 0 ? 1 : 2);
            record.setReconcileTime(LocalDateTime.now());
            record.setBatchNo(batchNo);

            ReconcileRecord existed = null;
            if (record.getBillNo() != null && !record.getBillNo().isBlank()) {
                existed = this.lambdaQuery()
                        .eq(ReconcileRecord::getBillNo, record.getBillNo())
                        .orderByDesc(ReconcileRecord::getId)
                        .last("LIMIT 1")
                        .one();
            }
            if (existed != null) {
                existed.setPaymentNo(record.getPaymentNo());
                existed.setCustomerNo(record.getCustomerNo());
                existed.setCompanyCode(record.getCompanyCode());
                existed.setBillAmount(record.getBillAmount());
                existed.setPaidAmount(record.getPaidAmount());
                existed.setDiffAmount(record.getDiffAmount());
                existed.setStatus(record.getStatus());
                existed.setReconcileTime(record.getReconcileTime());
                existed.setBatchNo(record.getBatchNo());
                this.updateById(existed);
                saved.add(existed);
            } else {
                this.save(record);
                saved.add(record);
            }
        }
        log.info("对账完成，批次号 {}，共 {} 条", batchNo, saved.size());
        return saved;
    }

    /**
     * 自动对账：扫描所有已支付的账单 vs 支付单（pay_status=2 成功）
     */
    private List<ReconcileRecord> autoReconcile() {
        List<Bill> bills = billMapper.selectList(null);
        if (bills == null || bills.isEmpty()) return new ArrayList<>();

        // 跳过近期已一致对账过的账单，避免重复生成对账记录
        java.util.Set<String> reconciled = this.lambdaQuery()
                .eq(ReconcileRecord::getStatus, 1)
                .list().stream()
                .map(ReconcileRecord::getBillNo)
                .filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());

        // 取所有支付成功的支付单
        List<PaymentOrder> paidOrders = paymentOrderMapper.selectList(
                new LambdaQueryWrapper<PaymentOrder>().eq(PaymentOrder::getPayStatus, 2));
        // 按 billNo 索引
        java.util.Map<String, PaymentOrder> paidByBillNo = paidOrders.stream()
                .filter(p -> p.getBillNo() != null)
                .collect(Collectors.toMap(PaymentOrder::getBillNo, p -> p, (a, b) -> a));

        List<ReconcileRecord> result = new ArrayList<>();
        for (Bill bill : bills) {
            PaymentOrder paid = paidByBillNo.get(bill.getBillNo());
            if (paid == null || reconciled.contains(bill.getBillNo())) continue; // 跳过未支付及已对平的账单
            ReconcileRecord r = new ReconcileRecord();
            r.setBillNo(bill.getBillNo());
            r.setPaymentNo(paid.getPaymentNo());
            r.setCustomerNo(bill.getCustomerNo());
            r.setCompanyCode(bill.getCompanyCode());
            r.setBillAmount(bill.getTotalAmount() == null ? BigDecimal.ZERO : bill.getTotalAmount());
            r.setPaidAmount(paid.getPayAmount() == null ? BigDecimal.ZERO : paid.getPayAmount());
            result.add(r);
        }
        return result;
    }
}
```

（注：实现 import 头含 BusinessException——若编译器报未用 import 则删除该行并备案；旧源同款保留原则让位于编译卫生， 备案为格式适配。）

- [ ] **Step 4: 跑绿+回归**

Run: `mvn -q "-pl" modules/module-payment "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test`
Expected: EXIT=0；`ReconcileServiceImplTest Tests run: 5, Failures: 0, Errors: 0`；payment 合计 24；上游零回归。

- [ ] **Step 5: 定点提交**

```bash
git add openwater-server/modules/module-payment/src/main/java/org/openwater/payment/service/ReconcileService.java openwater-server/modules/module-payment/src/main/java/org/openwater/payment/service/impl/ReconcileServiceImpl.java openwater-server/modules/module-payment/src/test/java/org/openwater/payment/service/impl/ReconcileServiceImplTest.java
git status --short   # 复核暂存区恰 3 文件
git commit -m "feat(step4): T6 Reconcile service 批次对账/自动对账 skip 语义（5 测试全新增）"
```

---

### Task 7: 三 Controller（11 端点，spec §5 矩阵 #1~#13 全落位）

**Files:**
- Create: `openwater-server/modules/module-payment/src/main/java/org/openwater/payment/controller/PaymentController.java`
- Create: `openwater-server/modules/module-payment/src/main/java/org/openwater/payment/controller/IcCardController.java`
- Create: `openwater-server/modules/module-payment/src/main/java/org/openwater/payment/controller/ReconcileController.java`

- [ ] **Step 1: 写三控制器（旧源逐字 port + D-P3/D-P5/PageResult 适配）**

`PaymentController.java`：

```java
package org.openwater.payment.controller;

import lombok.RequiredArgsConstructor;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.Result;
import org.openwater.payment.entity.PaymentOrder;
import org.openwater.payment.service.PaymentService;
import org.openwater.system.log.OperLog;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

/**
 * 支付管理端点（4 端点=spec §5 矩阵 #1~#4；D-P3 旧 @InternalApi/@RequireRoles 收编为登录+权限码）。
 * success/refund 为资金链端点（R-P1/R-P2）。
 */
@RestController
@RequestMapping("/api/payment")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @PreAuthorize("@ss.hasPermi('payment:pay:create')")
    @OperLog(module = "payment", action = "create-payment")
    @PostMapping("/create")
    public Result<PaymentOrder> create(@RequestBody PaymentOrder order) {
        return Result.success(paymentService.createPayment(order));
    }

    @PreAuthorize("@ss.hasPermi('payment:pay:success')")
    @OperLog(module = "payment", action = "pay-success")
    @PostMapping("/success")
    public Result<PaymentOrder> success(@RequestParam String paymentNo, @RequestParam String tradeNo) {
        return Result.success(paymentService.paySuccess(paymentNo, tradeNo));
    }

    @PreAuthorize("@ss.hasPermi('payment:pay:refund')")
    @OperLog(module = "payment", action = "refund")
    @PostMapping("/refund")
    public Result<PaymentOrder> refund(@RequestParam String paymentNo,
                                       @RequestParam(name = "amount", required = false) BigDecimal amount) {
        // amount 可选备案：service 层 null→全额退款语义对齐（旧源 impl L138）
        return Result.success(paymentService.refund(paymentNo, amount));
    }

    @PreAuthorize("@ss.hasPermi('payment:pay:query')")
    @GetMapping("/page")
    public Result<PageResult<PaymentOrder>> page(@RequestParam(name = "current", defaultValue = "1") long current,
                                                 @RequestParam(name = "size", defaultValue = "10") long size,
                                                 @RequestParam(name = "payStatus", required = false) Integer payStatus) {
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<PaymentOrder> p = paymentService.lambdaQuery()
                .eq(payStatus != null, PaymentOrder::getPayStatus, payStatus)
                .orderByDesc(PaymentOrder::getCreateTime)
                .page(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(current, size));
        return Result.success(PageResult.of(p.getTotal(), current, size, p.getRecords()));
    }
}
```

`IcCardController.java`：

```java
package org.openwater.payment.controller;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.Result;
import org.openwater.payment.entity.IcCard;
import org.openwater.payment.entity.IcCardTrans;
import org.openwater.payment.excel.IcCardTransExcelVO;
import org.openwater.payment.mapper.IcCardTransMapper;
import org.openwater.payment.service.IcCardService;
import org.openwater.system.log.OperLog;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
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
 * IC卡管理端点（7 端点=spec §5 矩阵 #5~#11；D-P3 收编权限码；D-P1 分布式锁在 service 层）。
 */
@RestController
@RequestMapping("/api/payment/iccard")
@RequiredArgsConstructor
public class IcCardController {

    private final IcCardService icCardService;
    private final IcCardTransMapper icCardTransMapper;

    @PreAuthorize("@ss.hasPermi('iccard:card:open')")
    @OperLog(module = "payment", action = "open-card")
    @PostMapping("/open")
    public Result<IcCard> open(@RequestBody IcCard card) {
        return Result.success(icCardService.openCard(card));
    }

    @PreAuthorize("@ss.hasPermi('iccard:card:recharge')")
    @OperLog(module = "payment", action = "recharge")
    @PostMapping("/recharge")
    public Result<IcCard> recharge(@RequestParam String cardNo, @RequestParam BigDecimal amount) {
        return Result.success(icCardService.recharge(cardNo, amount));
    }

    @PreAuthorize("@ss.hasPermi('iccard:card:consume')")
    @OperLog(module = "payment", action = "consume")
    @PostMapping("/consume")
    public Result<IcCard> consume(@RequestParam String cardNo, @RequestParam BigDecimal amount) {
        return Result.success(icCardService.consume(cardNo, amount));
    }

    @PreAuthorize("@ss.hasPermi('iccard:card:loss')")
    @OperLog(module = "payment", action = "report-loss")
    @PostMapping("/report-loss")
    public Result<IcCard> reportLoss(@RequestParam String cardNo) {
        return Result.success(icCardService.reportLoss(cardNo));
    }

    @PreAuthorize("@ss.hasPermi('iccard:card:query')")
    @GetMapping("/page")
    public Result<PageResult<IcCard>> page(@RequestParam(name = "current", defaultValue = "1") long current,
                                           @RequestParam(name = "size", defaultValue = "10") long size) {
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<IcCard> p = icCardService.lambdaQuery()
                .orderByDesc(IcCard::getCreateTime)
                .page(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(current, size));
        return Result.success(PageResult.of(p.getTotal(), current, size, p.getRecords()));
    }

    @PreAuthorize("@ss.hasPermi('iccard:trans:query')")
    @GetMapping("/trans/page")
    public Result<PageResult<IcCardTrans>> transPage(@RequestParam(name = "current", defaultValue = "1") long current,
                                                     @RequestParam(name = "size", defaultValue = "10") long size,
                                                     @RequestParam(name = "cardNo", required = false) String cardNo) {
        LambdaQueryWrapper<IcCardTrans> wrapper = new LambdaQueryWrapper<IcCardTrans>()
                .eq(StringUtils.hasText(cardNo), IcCardTrans::getCardNo, cardNo)
                .orderByDesc(IcCardTrans::getCreateTime);
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<IcCardTrans> p =
                icCardTransMapper.selectPage(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(current, size), wrapper);
        return Result.success(PageResult.of(p.getTotal(), current, size, p.getRecords()));
    }

    @PreAuthorize("@ss.hasPermi('iccard:trans:export')")
    @OperLog(module = "payment", action = "export-iccard-trans")
    @GetMapping("/trans/export")
    public void exportTrans(HttpServletResponse response) throws Exception {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("iccard-trans", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");
        List<IcCardTransExcelVO> data = icCardService.listTransForExport();
        EasyExcel.write(response.getOutputStream(), IcCardTransExcelVO.class).sheet("IC卡流水").doWrite(data);
    }
}
```

`ReconcileController.java`：

```java
package org.openwater.payment.controller;

import lombok.RequiredArgsConstructor;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.Result;
import org.openwater.payment.entity.ReconcileRecord;
import org.openwater.payment.service.ReconcileService;
import org.openwater.system.log.OperLog;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 对账管理端点（2 端点=spec §5 矩阵 #12~#13；D-P3 旧 @InternalApi run 收编权限码）。
 */
@RestController
@RequestMapping("/api/payment/reconcile")
@RequiredArgsConstructor
public class ReconcileController {

    private final ReconcileService reconcileService;

    @PreAuthorize("@ss.hasPermi('reconcile:run:execute')")
    @OperLog(module = "payment", action = "reconcile-run")
    @PostMapping("/run")
    public Result<List<ReconcileRecord>> run(@RequestBody List<ReconcileRecord> records) {
        return Result.success(reconcileService.reconcileBatch(records));
    }

    @PreAuthorize("@ss.hasPermi('reconcile:record:query')")
    @GetMapping("/page")
    public Result<PageResult<ReconcileRecord>> page(@RequestParam(name = "current", defaultValue = "1") long current,
                                                    @RequestParam(name = "size", defaultValue = "10") long size,
                                                    @RequestParam(name = "status", required = false) Integer status) {
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<ReconcileRecord> p = reconcileService.lambdaQuery()
                .eq(status != null, ReconcileRecord::getStatus, status)
                .orderByDesc(ReconcileRecord::getCreateTime)
                .page(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(current, size));
        return Result.success(PageResult.of(p.getTotal(), current, size, p.getRecords()));
    }
}
```

- [ ] **Step 2: 编译验证**

Run: `mvn -q "-pl" modules/module-payment -am compile` → 零输出，exit 0。

- [ ] **Step 3: 回归**

Run: `mvn -q "-pl" modules/module-payment "-am" "-Dsurefire.failIfNoSpecifiedTests=false" test` → EXIT=0；payment 24/0/0；上游零回归（控制器无单测，先例同款）。

- [ ] **Step 4: 定点提交**

```bash
git add openwater-server/modules/module-payment/src/main/java/org/openwater/payment/controller/PaymentController.java openwater-server/modules/module-payment/src/main/java/org/openwater/payment/controller/IcCardController.java openwater-server/modules/module-payment/src/main/java/org/openwater/payment/controller/ReconcileController.java
git status --short   # 复核暂存区恰 3 文件
git commit -m "feat(step4): T7 三 Controller 11 端点（@ss.hasPermi 11/11 + @OperLog 9 写端）"
```

---

### Task 8: Gate 验收

- [ ] **Step 1: 全量验证**

Run: `mvn clean verify`（workdir `D:\shuiwu\openwater-server`）
Expected: BUILD SUCCESS；13 模块全绿；总计 175+24=**199**（payment 24=12+7+5）；零回归。

- [ ] **Step 2: 打包+启动**

环境注入（deploy/.env 四键现场展开+`MYSQL_HOST=127.0.0.1`/`MYSQL_DB=openwater` 补注+REDIS_PORT=16379+`WATER_JWT_SECRET` 现场 64 hex 生成不落盘）；8080 复检（`Get-NetTCPConnection -LocalPort 8080` 确认 FREE，占用则按 Win32_Process CommandLine 过滤双杀）；若 Docker daemon 未运行先拉起+`docker start deploy-mysql-1 deploy-redis-1`；`mvn -q "-pl" server "-am" package -DskipTests`；真实 JVM 直启（`D:\Program Files\Java\jdk-17\bin\java.exe -jar`，绕 javapath shim）后台运行；boot 日志扫描：FATAL/APPLICATION FAILED/generated security password 0 命中、`Successfully applied 2 migrations … now at version v11`、Tomcat 8080。

- [ ] **Step 3: Flyway 断言**

```bash
docker exec -e MYSQL_PWD="<凭据自 deploy/.env>" deploy-mysql-1 mysql -u"<同>" openwater -e "SELECT version,success FROM flyway_schema_history ORDER BY installed_rank;"
```
Expected: 恰 **11 行**（v1~v11）全 success=1。

- [ ] **Step 4: 冒烟 14 行（spec §11 逐行；curl.exe；凭据/secret 零打印）**

按 spec §11 执行 1~14：admin 登录→generate 支付用账单（CUST-SM-PAY-00/2026-11-01/usage 10→total 28）→create payment（28/counter）→paySuccess TRADE-001→payStatus=2+bill paid=28 status=1→同参二次幂等→异 tradeNo 1501 拒→refund 10→payStatus=4+bill paid=18→refund 二次幂等→iccard open+recharge 100（balance=100+trans 0→100）→consume 30（balance=70+trans 100→70）→trans/page count=2→reconcile/run 显式→reconcile/page→operator 403 双端点+BAD_WRITE=0（DB 前后对照 bill/card/trans 行数）→oper_log module='payment' 9 action 全≥1。

- [ ] **Step 5: 进程回收**

双杀 java（Win32_Process CommandLine 过滤）→8080 FREE→java 进程 0；容器保持 Up。

- [ ] **Step 6: PROGRESS 追加 Gate 验收段+备案清单**

`docs/superpowers/plans/2026-10-17-openwater-phase1-PROGRESS.md` Step 3 Gate 段后追加：verify/启动/Flyway/冒烟 14 行证据+备案（散文滞后按实测/lateFee 类日期漂移如有/plan 内联块缺陷如有/演示数据留库/容器 Up）+Phase ③ 债务新增（如有）。

- [ ] **Step 7: plan checkbox 全勾+定点 docs 提交**

本文件 41 个 checkbox 全勾（`- [ ]`→`- [x]`；L3 行内语法提及不动）；定点 add 本 plan+PROGRESS：

```bash
git add docs/superpowers/plans/2026-10-18-openwater-phase2-step4-payment.md docs/superpowers/plans/2026-10-17-openwater-phase1-PROGRESS.md
git commit -m "docs(step4): T7 Gate 验收（verify 199/Flyway 11 行/冒烟 14 行）"
```

---

## Self-Review 记录

- Spec coverage：§4 DDL→T3；§5 端点矩阵 13→T7（三控制器 11 端点）+T4/T5/T6（service 层）；§6 口径→T2/T4/T5/T6/T7；§7 种子→T3；§8 测试编排→T4(12)/T5(7)/T6(5)=24；§9 红线→T4(R-P1/R-P2/R-P5)/T5(R-P3)/T6(dedupe)/T8 冒烟(R-P1~R-P5)；§10 pom→T1；§11 Gate→T8。
- Type consistency：四实体字段与 V10 DDL 1:1；三 Service 接口方法签名与实现/测试一致；@RedisLock 参数与 starter-cache 注解同名；PageResult.of(long,long,long,List)。
- Placeholder scan：无 TBD/TODO（TODO 保留项=产品码内旧源 L114~115 备案注释，非 plan 占位）。
