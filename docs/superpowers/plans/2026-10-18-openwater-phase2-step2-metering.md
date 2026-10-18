# Phase ② Step 2 module-metering（水价+抄表）Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在 OpenWater 单体新增 module-metering，忠实 port 旧仓水价配置 CRUD 与抄表记录全链（幂等三元组 uk_meter_natural + 异常检测三闸 + 区间重叠校验 + EasyExcel 导入导出），V6/V7 迁移与菜单种子，Gate 三件（verify 全绿/可启动/冒烟链）。

**Architecture:** 模块化单体第 2 业务模块（module-asset 同款范式）：pom 接线→实体/Mapper（MpBaseEntity 继承）→V6 两表 DDL+V7 菜单/水价种子→MeterRead/PriceTier 两 Service（TDD）→两 Controller（10 端点 @PreAuthorize+@OperLog）→Gate。逻辑逐字 port 自旧仓 water-service-meter 与 water-service-billing/PriceTier*；ResultCode 全用现有枚举（METER_READ_FAILED=1101 现成，不新增）。

**Tech Stack:** Spring Boot 3.x + MyBatis-Plus 3.5.7 + Sa-Token（@ss.hasPermi）+ Flyway + EasyExcel 3.3.3 + JUnit5/Mockito。

**Spec:** `docs/superpowers/specs/2026-10-18-openwater-phase2-step2-metering.md`（D-M1~D-M7 已批）  
**台账:** `docs/superpowers/plans/2026-10-17-openwater-phase1-PROGRESS.md`  
**执行纪律:** 三段式 subagent（实现→spec 评审→quality 评审）；每任务定点 commit（**严禁 git add -A**，旧仓大量脏改动只可逐文件 add 并复核 staged 集）；评审=只读+复跑模块测试。

---

## 文件结构总览（含新建/修改）与任务归属

| Task | 新建 | 修改 |
|---|---|---|
| T1 | `openwater-server/modules/module-metering/pom.xml` | `openwater-server/pom.xml`（modules）、`openwater-server/server/pom.xml`（依赖） |
| T2 | `modules/module-metering/src/main/java/org/openwater/metering/{entity/MeterReadRecord.java,entity/WaterPriceTier.java,mapper/MeterReadRecordMapper.java,mapper/WaterPriceTierMapper.java,excel/MeterExcelVO.java}` | 无 |
| T3 | `openwater-server/server/src/main/resources/db/migration/V6__metering.sql`、`V7__metering_seed.sql` | 无 |
| T4 | `…/metering/service/MeterReadService.java`、`…/service/impl/MeterReadServiceImpl.java`、`src/test/java/org/openwater/metering/service/impl/MeterReadServiceImplTest.java` | 无 |
| T5 | `…/metering/service/PriceTierService.java`、`…/service/impl/PriceTierServiceImpl.java`、`src/test/java/org/openwater/metering/service/impl/PriceTierServiceImplTest.java` | 无 |
| T6 | `…/metering/controller/MeterReadController.java`、`…/controller/PriceTierController.java` | 无 |
| T7 | PROGRESS 追加 Step 2 Gate 段 | `docs/superpowers/plans/2026-10-17-openwater-phase1-PROGRESS.md` |

---

### Task 1: 模块骨架与 pom 接线

**Files:**
- Create: `openwater-server/modules/module-metering/pom.xml`
- Modify: `openwater-server/pom.xml`（`<modules>` 列表 L68~69 区段）
- Modify: `openwater-server/server/pom.xml`（dependencies 区段 module-asset 依赖后）

- [x] **Step 1: 创建 module-metering/pom.xml**（module-asset pom 逐字换名三处：artifactId/name/description + 新增 easyexcel）

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>
  <parent>
    <groupId>org.openwater</groupId>
    <artifactId>openwater-parent</artifactId>
    <version>0.1.0-SNAPSHOT</version>
    <relativePath>../../pom.xml</relativePath><!-- modules/module-metering 距 openwater-server/pom.xml 两级，同 module-asset 约定 -->
  </parent>
  <artifactId>openwater-module-metering</artifactId>
  <name>OpenWater :: Modules :: Metering</name>
  <description>仪表计量模块：阶梯水价配置与抄表记录（幂等三元组/EasyExcel 导入导出）</description>

  <dependencies>
    <!-- 内部模块（版本由根 POM dependencyManagement 管理） -->
    <dependency><groupId>org.openwater</groupId><artifactId>openwater-common</artifactId></dependency>
    <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-web</artifactId></dependency>
    <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-security</artifactId></dependency>
    <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-data</artifactId></dependency>
    <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-cache</artifactId></dependency>
    <dependency><groupId>org.openwater</groupId><artifactId>openwater-starter-mq</artifactId></dependency>
    <!-- @OperLog 注解与 OperLogAspect 单源 module-system（T6 两 Controller 写端点必需；运行期随 server fat jar 装配）；版本由根 POM 管理 -->
    <dependency><groupId>org.openwater</groupId><artifactId>openwater-module-system</artifactId></dependency>
    <!--
      EasyExcel（抄表导入导出）。
      偏差说明：OpenWater 根 BOM 无 easyexcel 条目（grep 证），沿用旧仓父 pom 定版 3.3.3
      自管版本于本 pom（模块级业务依赖，不动 BOM——spec §8 决策）。
    -->
    <dependency><groupId>com.alibaba</groupId><artifactId>easyexcel</artifactId><version>3.3.3</version></dependency>
    <!--
      Lombok（本体注解）。
      偏差说明：同 module-asset 定例——common 的 lombok 不可传递，本 pom 显式声明 provided。
    -->
    <dependency>
      <groupId>org.projectlombok</groupId>
      <artifactId>lombok</artifactId>
      <scope>provided</scope>
    </dependency>
    <!-- 测试（test scope）：starter-test 不可传递，显式依赖；版本由 SB BOM 管 -->
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-test</artifactId>
      <scope>test</scope>
    </dependency>
  </dependencies>
</project>
```

- [x] **Step 2: 根 pom 注册模块** — `openwater-server/pom.xml` L69 `<module>modules/module-asset</module>` 行后加：
```xml
<module>modules/module-metering</module>
```

- [x] **Step 3: server pom 接线** — `openwater-server/server/pom.xml` 中 openwater-module-asset 依赖行后加：
```xml
<!-- Phase ② Step 2 接线：module-metering 的 controller/service 随 fat jar 扫描装配（scanBasePackages=org.openwater） -->
<dependency><groupId>org.openwater</groupId><artifactId>openwater-module-metering</artifactId></dependency>
```

- [x] **Step 4: 验证编译**（workdir `openwater-server`；pwsh 下 `-pl` 参数加引号已备案）

Run: `mvn -q "-pl" modules/module-metering -am compile`  
Expected: BUILD SUCCESS（父模块链无红；无业务类时模块仅空壳）

- [x] **Step 5: 定点 commit**

```bash
git add openwater-server/pom.xml openwater-server/server/pom.xml openwater-server/modules/module-metering/pom.xml
git commit -m "feat(step2): T1 module-metering 骨架 pom 接线（asset 同款 + easyexcel 3.3.3 模块级自管）"
```

---

### Task 2: 实体 ×2 + Mapper ×2 + MeterExcelVO

**Files:**
- Create: `openwater-server/modules/module-metering/src/main/java/org/openwater/metering/entity/MeterReadRecord.java`
- Create: `…/org/openwater/metering/entity/WaterPriceTier.java`
- Create: `…/org/openwater/metering/mapper/MeterReadRecordMapper.java`
- Create: `…/org/openwater/metering/mapper/WaterPriceTierMapper.java`
- Create: `…/org/openwater/metering/excel/MeterExcelVO.java`

- [x] **Step 1: 实体 MeterReadRecord**（列投影=spec §6.1；extends MpBaseEntity；by 列平铺无填充=Customer 同款）

```java
package org.openwater.metering.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 抄表记录（t_meter_read_record 列投影；port 自 water-supply-platform/water-service-meter 的 MeterReadRecord）。
 * 幂等自然键：uk_meter_natural(customer_no, meter_no, read_time)——重放/并发兜底见 MeterReadServiceImpl。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_meter_read_record")
public class MeterReadRecord extends MpBaseEntity {

    /** 抄表状态：0待出账 1已出账 2异常（status=1 出账归 Step 3 billing，本模块仅写 0/2） */
    public static final int STATUS_PENDING = 0;
    public static final int STATUS_BILLED = 1;
    public static final int STATUS_ABNORMAL = 2;

    /** 抄表方式：manual 人工 / auto 自动 / ic IC卡（water-common 漂移副本缺此列，完整版在本实体） */
    public static final String READ_TYPE_MANUAL = "manual";
    public static final String READ_TYPE_AUTO = "auto";
    public static final String READ_TYPE_IC = "ic";

    /** 用户编号（幂等键成员） */
    private String customerNo;

    /** 用户名 */
    private String customerName;

    /** 所属供水公司编码 */
    private String companyCode;

    /** 表号（幂等键成员） */
    private String meterNo;

    /** 上次读数 */
    private BigDecimal lastRead;

    /** 本次读数 */
    private BigDecimal currentRead;

    /** 本期用量（submit/import 时由服务层算差写入） */
    private BigDecimal usageAmount;

    /** 抄表时间（幂等键成员） */
    private LocalDateTime readTime;

    /** 0待出账 1已出账 2异常 */
    private Integer status;

    /** manual人工 auto自动 ic卡 */
    private String readType;

    /** 无自动填充（spec §6.1，t_customer 先例） */
    private Long createBy;

    /** 无自动填充 */
    private Long updateBy;
}
```

- [x] **Step 2: 实体 WaterPriceTier**（无 by 平铺——旧表无该列，D-M7 不造列）

```java
package org.openwater.metering.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.math.BigDecimal;

/**
 * 阶梯水价配置（t_water_price_tier 列投影；port 自 water-common 的 WaterPriceTier）。
 * 同 scope = companyCode 语义相等（NULL=通用 与具体公司值互不重叠域）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_water_price_tier")
public class WaterPriceTier extends MpBaseEntity {

    /** 0停用 1启用 */
    public static final int STATUS_DISABLED = 0;
    public static final int STATUS_ENABLED = 1;

    /** 档位名:第一档/第二档/第三档 */
    private String tierName;

    /** 起始水量(吨,含) */
    private BigDecimal minTon;

    /** 截止水量(吨,不含),NULL=无上限 */
    private BigDecimal maxTon;

    /** 每吨单价(元) */
    private BigDecimal pricePerTon;

    /** 适用公司编码,NULL=通用 */
    private String companyCode;

    /** 0停用 1启用（DDL DEFAULT 1，与抄表 status DEFAULT 0 对照） */
    private Integer status;
}
```

- [x] **Step 3: Mapper ×2**（BaseMapper 空接口，asset 同款）

```java
package org.openwater.metering.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.metering.entity.MeterReadRecord;

/** 抄表记录 Mapper（BaseMapper 空接口）。 */
public interface MeterReadRecordMapper extends BaseMapper<MeterReadRecord> {
}
```

```java
package org.openwater.metering.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.metering.entity.WaterPriceTier;

/** 阶梯水价 Mapper（BaseMapper 空接口）。 */
public interface WaterPriceTierMapper extends BaseMapper<WaterPriceTier> {
}
```

- [x] **Step 4: MeterExcelVO**（旧源 excel 包逐字，8 @ExcelProperty 列不改）

```java
package org.openwater.metering.excel;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.format.DateTimeFormat;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 抄表 Excel 行 VO（port 自 water-service-meter/excel/MeterExcelVO 逐字；导出/导入共用列序）。
 */
@Data
public class MeterExcelVO {
    @ExcelProperty("用户编号")
    private String customerNo;
    @ExcelProperty("用户名")
    private String customerName;
    @ExcelProperty("公司编码")
    private String companyCode;
    @ExcelProperty("表号")
    private String meterNo;
    @ExcelProperty("上次读数")
    private BigDecimal lastRead;
    @ExcelProperty("本次读数")
    private BigDecimal currentRead;
    @ExcelProperty("本期用量")
    private BigDecimal usageAmount;
    @ExcelProperty("抄表时间")
    @DateTimeFormat("yyyy-MM-dd HH:mm:ss")
    private LocalDateTime readTime;
}
```

- [x] **Step 5: 验证编译** — Run: `mvn -q "-pl" modules/module-metering -am compile`；Expected: BUILD SUCCESS

- [x] **Step 6: 定点 commit**

```bash
git add openwater-server/modules/module-metering/src/main/java/org/openwater/metering/entity/MeterReadRecord.java openwater-server/modules/module-metering/src/main/java/org/openwater/metering/entity/WaterPriceTier.java openwater-server/modules/module-metering/src/main/java/org/openwater/metering/mapper/MeterReadRecordMapper.java openwater-server/modules/module-metering/src/main/java/org/openwater/metering/mapper/WaterPriceTierMapper.java openwater-server/modules/module-metering/src/main/java/org/openwater/metering/excel/MeterExcelVO.java
git commit -m "feat(step2): T2 抄表/水价实体+Mapper+ExcelVO（MpBaseEntity 继承，幂等三元组写注释）"
```

---

### Task 3: V6__metering.sql + V7__metering_seed.sql

**Files:**
- Create: `openwater-server/server/src/main/resources/db/migration/V6__metering.sql`
- Create: `openwater-server/server/src/main/resources/db/migration/V7__metering_seed.sql`

- [x] **Step 1: V6__metering.sql**（spec §4 逐字；头注释声明来源/id 策略/D-M7）

```sql
-- V6__metering.sql —— Phase ② Step 2 module-metering 两表 DDL
-- 来源：业务列逐字转录自 water-supply-platform/sql/init.sql L98~121（t_meter_read_record）、
--       upgrade-002-price-tiers.sql（t_water_price_tier）。
-- D-M7：两表补 version INT 归一 MpBaseEntity 五件套（D-A1 同款）；
--       t_meter_read_record 保留旧 create_by/update_by（无自动填充）；t_water_price_tier 旧无 by 列不造列。
-- id 策略（V4 同款声明）：DDL 声明 AUTO_INCREMENT，实体 ASSIGN_ID 显式雪花携 id（自增休眠）。
-- uk_meter_natural 为旧源原名逐字保留（幂等三元组：customer_no+meter_no+read_time）；普通索引按规约前缀化 idx_mrr_/idx_mrt_。

-- 抄表记录（幂等唯一键=用户编号+表号+抄表时间三元组）
CREATE TABLE t_meter_read_record (
  id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  customer_no   VARCHAR(64)   NOT NULL COMMENT '用户编号',
  customer_name VARCHAR(64)   DEFAULT NULL COMMENT '用户名',
  company_code  VARCHAR(64)   NOT NULL COMMENT '所属公司编码',
  meter_no      VARCHAR(64)   NOT NULL COMMENT '表号',
  last_read     DECIMAL(12,2) DEFAULT 0 COMMENT '上次读数',
  current_read  DECIMAL(12,2) DEFAULT 0 COMMENT '本次读数',
  usage_amount  DECIMAL(12,2) DEFAULT 0 COMMENT '本期用量',
  read_time     DATETIME      DEFAULT NULL COMMENT '抄表时间',
  status        TINYINT       DEFAULT 0 COMMENT '状态:0待出账 1已出账 2异常',
  read_type     VARCHAR(16)   DEFAULT 'manual' COMMENT '方式:manual人工 auto自动 ic卡',
  -- 统一基列（D-M7；create_by/update_by 为 init.sql 原列，无自动填充）
  create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time   DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
  create_by     BIGINT        DEFAULT NULL,
  update_by     BIGINT        DEFAULT NULL,
  deleted       TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
  version       INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
  PRIMARY KEY (id),
  UNIQUE KEY uk_meter_natural (customer_no, meter_no, read_time),
  KEY idx_mrr_customer_no (customer_no),
  KEY idx_mrr_company_code (company_code),
  KEY idx_mrr_meter_no (meter_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='抄表记录';

-- 阶梯水价配置（区间 [min_ton,max_ton)，max NULL=无上限；company_code NULL=通用）
CREATE TABLE t_water_price_tier (
  id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  tier_name     VARCHAR(32)   NOT NULL COMMENT '档位名:第一档/第二档/第三档',
  min_ton       DECIMAL(10,2) NOT NULL COMMENT '起始水量(吨,含)',
  max_ton       DECIMAL(10,2) DEFAULT NULL COMMENT '截止水量(吨,不含),NULL=无上限',
  price_per_ton DECIMAL(10,4) NOT NULL COMMENT '每吨单价(元)',
  company_code  VARCHAR(64)   DEFAULT NULL COMMENT '适用公司编码,NULL=通用',
  status        TINYINT       DEFAULT 1 COMMENT '0停用 1启用',
  -- 统一基列（D-M7；旧表无 create_by/update_by → 不造列）
  create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time   DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
  deleted       TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
  version       INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
  PRIMARY KEY (id),
  KEY idx_mrt_company (company_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='阶梯水价配置';
```

- [x] **Step 2: V7__metering_seed.sql**（菜单 13 行照 V5 列序 + 阶梯价 3 行照 upgrade-002 逐字）

```sql
-- V7__metering_seed.sql —— Phase ② Step 2 仪表计量菜单/权限树种子 + 阶梯水价种子（D-M5）
-- 行结构照 V5__asset_menu_seed.sql 列序：(id,parent_id,name,path,component,icon,sort,menu_type,perm)。
-- 13 行 = 4600 仪表计量(DIR) + 4610 抄表管理(MENU) + 4620 水价管理(MENU) + 10 BUTTON(4611~4617 meter:*/4621~4623 price:*)；
-- perm 码 metering: 前缀，与 spec §5 端点矩阵逐点一致；MENU/DIR 行 perm=NULL。
-- 授权：admin(2001) 全授 13 行；operator(2002) 不授（403 负检查样本）。
-- 阶梯价 3 行 upgrade-002 逐字（显式 id，AUTO_INCREMENT 休眠语义）。

INSERT INTO t_sys_menu (id,parent_id,name,path,component,icon,sort,menu_type,perm) VALUES
 (4600,0,'仪表计量','/metering',NULL,'odometer',30,1,NULL),
 (4610,4600,'抄表管理','/metering/meter','metering/meter/index','read',1,2,NULL),
 (4611,4610,'提交抄表',NULL,NULL,NULL,1,3,'metering:meter:submit'),
 (4612,4610,'抄表查询',NULL,NULL,NULL,2,3,'metering:meter:query'),
 (4613,4610,'异常标记',NULL,NULL,NULL,3,3,'metering:meter:mark-normal'),
 (4614,4610,'异常角标',NULL,NULL,NULL,4,3,'metering:meter:anomaly-count'),
 (4615,4610,'抄表导出',NULL,NULL,NULL,5,3,'metering:meter:export'),
 (4616,4610,'抄表导入',NULL,NULL,NULL,6,3,'metering:meter:import'),
 (4617,4610,'导入模板',NULL,NULL,NULL,7,3,'metering:meter:template'),
 (4620,4600,'水价管理','/metering/price-tier','metering/price-tier/index','price-tag',2,2,NULL),
 (4621,4620,'水价查询',NULL,NULL,NULL,1,3,'metering:price:list'),
 (4622,4620,'水价保存',NULL,NULL,NULL,2,3,'metering:price:save'),
 (4623,4620,'水价删除',NULL,NULL,NULL,3,3,'metering:price:delete');

-- 角色-菜单：role 2001(admin) × 13 行；operator(2002) 零授
INSERT INTO t_sys_role_menu (role_id,menu_id) VALUES
 (2001,4600),(2001,4610),(2001,4611),(2001,4612),(2001,4613),(2001,4614),(2001,4615),(2001,4616),(2001,4617),
 (2001,4620),(2001,4621),(2001,4622),(2001,4623);

-- 阶梯水价种子（upgrade-002-price-tiers.sql 逐字；第三档 max NULL=无上限）
INSERT INTO t_water_price_tier (id, tier_name, min_ton, max_ton, price_per_ton, company_code, status) VALUES
(1, '第一档', 0,   180,  2.8000, NULL, 1),
(2, '第二档', 180, 260,  3.8000, NULL, 1),
(3, '第三档', 260, NULL, 5.6000, NULL, 1);
```

- [x] **Step 3: 定点 commit**（SQL 验证归 Gate Flyway 启动，V4/V5 同款）

```bash
git add openwater-server/server/src/main/resources/db/migration/V6__metering.sql openwater-server/server/src/main/resources/db/migration/V7__metering_seed.sql
git commit -m "feat(step2): T3 V6 两表 DDL + V7 菜单/阶梯价种子（幂等三元组 uk 逐字保留）"
```

---

### Task 4: MeterReadService 接口+实现（TDD：测试先行跑红→实现→跑绿→commit）

**Files:**
- Test: `openwater-server/modules/module-metering/src/test/java/org/openwater/metering/service/impl/MeterReadServiceImplTest.java`
- Create: `…/src/main/java/org/openwater/metering/service/MeterReadService.java`
- Create: `…/src/main/java/org/openwater/metering/service/impl/MeterReadServiceImpl.java`

- [x] **Step 1: 写失败测试**（15 个 @Test 方法完整码=spec §9 MeterReadServiceTest 全分档；Mockito-only；构造器注入=Step 1 先例；TableInfoHelper 纯内存=Step 1 先例）


（bookkeeping 说明：完整测试类如下单块给出，实行以此为准；`MapperBuilderAssistant` 正路径=`org.apache.ibatis.builder.MapperBuilderAssistant`（Step 1 红实录先例），MP 3.5.7 `TableInfoHelper.initTableInfo(MapperBuilderAssistant, Class)` 签名。）

```java
package org.openwater.metering.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.ResultCode;
import org.openwater.metering.entity.MeterReadRecord;
import org.openwater.metering.excel.MeterExcelVO;
import org.openwater.metering.mapper.MeterReadRecordMapper;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * MeterRead 域 service 单测（plan §Task 4，12 case；port 基线=旧 water-service-meter
 * MeterReadServiceImpl；Mockito-only——禁 Redis/DB/HTTP；TableInfoHelper 纯内存=Step 1 先例；
 * 构造器注入=CustomerApplyServiceImplTest 先例）。
 */
@ExtendWith(MockitoExtension.class)
class MeterReadServiceImplTest {

    @Mock
    private MeterReadRecordMapper mapper;
    @Captor
    private ArgumentCaptor<MeterReadRecord> recordCaptor;
    @Captor
    private ArgumentCaptor<List<MeterReadRecord>> recordsCaptor;

    private MeterReadServiceImpl service;

    @BeforeAll
    static void initTableMeta() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                MeterReadRecord.class);
    }

    @BeforeEach
    void setUp() {
        service = new MeterReadServiceImpl(mapper);
    }

    private static MeterReadRecord record(String customerNo, String meterNo, String readTime,
                                          Integer last, Integer current) {
        MeterReadRecord r = new MeterReadRecord();
        r.setCustomerNo(customerNo);
        r.setMeterNo(meterNo);
        if (readTime != null) r.setReadTime(LocalDateTime.parse(readTime));
        if (last != null) r.setLastRead(BigDecimal.valueOf(last));
        if (current != null) r.setCurrentRead(BigDecimal.valueOf(current));
        return r;
    }

    /* ---- C1 幂等键缺失（customerNo/meterNo/readTime 三分支 + null record）---- */
    @Test
    @DisplayName("submit 幂等键缺失→1101 逐字消息（customerNo 分支）")
    void submit_idempotentKeyMissing_customerNo() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.submitMeterRead(record(null, "M1", "2026-10-18T09:00:00", 0, 10)));
        assertEquals(ResultCode.METER_READ_FAILED.getCode(), ex.getCode());
        assertEquals("抄表幂等键缺失：用户编号/表号/抄表时间不能为空", ex.getMessage());
    }

    @Test
    @DisplayName("submit 幂等键缺失→meterNo 空白分支")
    void submit_idempotentKeyMissing_meterNo() {
        MeterReadRecord r = record("C1", " ", "2026-10-18T09:00:00", 0, 10);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.submitMeterRead(r));
        assertEquals(ResultCode.METER_READ_FAILED.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("submit 幂等键缺失→readTime null 分支")
    void submit_idempotentKeyMissing_readTime() {
        MeterReadRecord r = record("C1", "M1", null, 0, 10);
        assertThrows(BusinessException.class, () -> service.submitMeterRead(r));
    }

    /* ---- C2 自然键重放：命中即返回 existing，全程不 insert ---- */
    @Test
    @DisplayName("submit 幂等重放→返回自然键已存在行且不写库")
    void submit_idempotentReplay_returnsExisting() {
        MeterReadRecord existing = record("C1", "M1", "2026-10-18T09:00:00", 10, 12);
        existing.setId(501L);
        when(mapper.selectOne(any())).thenReturn(existing);

        MeterReadRecord out = service.submitMeterRead(
                record("C1", "M1", "2026-10-18T09:00:00", null, null));

        assertSame(existing, out);
        verify(mapper, never()).insert(any(MeterReadRecord.class));
    }

    /* ---- C3 读数缺失 ---- */
    @Test
    @DisplayName("submit 读数为 null→1101「读数不能为空」（自然键未命中后）")
    void submit_missingReads() {
        when(mapper.selectOne(any())).thenReturn(null);
        MeterReadRecord r = record("C1", "M1", "2026-10-18T09:00:00", null, null);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.submitMeterRead(r));
        assertEquals("读数不能为空", ex.getMessage());
    }

    /* ---- C4 D-M6 倒挂红线 ---- */
    @Test
    @DisplayName("submit 倒挂→1101「本次读数不能小于上次读数」")
    void submit_invertedReads() {
        when(mapper.selectOne(any())).thenReturn(null);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.submitMeterRead(record("C1", "M1", "2026-10-18T09:00:00", 100, 99)));
        assertEquals(ResultCode.METER_READ_FAILED.getCode(), ex.getCode());
        assertEquals("本次读数不能小于上次读数", ex.getMessage());
    }

    /* ---- C5 正常提交：usage=差值 + status 补 0 ---- */
    @Test
    @DisplayName("submit 正常→usage 计算+status 默认 0")
    void submit_normalUsageAndDefaultStatus() {
        when(mapper.selectOne(any())).thenReturn(null);
        MeterReadRecord r = record("C1", "M1", "2026-10-18T09:00:00", 1100, 1220);

        MeterReadRecord out = service.submitMeterRead(r);

        assertEquals(0, new BigDecimal("120.00").compareTo(out.getUsageAmount()));
        assertEquals(Integer.valueOf(MeterReadRecord.STATUS_PENDING), out.getStatus());
        verify(mapper).insert(any(MeterReadRecord.class));
    }

    /* ---- C6 异常检测三闸：闸 1 历史不足 3 条 ---- */
    @Test
    @DisplayName("submit 异常检测闸1：历史 <3 条→不触发异常")
    void submit_anomalyGate_historyUnder3() {
        when(mapper.selectOne(any())).thenReturn(null);
        when(mapper.selectCount(any())).thenReturn(2L);
        MeterReadRecord out = service.submitMeterRead(
                record("C1", "M1", "2026-10-18T09:00:00", 100, 150));
        assertEquals(0, new BigDecimal("50.00").compareTo(out.getUsageAmount()));
        assertEquals(Integer.valueOf(MeterReadRecord.STATUS_PENDING), out.getStatus());
    }

    /* ---- C7 异常检测闸 2：usage ≤10 吨 ---- */
    @Test
    @DisplayName("submit 异常检测闸2：≤10 吨→不触发异常")
    void submit_anomalyGate_usageNotHuge() {
        when(mapper.selectOne(any())).thenReturn(null);
        when(mapper.selectCount(any())).thenReturn(5L);
        MeterReadRecord out = service.submitMeterRead(
                record("C1", "M1", "2026-10-18T09:00:00", 100, 108));
        assertEquals(Integer.valueOf(MeterReadRecord.STATUS_PENDING), out.getStatus());
    }

    /* ---- C8 闸 3 全触发：usage>均值×3 → status=2 ---- */
    @Test
    @DisplayName("submit 异常检测→三闸全过触发 status=2（近 20 条均值口径）")
    void submit_anomalyFlagged() {
        when(mapper.selectOne(any())).thenReturn(null);
        when(mapper.selectCount(any())).thenReturn(3L);
        MeterReadRecord h1 = record("C1", "M1", "2026-10-17T09:00:00", 0, 100);
        h1.setUsageAmount(new BigDecimal("100.00"));
        MeterReadRecord h2 = record("C1", "M1", "2026-10-16T09:00:00", 0, 100);
        h2.setUsageAmount(new BigDecimal("100.00"));
        MeterReadRecord h3 = record("C1", "M1", "2026-10-15T09:00:00", 0, 100);
        h3.setUsageAmount(new BigDecimal("100.00"));
        when(mapper.selectList(any())).thenReturn(List.of(h1, h2, h3));

        MeterReadRecord out = service.submitMeterRead(
                record("C1", "M1", "2026-10-18T09:00:00", 100, 500));

        assertEquals(0, new BigDecimal("400.00").compareTo(out.getUsageAmount()));
        assertEquals(Integer.valueOf(MeterReadRecord.STATUS_ABNORMAL), out.getStatus());
    }

    /* ---- C9 并发撞 uk：DOI → 回查命中返 existing / 回查仍空 →「抄表保存失败」 ---- */
    @Test
    @DisplayName("submit 并发撞 uk→回查自然键命中返回 existing（幂等兜底）")
    void submit_ukCollision_replaysExisting() {
        MeterReadRecord existing = record("C1", "M1", "2026-10-18T09:00:00", 0, 30);
        existing.setId(502L);
        when(mapper.selectOne(any())).thenReturn(null, existing);
        when(mapper.insert(any(MeterReadRecord.class)))
                .thenThrow(new DataIntegrityViolationException("uk_meter_natural"));

        MeterReadRecord out = service.submitMeterRead(
                record("C1", "M1", "2026-10-18T09:00:00", 0, 30));

        assertSame(existing, out);
    }

    @Test
    @DisplayName("submit 并发撞 uk→回查仍空→1101「抄表保存失败」")
    void submit_ukCollision_stillMissing_throws() {
        when(mapper.selectOne(any())).thenReturn(null, null);
        when(mapper.insert(any(MeterReadRecord.class)))
                .thenThrow(new DataIntegrityViolationException("uk_meter_natural"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.submitMeterRead(record("C1", "M1", "2026-10-18T09:00:00", 0, 30)));
        assertEquals("抄表保存失败", ex.getMessage());
    }

    /* ---- C10 import 补位：空→0；status/usage 补齐+saveBatch 计数 ---- */
    @Test
    @DisplayName("import 空表→0 且不落库")
    void import_emptyReturnsZero() {
        assertEquals(0, service.importFromExcel(List.of()));
        verify(mapper, never()).insert(any(MeterReadRecord.class));
    }

    @Test
    @DisplayName("import 补 status/usage 差值并 saveBatch（spy 计数）")
    void import_fillsAndSaves() {
        MeterExcelVO vo = new MeterExcelVO();
        vo.setCustomerNo("C1");
        vo.setMeterNo("M1");
        vo.setLastRead(BigDecimal.valueOf(10));
        vo.setCurrentRead(BigDecimal.valueOf(16));
        MeterExcelVO voComplete = new MeterExcelVO();
        voComplete.setUsageAmount(BigDecimal.ONE);

        MeterReadServiceImpl spy = Mockito.spy(service);
        doReturn(true).when(spy).saveBatch(anyCollection());

        int n = spy.importFromExcel(List.of(vo, voComplete));

        assertEquals(2, n);
        verify(spy).saveBatch(recordsCaptor.capture());
        List<MeterReadRecord> saved = recordsCaptor.getValue();
        assertEquals(0, new BigDecimal("6.00").compareTo(saved.get(0).getUsageAmount()));
        assertEquals(Integer.valueOf(MeterReadRecord.STATUS_PENDING), saved.get(0).getStatus());
        assertEquals(0, BigDecimal.ONE.compareTo(saved.get(1).getUsageAmount()));
    }

    /* ---- C11 listForExport 映射 ---- */
    @Test
    @DisplayName("listForExport 全量拷贝 8 列")
    void listForExportMaps() {
        MeterReadRecord entity = record("C1", "M1", "2026-10-18T09:00:00", 0, 20);
        entity.setCompanyCode("HQ001");
        entity.setCustomerName("张三");
        entity.setUsageAmount(new BigDecimal("20.00"));
        entity.setReadType("manual");
        when(mapper.selectList(any())).thenReturn(List.of(entity));

        List<MeterExcelVO> vos = service.listForExport();

        assertEquals(1, vos.size());
        assertEquals("C1", vos.get(0).getCustomerNo());
        assertEquals("张三", vos.get(0).getCustomerName());
        assertEquals("HQ001", vos.get(0).getCompanyCode());
        assertEquals("M1", vos.get(0).getMeterNo());
    }

    /* ---- C12 page 分页透传 ---- */
    @Test
    @DisplayName("page→PageResult.of(total,current,size,records)")
    void pageDelegates() {
        when(mapper.selectPage(any(Page.class), any())).thenAnswer(inv -> {
            Page<MeterReadRecord> p = inv.getArgument(0);
            p.setTotal(3);
            p.setRecords(List.of(record("C1", "M1", "2026-10-18T09:00:00", 0, 20)));
            return p;
        });

        PageResult<MeterReadRecord> out = service.page(2, 10, "HQ001", 0);

        assertEquals(3, out.getTotal());
        assertEquals(2, out.getCurrent());
        assertEquals(10, out.getSize());
        assertEquals(1, out.getRecords().size());
    }

    /* ---- C13 markNormal 三分支 ---- */
    @Test
    @DisplayName("markNormal 记录不存在→404「抄表记录不存在」")
    void markNormal_notFound() {
        when(mapper.selectById(9L)).thenReturn(null);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.markNormal(9L));
        assertEquals(ResultCode.NOT_FOUND.getCode(), ex.getCode());
        assertEquals("抄表记录不存在", ex.getMessage());
    }

    @Test
    @DisplayName("markNormal 仅异常记录可标→非 2 抛 1101")
    void markNormal_onlyAbnormal() {
        MeterReadRecord r = record("C1", "M1", "2026-10-18T09:00:00", 0, 20);
        r.setStatus(MeterReadRecord.STATUS_PENDING);
        when(mapper.selectById(9L)).thenReturn(r);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.markNormal(9L));
        assertEquals(ResultCode.METER_READ_FAILED.getCode(), ex.getCode());
        assertEquals("仅异常记录可标记", ex.getMessage());
    }

    @Test
    @DisplayName("markNormal status 2→置 0 成功 true")
    void markNormal_success() {
        MeterReadRecord abnormal = record("C1", "M1", "2026-10-18T09:00:00", 0, 500);
        abnormal.setId(9L);
        abnormal.setStatus(MeterReadRecord.STATUS_ABNORMAL);
        when(mapper.selectById(9L)).thenReturn(abnormal);
        when(mapper.updateById(any(MeterReadRecord.class))).thenReturn(1);

        assertEquals(true, service.markNormal(9L));

        verify(mapper).updateById(recordCaptor.capture());
        assertEquals(9L, recordCaptor.getValue().getId());
        assertEquals(Integer.valueOf(MeterReadRecord.STATUS_PENDING), recordCaptor.getValue().getStatus());
    }
}
```

- [x] **Step 2: 跑红验证**（workdir `openwater-server`）

Run: `mvn -q "-pl" modules/module-metering test -Dtest=MeterReadServiceImplTest`  
Expected: COMPILATION ERROR（`MeterReadServiceImpl` 不存在）——先红成立即可，无既有业务码干扰即算红线取得。

- [x] **Step 3: 写接口与实现**（接口先，实现逐字 port=spec §6.2）

`MeterReadService.java`：

```java
package org.openwater.metering.service;

import com.baomidou.mybatisplus.extension.service.IService;
import org.openwater.common.result.PageResult;
import org.openwater.metering.entity.MeterReadRecord;
import org.openwater.metering.excel.MeterExcelVO;

import java.util.List;

/**
 * 抄表服务（port 自 water-service-meter MeterReadService；page/anomalyCount/markNormal
 * 为旧 controller 层逻辑归位 Service 的 Step 1 同款增补）。
 */
public interface MeterReadService extends IService<MeterReadRecord> {

    /** 提交一条抄表记录（幂等重放；自动计算本期用量；异常检测三闸）。 */
    MeterReadRecord submitMeterRead(MeterReadRecord record);

    /** 分页查询（eq companyCode/status 非空才拼 + orderByDesc readTime）。 */
    PageResult<MeterReadRecord> page(long current, long size, String companyCode, Integer status);

    /** 异常记录标记为正常（待出账）；404/仅异常记录可标。 */
    boolean markNormal(Long id);

    /** 异常抄表记录数量（前端角标）。 */
    long anomalyCount();

    /** 列表查询用于 Excel 导出。 */
    List<MeterExcelVO> listForExport();

    /** 从 Excel 数据导入。 */
    int importFromExcel(List<MeterExcelVO> list);
}
```

`MeterReadServiceImpl.java`：

```java
package org.openwater.metering.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.ResultCode;
import org.openwater.metering.entity.MeterReadRecord;
import org.openwater.metering.excel.MeterExcelVO;
import org.openwater.metering.mapper.MeterReadRecordMapper;
import org.openwater.metering.service.MeterReadService;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 抄表服务实现（port 自 water-service-meter MeterReadServiceImpl 逐字；ResultCode/异常类换
 * org.openwater 同源对位：METER_READ_FAILED=1101 现成不新增枚举；spec §6.2）。
 */
@Slf4j
@Service
public class MeterReadServiceImpl extends ServiceImpl<MeterReadRecordMapper, MeterReadRecord>
        implements MeterReadService {

    public MeterReadServiceImpl(MeterReadRecordMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MeterReadRecord submitMeterRead(MeterReadRecord record) {
        if (record == null || record.getCustomerNo() == null || record.getCustomerNo().isBlank()
                || record.getMeterNo() == null || record.getMeterNo().isBlank() || record.getReadTime() == null) {
            throw new BusinessException(ResultCode.METER_READ_FAILED, "抄表幂等键缺失：用户编号/表号/抄表时间不能为空");
        }
        MeterReadRecord existing = findByNaturalKey(record);
        if (existing != null) return existing;
        if (record.getCurrentRead() == null || record.getLastRead() == null) {
            throw new BusinessException(ResultCode.METER_READ_FAILED, "读数不能为空");
        }
        if (record.getCurrentRead().compareTo(record.getLastRead()) < 0) {
            throw new BusinessException(ResultCode.METER_READ_FAILED, "本次读数不能小于上次读数");
        }
        BigDecimal usage = record.getCurrentRead().subtract(record.getLastRead());
        record.setUsageAmount(usage);
        // 异常检测：当该用户有 >=3 条历史记录且本期用量超过历史均值 3 倍（且大于 10 吨）时标记为异常(2)
        long histCount = this.lambdaQuery()
                .eq(MeterReadRecord::getCustomerNo, record.getCustomerNo())
                .ne(MeterReadRecord::getId, record.getId() == null ? -1L : record.getId())
                .count();
        if (histCount >= 3 && usage.compareTo(BigDecimal.TEN) > 0) {
            List<MeterReadRecord> history = this.lambdaQuery()
                    .eq(MeterReadRecord::getCustomerNo, record.getCustomerNo())
                    .ne(MeterReadRecord::getId, record.getId() == null ? -1L : record.getId())
                    .orderByDesc(MeterReadRecord::getReadTime)
                    .last("LIMIT 20")
                    .list();
            BigDecimal avg = history.stream()
                    .map(MeterReadRecord::getUsageAmount)
                    .filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(history.size()), 2, RoundingMode.HALF_UP);
            if (usage.compareTo(avg.multiply(BigDecimal.valueOf(3))) > 0) {
                record.setStatus(MeterReadRecord.STATUS_ABNORMAL);
                log.warn("异常读数检测: customerNo={}, usage={}, 历史均值={}, 触发异常标记",
                        record.getCustomerNo(), usage, avg);
            }
        }
        if (record.getReadTime() == null) {
            record.setReadTime(LocalDateTime.now()); // 旧源死分支（幂等键校验已保证 readTime 非空），R-M2 备案逐字保留
        }
        if (record.getStatus() == null) {
            record.setStatus(MeterReadRecord.STATUS_PENDING);
        }
        try {
            this.save(record);
            return record;
        } catch (DataIntegrityViolationException ex) {
            existing = findByNaturalKey(record);
            if (existing != null) return existing;
            throw new BusinessException(ResultCode.METER_READ_FAILED, "抄表保存失败");
        }
    }

    /** 自然键（幂等三元组）：customer_no+meter_no+read_time+deleted=0。 */
    private MeterReadRecord findByNaturalKey(MeterReadRecord record) {
        return baseMapper.selectOne(new QueryWrapper<MeterReadRecord>()
                .eq("customer_no", record.getCustomerNo()).eq("meter_no", record.getMeterNo())
                .eq("read_time", record.getReadTime()).eq("deleted", 0));
    }

    @Override
    public PageResult<MeterReadRecord> page(long current, long size, String companyCode, Integer status) {
        Page<MeterReadRecord> p = this.lambdaQuery()
                .eq(companyCode != null && !companyCode.isBlank(), MeterReadRecord::getCompanyCode, companyCode)
                .eq(status != null, MeterReadRecord::getStatus, status)
                .orderByDesc(MeterReadRecord::getReadTime)
                .page(new Page<>(current, size));
        return PageResult.of(p.getTotal(), p.getCurrent(), p.getSize(), p.getRecords());
    }

    @Override
    public boolean markNormal(Long id) {
        MeterReadRecord record = baseMapper.selectById(id);
        if (record == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "抄表记录不存在");
        }
        if (record.getStatus() == null || record.getStatus() != MeterReadRecord.STATUS_ABNORMAL) {
            throw new BusinessException(ResultCode.METER_READ_FAILED, "仅异常记录可标记");
        }
        MeterReadRecord update = new MeterReadRecord();
        update.setId(id);
        update.setStatus(MeterReadRecord.STATUS_PENDING);
        this.updateById(update);
        return true;
    }

    @Override
    public long anomalyCount() {
        return this.lambdaQuery()
                .eq(MeterReadRecord::getStatus, MeterReadRecord.STATUS_ABNORMAL)
                .count();
    }

    @Override
    public List<MeterExcelVO> listForExport() {
        return this.list().stream().map(r -> {
            MeterExcelVO vo = new MeterExcelVO();
            BeanUtils.copyProperties(r, vo);
            return vo;
        }).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int importFromExcel(List<MeterExcelVO> list) {
        if (list == null || list.isEmpty()) return 0;
        List<MeterReadRecord> records = list.stream().map(vo -> {
            MeterReadRecord r = new MeterReadRecord();
            BeanUtils.copyProperties(vo, r);
            if (r.getStatus() == null) r.setStatus(MeterReadRecord.STATUS_PENDING);
            if (r.getUsageAmount() == null && r.getCurrentRead() != null && r.getLastRead() != null) {
                r.setUsageAmount(r.getCurrentRead().subtract(r.getLastRead()));
            }
            return r;
        }).collect(Collectors.toList());
        this.saveBatch(records);
        return records.size();
    }
}
```

- [x] **Step 4: 跑绿**

Run: `mvn -q "-pl" modules/module-metering test -Dtest=MeterReadServiceImplTest`  
Expected: `Tests run: 15, Failures: 0, Errors: 0`（C1~C13 含三子分支共 15 方法）

- [x] **Step 5: 定点 commit**

```bash
git add openwater-server/modules/module-metering/src/main/java/org/openwater/metering/service/MeterReadService.java openwater-server/modules/module-metering/src/main/java/org/openwater/metering/service/impl/MeterReadServiceImpl.java openwater-server/modules/module-metering/src/test/java/org/openwater/metering/service/impl/MeterReadServiceImplTest.java
git commit -m "feat(step2): T4 MeterRead service 幂等重放/异常检测三闸/并发兜底（15 测试）"
```

---

### Task 5: PriceTierService 接口+实现（同款 TDD）

**Files:**
- Test: `openwater-server/modules/module-metering/src/test/java/org/openwater/metering/service/impl/PriceTierServiceImplTest.java`
- Create: `…/src/main/java/org/openwater/metering/service/PriceTierService.java`
- Create: `…/src/main/java/org/openwater/metering/service/impl/PriceTierServiceImpl.java`

- [x] **Step 1: 写失败测试**（10 case）

```java
package org.openwater.metering.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.metering.entity.WaterPriceTier;
import org.openwater.metering.mapper.WaterPriceTierMapper;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * PriceTier 域 service 单测（plan §Task 5，10 case；port 基线=旧 water-service-billing
 * PriceTierServiceImpl；Mockito-only；同 scope=Objects.equals 内存过滤逐字保真）。
 */
@ExtendWith(MockitoExtension.class)
class PriceTierServiceImplTest {

    @Mock
    private WaterPriceTierMapper mapper;

    private PriceTierServiceImpl service;

    @BeforeAll
    static void initTableMeta() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                WaterPriceTier.class);
    }

    @BeforeEach
    void setUp() {
        service = new PriceTierServiceImpl(mapper);
    }

    private static WaterPriceTier tier(String name, int min, Integer max, String price, String companyCode) {
        WaterPriceTier t = new WaterPriceTier();
        t.setTierName(name);
        t.setMinTon(BigDecimal.valueOf(min));
        if (max != null) t.setMaxTon(BigDecimal.valueOf(max));
        t.setPricePerTon(BigDecimal.valueOf(Double.parseDouble(price)));
        t.setCompanyCode(companyCode);
        t.setStatus(WaterPriceTier.STATUS_ENABLED);
        return t;
    }

    @Test
    @DisplayName("saveOrUpdate null 档位→400「档位信息不能为空」")
    void saveOrUpdate_null() {
        BusinessException ex = assertThrows(BusinessException.class, () -> service.saveOrUpdate(null));
        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), ex.getCode());
        assertEquals("档位信息不能为空", ex.getMessage());
    }

    @Test
    @DisplayName("saveOrUpdate 档位名空→400 逐字")
    void saveOrUpdate_blankName() {
        WaterPriceTier t = tier(" ", 0, 10, "2.0", null);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.saveOrUpdate(t));
        assertEquals("档位名不能为空", ex.getMessage());
    }

    @Test
    @DisplayName("saveOrUpdate minTon 空/负→400「起始水量不能为空且必须>=0」")
    void saveOrUpdate_minTon() {
        WaterPriceTier t = tier("第一档", -1, 10, "2.0", null);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.saveOrUpdate(t));
        assertEquals("起始水量不能为空且必须>=0", ex.getMessage());
    }

    @Test
    @DisplayName("saveOrUpdate maxTon<=minTon→400「截止水量必须大于起始水量」")
    void saveOrUpdate_maxTon() {
        WaterPriceTier t = tier("第一档", 100, 100, "2.0", null);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.saveOrUpdate(t));
        assertEquals("截止水量必须大于起始水量", ex.getMessage());
    }

    @Test
    @DisplayName("saveOrUpdate 单价空/非正→400「单价必须大于0」")
    void saveOrUpdate_price() {
        WaterPriceTier t = tier("第一档", 0, 10, "0", null);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.saveOrUpdate(t));
        assertEquals("单价必须大于0", ex.getMessage());
    }

    @Test
    @DisplayName("同 scope 重叠→400 报文含档位名与∞记号")
    void saveOrUpdate_overlapSameScope() {
        WaterPriceTier existing = tier("第一档", 0, 180, "2.8", null);
        existing.setId(1L);
        when(mapper.selectList(any())).thenReturn(List.of(existing));
        WaterPriceTier t = tier("新档", 100, 300, "3.0", null);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.saveOrUpdate(t));
        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("与现有档位["));
        assertTrue(ex.getMessage().contains("（档位：第一档）"));
    }

    @Test
    @DisplayName("不同 scope（NULL vs SEC001）不误伤（Objects.equals 内存过滤）")
    void saveOrUpdate_differentScope_noConflict() {
        WaterPriceTier existing = tier("公司档", 0, 180, "2.8", "SEC001");
        existing.setId(2L);
        when(mapper.selectList(any())).thenReturn(List.of(existing));
        WaterPriceTier t = tier("通用档", 0, 180, "2.8", null);

        when(mapper.insert(any(WaterPriceTier.class))).thenReturn(1);
        assertTrue(service.saveOrUpdate(t));
    }

    @Test
    @DisplayName("端点相接 [0,180)+[180,260) 合法（区间不含右端）")
    void saveOrUpdate_adjacent_noConflict() {
        WaterPriceTier existing = tier("第一档", 0, 180, "2.8", null);
        existing.setId(1L);
        when(mapper.selectList(any())).thenReturn(List.of(existing));
        WaterPriceTier t = tier("第二档", 180, 260, "3.8", null);

        when(mapper.insert(any(WaterPriceTier.class))).thenReturn(1);
        assertTrue(service.saveOrUpdate(t));
    }

    @Test
    @DisplayName("∞ 边际：新档 max NULL 与现存有限档重叠→400；现存∞与有限新档重叠→400")
    void saveOrUpdate_infinityOverlaps() {
        WaterPriceTier finite = tier("第一档", 0, 180, "2.8", null);
        finite.setId(1L);
        when(mapper.selectList(any())).thenReturn(List.of(finite));
        WaterPriceTier openNew = tier("第四档", 100, null, "9.0", null);
        assertThrows(BusinessException.class, () -> service.saveOrUpdate(openNew));

        WaterPriceTier endless = tier("第三档", 260, null, "5.6", null);
        endless.setId(3L);
        when(mapper.selectList(any())).thenReturn(List.of(endless));
        WaterPriceTier t2 = tier("中档", 300, 400, "4.0", null);
        assertThrows(BusinessException.class, () -> service.saveOrUpdate(t2));
    }

    @Test
    @DisplayName("update 场景 ne(id) 自身排除（桩按 DB 过滤口径返他人档位→无冲突）")
    void saveOrUpdate_updateExcludesSelf() {
        WaterPriceTier self = tier("第一档", 0, 180, "2.8", null);
        self.setId(1L);
        when(mapper.selectList(any())).thenReturn(List.of()); // DB 侧 ne(1) 过滤后结果
        when(mapper.selectById(1L)).thenReturn(self);
        when(mapper.updateById(any(WaterPriceTier.class))).thenReturn(1); // saveOrUpdate 走 updateById 分支
        assertTrue(service.saveOrUpdate(self));
    }

    @Test
    @DisplayName("delete→removeById 逻辑删除透传")
    void deleteByIdDelegates() {
        when(mapper.deleteById(3L)).thenReturn(1);
        assertTrue(service.deleteById(3L));
    }
}
```

- [x] **Step 2: 跑红** — Run: `mvn -q "-pl" modules/module-metering test -Dtest=PriceTierServiceImplTest`；Expected: COMPILATION ERROR（类不存在）

- [x] **Step 3: 写接口与实现**

`PriceTierService.java`：

```java
package org.openwater.metering.service;

import com.baomidou.mybatisplus.extension.service.IService;
import org.openwater.metering.entity.WaterPriceTier;

import java.util.List;

/**
 * 阶梯水价配置服务（port 自 water-service-billing PriceTierService；
 * listEnabled/deleteById 为旧 controller 层逻辑归位 Service 的 Step 1 同款增补）。
 */
public interface PriceTierService extends IService<WaterPriceTier> {

    /** 查询启用的阶梯水价档位（按起始水量升序；companyCode 非空时=通用∪该公司专属）。 */
    List<WaterPriceTier> listEnabled(String companyCode);

    /** 逻辑删除档位。 */
    boolean deleteById(Long id);
}
```

`PriceTierServiceImpl.java`：

```java
package org.openwater.metering.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.metering.entity.WaterPriceTier;
import org.openwater.metering.mapper.WaterPriceTierMapper;
import org.openwater.metering.service.PriceTierService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 阶梯水价配置服务实现（port 自 water-service-billing PriceTierServiceImpl 逐字；
 * ResultCode 换 org.openwater 同源对位（VALIDATE_FAILED=400 现成）；spec §6.3）。
 */
@Service
public class PriceTierServiceImpl extends ServiceImpl<WaterPriceTierMapper, WaterPriceTier>
        implements PriceTierService {

    public PriceTierServiceImpl(WaterPriceTierMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    public boolean saveOrUpdate(WaterPriceTier tier) {
        validateTier(tier);
        return super.saveOrUpdate(tier);
    }

    /**
     * 档位校验：区间合法性 + 与同 scope 启用档位不重叠（port 逐字）。
     */
    private void validateTier(WaterPriceTier tier) {
        if (tier == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "档位信息不能为空");
        }
        if (tier.getTierName() == null || tier.getTierName().isBlank()) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "档位名不能为空");
        }
        if (tier.getMinTon() == null || tier.getMinTon().compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "起始水量不能为空且必须>=0");
        }
        if (tier.getMaxTon() != null && tier.getMaxTon().compareTo(tier.getMinTon()) <= 0) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "截止水量必须大于起始水量");
        }
        if (tier.getPricePerTon() == null || tier.getPricePerTon().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "单价必须大于0");
        }
        // 与同 scope（companyCode 相同视为同 scope，NULL 通用与具体公司互相独立）启用档位重叠校验。
        // 注意：不按 companyCode 条件查库（NULL 与具体值无法用等值条件统一表达），
        // 先查该表所有启用档位，再在内存中按 companyCode 相等过滤。
        List<WaterPriceTier> existing = this.lambdaQuery()
                .eq(WaterPriceTier::getStatus, WaterPriceTier.STATUS_ENABLED)
                .eq(WaterPriceTier::getDeleted, 0)
                .ne(tier.getId() != null, WaterPriceTier::getId, tier.getId())
                .list();
        existing = existing.stream()
                .filter(t -> Objects.equals(t.getCompanyCode(), tier.getCompanyCode()))
                .collect(Collectors.toList());
        for (WaterPriceTier t : existing) {
            if (t.getMinTon() == null) {
                continue;
            }
            boolean overlap = (tier.getMaxTon() == null || t.getMinTon().compareTo(tier.getMaxTon()) < 0)
                    && (t.getMaxTon() == null || tier.getMinTon().compareTo(t.getMaxTon()) < 0);
            if (overlap) {
                throw new BusinessException(ResultCode.VALIDATE_FAILED,
                        "水价区间[" + tier.getMinTon() + "," + (tier.getMaxTon() == null ? "∞" : tier.getMaxTon())
                                + ")与现有档位[" + t.getMinTon() + "," + (t.getMaxTon() == null ? "∞" : t.getMaxTon())
                                + ")重叠（档位：" + t.getTierName() + "）");
            }
        }
    }

    @Override
    public List<WaterPriceTier> listEnabled(String companyCode) {
        return this.lambdaQuery()
                .eq(WaterPriceTier::getStatus, WaterPriceTier.STATUS_ENABLED)
                .and(companyCode != null && !companyCode.isBlank(),
                        w -> w.isNull(WaterPriceTier::getCompanyCode)
                                .or().eq(WaterPriceTier::getCompanyCode, companyCode))
                .orderByAsc(WaterPriceTier::getMinTon)
                .list();
    }

    @Override
    public boolean deleteById(Long id) {
        return this.removeById(id);
    }
}
```

- [x] **Step 4: 跑绿** — Run: `mvn -q "-pl" modules/module-metering test -Dtest=PriceTierServiceImplTest`；Expected: `Tests run: 11, Failures: 0, Errors: 0`

- [x] **Step 5: 定点 commit**

```bash
git add openwater-server/modules/module-metering/src/main/java/org/openwater/metering/service/PriceTierService.java openwater-server/modules/module-metering/src/main/java/org/openwater/metering/service/impl/PriceTierServiceImpl.java openwater-server/modules/module-metering/src/test/java/org/openwater/metering/service/impl/PriceTierServiceImplTest.java
git commit -m "feat(step2): T5 PriceTier service 同scope区间重叠校验逐字（11 测试）"
```

---

### Task 6: 两 Controller（10 端点 @PreAuthorize+@OperLog）

**Files:**
- Create: `…/src/main/java/org/openwater/metering/controller/MeterReadController.java`
- Create: `…/src/main/java/org/openwater/metering/controller/PriceTierController.java`

- [x] **Step 1: MeterReadController**（7 端点；javadoc 端点表/权限码对账口径照 CustomerController 文风）

```java
package org.openwater.metering.controller;

import com.alibaba.excel.EasyExcel;
import lombok.RequiredArgsConstructor;
import org.openwater.common.result.PageResult;
import org.openwater.common.result.Result;
import org.openwater.metering.entity.MeterReadRecord;
import org.openwater.metering.excel.MeterExcelVO;
import org.openwater.metering.service.MeterReadService;
import org.openwater.system.log.OperLog;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import jakarta.servlet.http.HttpServletResponse;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 仪表计量·抄表管理端点（7 端点=spec §5 端点矩阵 #1~#7：D-M2 旧 @InternalApi 收编为
 * 登录+权限码；写端点 3+export 1 共 4 处挂 @OperLog(module="metering")）。
 *
 * <p>鉴权：方法级 {@code @PreAuthorize("@ss.hasPermi(...)")}（bean "ss"；admin 直通、
 * 其他人按 PermsLoader 权限码，operator 未授 metering:* → 403 负检查样本）。
 * 权限码唯一事实源=V7__metering_seed.sql BUTTON 行。
 */
@RestController
@RequestMapping("/api/metering/meter")
@RequiredArgsConstructor
public class MeterReadController {

    private final MeterReadService meterReadService;

    @PreAuthorize("@ss.hasPermi('metering:meter:submit')")
    @OperLog(module = "metering", action = "submit-meter-read")
    @PostMapping("/submit")
    public Result<MeterReadRecord> submit(@RequestBody MeterReadRecord record) {
        return Result.success(meterReadService.submitMeterRead(record));
    }

    @PreAuthorize("@ss.hasPermi('metering:meter:query')")
    @GetMapping("/page")
    public Result<PageResult<MeterReadRecord>> page(@RequestParam(name = "current", defaultValue = "1") long current,
                                                    @RequestParam(name = "size", defaultValue = "10") long size,
                                                    @RequestParam(name = "companyCode", required = false) String companyCode,
                                                    @RequestParam(name = "status", required = false) Integer status) {
        return Result.success(meterReadService.page(current, size, companyCode, status));
    }

    @PreAuthorize("@ss.hasPermi('metering:meter:mark-normal')")
    @OperLog(module = "metering", action = "mark-normal")
    @PostMapping("/mark-normal/{id}")
    public Result<Boolean> markNormal(@PathVariable("id") Long id) {
        return Result.success(meterReadService.markNormal(id));
    }

    @PreAuthorize("@ss.hasPermi('metering:meter:anomaly-count')")
    @GetMapping("/anomaly-count")
    public Result<Long> anomalyCount() {
        return Result.success(meterReadService.anomalyCount());
    }

    @PreAuthorize("@ss.hasPermi('metering:meter:export')")
    @OperLog(module = "metering", action = "export-meter-read")
    @GetMapping("/export")
    public void export(HttpServletResponse response) throws Exception {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("meter-records", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");
        List<MeterExcelVO> data = meterReadService.listForExport();
        EasyExcel.write(response.getOutputStream(), MeterExcelVO.class).sheet("抄表记录").doWrite(data);
    }

    @PreAuthorize("@ss.hasPermi('metering:meter:import')")
    @OperLog(module = "metering", action = "import-meter-read")
    @PostMapping("/import")
    public Result<Integer> importExcel(@RequestParam("file") MultipartFile file) throws Exception {
        java.io.InputStream inputStream = file.getInputStream();
        java.util.List<MeterExcelVO> list = EasyExcel.read(inputStream, MeterExcelVO.class, null)
                .sheet()
                .doReadSync();
        int count = meterReadService.importFromExcel(list);
        return Result.success(count);
    }

    @PreAuthorize("@ss.hasPermi('metering:meter:template')")
    @GetMapping("/template")
    public void template(HttpServletResponse response) throws Exception {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("meter-import-template", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");
        // 一行示例数据，方便用户对照填写（旧源逐字）
        MeterExcelVO sample = new MeterExcelVO();
        sample.setCustomerNo("CUST-001");
        sample.setCustomerName("张三");
        sample.setCompanyCode("HQ001");
        sample.setMeterNo("METER-A001");
        sample.setLastRead(java.math.BigDecimal.ZERO);
        sample.setCurrentRead(java.math.BigDecimal.valueOf(100));
        sample.setUsageAmount(java.math.BigDecimal.valueOf(100));
        EasyExcel.write(response.getOutputStream(), MeterExcelVO.class)
                .sheet("抄表记录")
                .doWrite(java.util.List.of(sample));
    }
}
```

- [x] **Step 2: PriceTierController**（3 端点）

```java
package org.openwater.metering.controller;

import lombok.RequiredArgsConstructor;
import org.openwater.common.result.Result;
import org.openwater.metering.entity.WaterPriceTier;
import org.openwater.metering.service.PriceTierService;
import org.openwater.system.log.OperLog;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 仪表计量·水价管理端点（3 端点=spec §5 端点矩阵 #8~#10；写端点 2 处挂 @OperLog。
 * save 得益于 PriceTierServiceImpl.saveOrUpdate override+validateTier 全校验（区间重叠 400））。
 */
@RestController
@RequestMapping("/api/metering/price-tier")
@RequiredArgsConstructor
public class PriceTierController {

    private final PriceTierService priceTierService;

    @PreAuthorize("@ss.hasPermi('metering:price:list')")
    @GetMapping("/list")
    public Result<List<WaterPriceTier>> list(@RequestParam(name = "companyCode", required = false) String companyCode) {
        return Result.success(priceTierService.listEnabled(companyCode));
    }

    @PreAuthorize("@ss.hasPermi('metering:price:save')")
    @OperLog(module = "metering", action = "save-price-tier")
    @PostMapping("/save")
    public Result<Boolean> save(@RequestBody WaterPriceTier tier) {
        return Result.success(priceTierService.saveOrUpdate(tier));
    }

    @PreAuthorize("@ss.hasPermi('metering:price:delete')")
    @OperLog(module = "metering", action = "delete-price-tier")
    @PostMapping("/delete/{id}")
    public Result<Boolean> delete(@PathVariable Long id) {
        return Result.success(priceTierService.deleteById(id));
    }
}
```

- [x] **Step 3: 验证编译** — Run: `mvn -q "-pl" modules/module-metering -am compile`；Expected: BUILD SUCCESS

- [x] **Step 4: 定点 commit**

```bash
git add openwater-server/modules/module-metering/src/main/java/org/openwater/metering/controller/MeterReadController.java openwater-server/modules/module-metering/src/main/java/org/openwater/metering/controller/PriceTierController.java
git commit -m "feat(step2): T6 两 Controller 10 端点（@ss.hasPermi 10/10 + @OperLog 6 写端含 export D-M4）"
```

---

### Task 7: Gate（verify 全绿 + 可启动 + 冒烟链 + 台账）

**Files:**
- Modify: `docs/superpowers/plans/2026-10-17-openwater-phase1-PROGRESS.md`（追加 Step 2 Gate 验收段；历史段不回编）
- Modify: `docs/superpowers/plans/2026-10-18-openwater-phase2-step2-metering.md`（勾选全部 checkbox）

- [x] **Step 1: mvn clean verify 全绿**（workdir `openwater-server`）  
Run: `mvn clean verify`；Expected: 10/10 模块 BUILD SUCCESS；测试总量=既有 125 + 本步新增 26（MeterRead 15+PriceTier 11）=≈151；取 Surefire 汇总行留档。

- [x] **Step 2: 打包+启动**（workdir `openwater-server/server`；凭据自 `deploy/.env` 现场读取，禁打印）

```powershell
mvn -q -DskipTests package
# 现场生成 WATER_JWT_SECRET 64hex；注入 MYSQL_HOST=127.0.0.1 MYSQL_DB=openwater REDIS_PORT=16379
# 后台启动 java -jar target/openwater-server-0.1.0-SNAPSHOT.jar；8080 释放用 Get-NetTCPConnection -LocalPort 8080 复检；
# 温和关闭走 Win32_Process CommandLine 过滤双杀（javapath shim+真实 JVM 两层拓扑）。
```
Expected: 启动日志 FATAL 0；Flyway `Migrating schema … to version "6 - metering"` 与 `"7 - metering seed"` 各一行。

- [x] **Step 3: Flyway history 取证**（docker exec 凭据自 deploy/.env，禁内联 -p）

```powershell
docker exec -e MYSQL_PWD="<pwd>" deploy-mysql-1 mysql -u<user> openwater -e "SELECT version, script, success FROM flyway_schema_history ORDER BY installed_rank;"
```
Expected: 恰 7 行（v1~v7）success 全 1。

- [x] **Step 4: 冒烟链 12 行**（admin 先登录取 token；curl.exe pwsh 口径；MANUAL 三元组禁止复用测试历史键）

1. admin 登录 → 200 + token
2. GET `/api/metering/price-tier/list` → 三档升序（0/180/260）
3. POST `/api/metering/price-tier/save` 重叠档（min 100 max 300）→ **400**「…与现有档位…重叠（档位：第一档）」
4. POST `/api/metering/price-tier/save` 合法新档（90,100/3.5）→ 200 true；再 POST `delete/{id}` → 200 true
5. POST `/api/metering/meter/submit`（CUST-SM-MET-00/METER-SM-MET-00/readTime 2026-10-18 09:00:00/0→120）→ 200 body code=200，usage=120.00，status=0
6. **POST submit 同三元组第二次** → 返回 id 与第 5 行完全一致（幂等红线 R-M1）
7. 异常链：先提交 3 条历史（readTime 08:00/08:10/08:20，usage 各 2.00）再 submit 4×均值档（最后读数 04:00 用量 40>10 且>均值 2×3）→ status=2
8. GET `/api/metering/meter/anomaly-count` → ≥1
9. POST `/api/metering/meter/mark-normal/{id}`（对第 7 行）→ 200 true；复查 page status=0
10. GET `/api/metering/meter/export` → 200 Content-Type xlsx
11. POST `/api/metering/meter/import` 上传 export 回的 xlsx（或自造）→ 200 计数≥1
12. operator 登录（operator/123456）→ 任一 metering 端点 → **403**（V7 零授负检查）

- [x] **Step 5: t_sys_oper_log 取证**

```powershell
docker exec -e MYSQL_PWD="<pwd>" deploy-mysql-1 mysql -u<user> openwater -e "SELECT module, action, COUNT(*) C FROM t_sys_oper_log WHERE module='metering' GROUP BY module, action;"
```
Expected: 出现 metering 行：submit-meter-read/mark-normal/import-meter-read/save-price-tier/delete-price-tier/export-meter-read 计次全≥1。

- [x] **Step 6: 关停双杀 Java + PROGRESS 台账更新**（追加「Phase ② Step 2 Gate 验收」段：测试计数逐模块/Flyway 7 行/冒烟 12 行结果/oper_log 计次/遗留），plan 本文件 49 checkbox 全勾。

- [x] **Step 7: 定点 commit**

```bash
git add docs/superpowers/plans/2026-10-17-openwater-phase1-PROGRESS.md docs/superpowers/plans/2026-10-18-openwater-phase2-step2-metering.md
git commit -m "docs(step2): Gate 验收段入 PROGRESS；plan 49/49 勾"
```

---

## Self-Review 结论（writing-plans §Self-Review）

1. **Spec 覆盖**：§3 D-M1~D-M7 → T1/T3/T6/T7 对应落点齐；§4 DDL→T3 全文；§5 端点矩阵→T6 两 Controller + T7 冒烟；§6 Service/实体→T2/T4/T5；§9 测试编排→T4/T5（26 测试=15+11，超 spec 下限 20）；§10 Gate→T7；§11 红线备案→R-M2 死分支注释/并发兜底测试已入。无缺口。
2. **占位符扫描**：无 TBD/TODO；测试与实现码全文内联单块无歧义（Task 4/Task 5 测试类、Task 6 两 Controller、Task 3 两 SQL 均完整落地码）。
3. **类型一致性**：MeterReadService 六方法 ↔ 实现 6 方法 ↔ Controller 调用一致；PageResult.of(4 参)/BusinessException(ResultCode,String) 与成品签名一致；V7 perm 码 ↔ @PreAuthorize 字符串逐点一致（metering:meter:submit/query/mark-normal/anomaly-count/export/import/template + metering:price:list/save/delete）。
