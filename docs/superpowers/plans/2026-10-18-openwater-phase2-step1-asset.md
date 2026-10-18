# OpenWater Phase ② Step 1 · module-asset（客户 + 水表 + 表务）Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 忠实移植旧水务资产域——四表（t_customer/t_meter_info/t_meter_change/t_customer_apply）+ 三 Service + 两 Controller（路由 `/api/asset/**`）+ V4/V5 迁移 + 权限树种子，Gate 冒烟链「建客户→建表→换表→台账」。

**Architecture:** 新增 `openwater-server/modules/module-asset`（以 modules/module-system 为全部式样模板：实体/Mapper/DTO record/Controller/@ss.hasPermi/@OperLog/Result 包装/Mockito 测试形态）；基列统一五件套继承 MpBaseEntity（D-A1）；业务逻辑逐字 port 自 water-data-center（适配点见 spec §4）。

**Tech Stack:** Spring Boot 3.2 / MyBatis-Plus 3.5.7 / Flyway / JUnit5+Mockito（strict stubs）/ OpenWater ResultCode+BusinessException / starter-web+starter-security+starter-data+starter-cache。

**规约来源（必读）:** `docs/superpowers/specs/2026-10-18-openwater-phase2-step1-asset.md`（spec，本计划的唯一设计真相）+ `docs/superpowers/plans/2026-10-17-openwater-phase1-PROGRESS.md`（台账）。

**执行纪律（沿用 Step 0，违者即 FAIL）：**
1. 严禁 `git add -A`/`git add .`——只定点 add 本任务清单文件，commit 前 `git status --short` 复核 staged 集合，commit 后复核清零。
2. V1/V2/V3 迁移文件冻结零触碰（V2__seed.sql 可只读取证菜单行式样/种子密码注释）。
3. deploy/.env 与凭据零打印；docker 仅查询/只读 exec。
4. mvn 命令一律在 `D:\shuiwu\openwater-server` 下执行；pwsh 下 `-pl` 参数加引号。
5. 测试禁真 Redis/DB/HTTP（Mockito-only；SecurityContext 用 ThreadLocal 注入后 clearContext）。
6. 每 Task 独立 commit（代码一笔 + docs 留痕一笔）；TDD 红→绿必须实录（exit code + surefire 数字 + 关键断言原文）。
7. 新 agent 零旧对话上下文；报告 A~E 格式 + `RESPONSE: DONE/PASS/FAIL`。
8. 端口移植基线：**旧源文件为准逐字 port**（`water-supply-platform/water-data-center/src/main/java/**`），仅按 spec §4 适配点改写（BusinessException/ResultCode/SecurityContext/分页骨架/DTO record）。禁止语义漂移；发现计划外必需改动一律 B 段申报。

**基线：** HEAD=`eff087a`（spec commit），`mvn clean verify` 基线 100/100（common 33/security 20/cache 7/web 9/data 3/module-system 28）。

---

## File Map（全 Task 宏观）

```
openwater-server/pom.xml                                        # T1 mod
openwater-server/modules/module-asset/pom.xml                   # T1 new（module-system pom 复制改名）
openwater-server/server/pom.xml                                 # T1 mod
openwater-server/modules/module-asset/src/main/java/org/openwater/asset/
  entity/{Customer,MeterInfo,MeterChange,CustomerApply}.java    # T2
  mapper/{CustomerMapper,MeterInfoMapper,MeterChangeMapper,CustomerApplyMapper}.java  # T2
  dto/{CustomerSaveRequest,CustomerUpdateRequest,MeterSaveRequest,MeterUpdateRequest,
       MeterChangeRequest,CustomerApplyCreateRequest,ApplyAuditRequest}.java        # T4/T5/T6
  service/{CustomerService,MeterInfoService,CustomerApplyService}.java               # T4~T6
  service/impl/{CustomerServiceImpl,MeterInfoServiceImpl,CustomerApplyServiceImpl}.java
  controller/{CustomerController,MeterInfoController}.java      # T7
openwater-server/server/src/main/resources/db/migration/
  V4__asset.sql、V5__asset_menu_seed.sql                        # T3
src/test/java/org/openwater/asset/service/impl/
  CustomerServiceImplTest / CustomerApplyServiceImplTest / MeterInfoServiceImplTest   # T4~T6
```

---

### Task 1: 模块骨架与 pom 接线

**Files:**
- Modify: `openwater-server/pom.xml`（<modules> 与 <dependencyManagement> 两处）
- Create: `openwater-server/modules/module-asset/pom.xml`（复制 module-system pom 全文，仅改两点）
- Modify: `openwater-server/server/pom.xml`（<dependencies> 加一行）

- [x] **Step 1:** 复制 `modules/module-system/pom.xml` → `modules/module-asset/pom.xml`，仅改 `<artifactId>openwater-module-system</artifactId>` → `<artifactId>openwater-module-asset</artifactId>` 与 `<name>OpenWater :: Modules :: Asset</name>`，其余依赖原样保留。
- [x] **Step 2:** 根 `openwater-server/pom.xml`：`<modules>` 列表追加 `<module>module-asset</module>`（与既有 module-system 同级）；`<dependencyManagement>` 追加（属性/坐标照复制区域内 module-system 条目的写法——version 用 `${project.version}`）：
```xml
                <dependency>
                    <groupId>org.openwater</groupId>
                    <artifactId>openwater-module-asset</artifactId>
                    <version>${project.version}</version>
                </dependency>
```
- [x] **Step 3:** `openwater-server/server/pom.xml` 的 `<dependencies>` 加：
```xml
        <dependency>
            <groupId>org.openwater</groupId>
            <artifactId>openwater-module-asset</artifactId>
        </dependency>
```
- [x] **Step 4:** `mvn clean compile "-pl" "modules/module-asset" "-am" "-q"` → EXIT=0（空模块可编过）。
- [x] **Step 5:** 定点 add 恰 3 文件 → commit `feat(asset): 模块骨架与 pom 接线 (module-system 模板)`。

### Task 2: 四实体 + 四 Mapper（基列统一 MpBaseEntity）

**Files:**
- Create: entity 4 + mapper 4（路径见 File Map）

**式样基准：** 打开 `modules/module-system/src/main/java/org/openwater/system/entity/SysUser.java`——逐处照抄它的 import 面（MpBaseEntity 的 import 路径、`com.baomidou.mybatisplus.annotation.*` 用法、@TableName/@TableId/@TableLogic 声明形态）。实体**不重复声明** id/createTime/updateTime/deleted/version（基列全部继承自 MpBaseEntity）。

- [ ] **Step 1:** 实体四个（业务字段+注释取 spec §2，常量照 spec §3 枚举字面）：

```java
package org.openwater.asset.entity;

// import 行以 module-system SysUser.java 为准（MpBaseEntity 同包引用）

@TableName("t_customer")
public class Customer extends MpBaseEntity {
    /** 客户状态：0正常 1暂停 2销户 */
    public static final int STATUS_NORMAL = 0;
    public static final int STATUS_SUSPENDED = 1;
    public static final int STATUS_CLOSED = 2;

    /** 客户编号（业务键，uk_customer_no） */
    private String customerNo;
    private String customerName;
    private String phone;
    private String address;
    /** 1居民 2单位 */
    private Integer customerType;
    /** 1居民生活 2非居民 3特种 */
    private Integer waterUseType;
    private String companyCode;
    /** 0正常 1暂停 2销户（与 sys 域 1启用/0停用 语义相反，忠实旧仓） */
    private Integer status;
    private String remark;
    /** 无自动填充（spec §1 决策） */
    private Long createBy;
    /** 无自动填充 */
    private Long updateBy;
    // getter/setter 全套（样式照 SysUser——若 SysUser 用 Lombok @Data，则本实体同用 @Data）
}
```

```java
package org.openwater.asset.entity;

@TableName("t_meter_info")
public class MeterInfo extends MpBaseEntity {
    /** 表状态：0在用 1停用 2故障 3已拆除 4已报废 */
    public static final int ST_IN_USE = 0;
    public static final int ST_SUSPENDED = 1;
    public static final int ST_FAULT = 2;
    public static final int ST_REMOVED = 3;
    public static final int ST_SCRAPPED = 4;

    private String meterNo;
    private String meterModel;
    private String manufacturer;
    private String caliber;
    /** java.time.LocalDate；DB DATE */
    private LocalDate installDate;
    private String installAddress;
    private String customerNo;
    private String companyCode;
    private Integer status;
    private String remark;
    private Long createBy;
    private Long updateBy;
}
```

```java
package org.openwater.asset.entity;

@TableName("t_meter_change")
public class MeterChange extends MpBaseEntity {
    /** 动作：1换表 2维修 3拆表 */
    public static final int TYPE_REPLACE = 1;
    public static final int TYPE_REPAIR = 2;
    public static final int TYPE_REMOVE = 3;

    private String oldMeterNo;
    private String newMeterNo;
    private String customerNo;
    private String companyCode;
    private Integer changeType;
    private String reason;
    /** 操作人（SecurityContext username，spec §1） */
    private String operator;
}
```

```java
package org.openwater.asset.entity;

@TableName("t_customer_apply")
public class CustomerApply extends MpBaseEntity {
    /** 类型：1过户 2销户 */
    public static final int TYPE_TRANSFER = 1;
    public static final int TYPE_CLOSE = 2;
    /** 状态：0待审核 1已通过 2已驳回 */
    public static final int ST_PENDING = 0;
    public static final int ST_APPROVED = 1;
    public static final int ST_REJECTED = 2;

    private String applyNo;
    private Long customerId;
    private String customerNo;
    private Integer applyType;
    private String oldOwner;
    private String newOwner;
    private String newPhone;
    private String reason;
    private Integer status;
    private String applicant;
    private String auditor;
    private String auditRemark;
    private LocalDate auditTime;   // 若旧实体为 Date/LocalDateTime 以旧为准申报
}
```

- [ ] **Step 2:** Mapper 四个（纯 BaseMapper，无手写 SQL）：

```java
package org.openwater.asset.mapper;

import org.openwater.asset.entity.Customer;

/** 客户 Mapper——无手写 SQL；逻辑删/乐观锁/审计字段由 MpBaseEntity 承担。唯一键 uk_customer_no。 */
public interface CustomerMapper extends BaseMapper<Customer> { }
```
（MeterInfo/MeterChange/CustomerApply 同构，javadoc 各备注唯一键与用途：MeterChange 存表务流水（无唯一键）；CustomerApply uk_apply_no + 状态索引 idx_status。）

- [ ] **Step 3:** `mvn clean compile "-pl" "modules/module-asset" "-am" "-q"` → EXIT=0。
- [ ] **Step 4:** 定点 add 恰 8 文件 → commit `feat(asset): 四实体与四 Mapper (基列统一 MpBaseEntity)`。

### Task 3: V4__asset.sql + V5__asset_menu_seed.sql

**Files:**
- Create: `openwater-server/server/src/main/resources/db/migration/V4__asset.sql`
- Create: `openwater-server/server/src/main/resources/db/migration/V5__asset_menu_seed.sql`

**注意：** 业务列的最终类型/长度/注释**以旧 `water-supply-platform/sql/upgrade-005-customer.sql`（t_customer）、`upgrade-006-meter-info.sql`（t_meter_info、t_meter_change）、t_customer_apply 的实际 SQL 文件全文为准逐字转录**（Upgrade-006 合表：meter 段照录 old 列；meter_change 段照录后追加 D-A1 基列）。基列段按下框统一插入每表。

- [ ] **Step 1:** 写 V4__asset.sql——首部注释：来源/决策（方案A+D-A1 基列加法/旧无外键沿用）；四表 CREATE TABLE，每表结构 = 业务列（旧文逐字）+ 统一基列：
```sql
-- 统一基列（D-A1：meter_change/apply 为加法补齐）
  id          BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time DATETIME NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
  deleted     TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
  version     INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
  PRIMARY KEY (id)
```
索引：t_customer `UNIQUE KEY uk_customer_no(customer_no)` + `KEY idx_customer_name(customer_name)` + `KEY idx_company_code(company_code)`；t_meter_info `UNIQUE KEY uk_meter_no(meter_no)` + `KEY idx_mi_customer_no(customer_no)` + `KEY idx_mi_company_code(company_code)`；t_meter_change `KEY idx_mc_customer_no(customer_no)`；t_customer_apply `UNIQUE KEY uk_apply_no(apply_no)` + `KEY idx_ca_customer_no(customer_no)` + `KEY idx_ca_status(status)`。**全库不写 FOREIGN KEY**（spec §3）。
- [ ] **Step 2:** 写 V5__asset_menu_seed.sql——先开只读样例 `V2__seed.sql` 的菜单行 INSERT 列序（列名/转义/时间戳/created-at 口径照抄）；插入 20 行：
  - 4500 DIR parent=0 资产管理；4510 MENU 4500 客户管理（路由 /asset/customer）；4520 MENU 4500 水表管理（/asset/meter）；4530 MENU 4500 表务台账（/asset/meter/changes）；
  - BUTTON 16 行（spec §6 id/名称/perm 清单：4511~4516 挂 4510 customer:* 6 个；4521~4527 挂 4520 meter:* 7 个；4531~4533 挂 4530 apply:* 3 个）；
  - `sys_role_menu`：role 2001(admin) × 20 行；operator(2002) 不授。
- [ ] **Step 3:** 自查 SQL：所有语句分号收尾；NOT NULL/DEFAULT 齐备；无外键；与 V2 种子列序对齐。`git status --short` 确认 V1/V2/V3 零改动。
- [ ] **Step 4:** 定点 add 恰 2 文件 → commit `feat(asset): V4__asset.sql + V5__asset_menu_seed.sql (表结构/权限树种子)`。（Flyway 实运验证归 Task 8 Gate。）

### Task 4: Customer 域（DTO + 测试 6 case + Impl port）

**Files:**
- Create: `dto/CustomerSaveRequest.java`、`dto/CustomerUpdateRequest.java`
- Create: `service/CustomerService.java`、`service/impl/CustomerServiceImpl.java`
- Create: `src/test/java/org/openwater/asset/service/impl/CustomerServiceImplTest.java`

**式样基准（测试）：** 照 `modules/module-system/src/test/java/org/openwater/system/service/impl/DictServiceImplTest.java`——@ExtendWith(MockitoExtension.class)或不加注解用 manual 构造（以该文件实际形态为准照抄），依赖 mock 用 `new CustomerServiceImpl(customerMapper, meterInfoMapper, meterChangeMapper, customerApplyMapper)` 构造注入。

**DTO 记录（record）：**
```java
/** 客户新建请求。 */
public record CustomerSaveRequest(String customerNo, String customerName, String phone,
        String address, Integer customerType, Integer waterUseType, String companyCode, String remark) { }
/** 客户更新请求（id 必填；字符串字段 hasText 口径，spec §4.1）。 */
public record CustomerUpdateRequest(Long id, String customerNo, String customerName, String phone,
        String address, Integer customerType, Integer waterUseType, String companyCode, String remark) { }
```

- [ ] **Step 1:** 写接口（6 方法：page/saveCustomer/updateCustomer/updateStatus(Long,Integer)/deleteCustomer(Long)/profile(Long)）。
- [ ] **Step 2:** 写测试 6 case（照下列表逐字落，断言双证=异常 message+code）：

| case | 断言 |
|---|---|
| saveRejectsDuplicateNo409 | customerMapper.selectCount 存根返 ≥1 → BusinessException `DATA_ALREADY_EXISTS`+`verify(insert, never)` |
| savePersistsNewCustomer | selectCount=0 → captor 验证 insert 实体字段全平射（customerNo/name/type 默认值 1/1、status=0） |
| updateAppliesProvidedValues | selectById 返实体 → updateById captor：hasText 覆写三字段、null 数值字段保留旧值 |
| updateRejectedWhenIdMissing400 | selectById 返 null → `DATA_NOT_FOUND`(404) |
| updateStatusAcceptedAndValidated | status=2 通过（captor=2）；status=3 → `VALIDATE_FAILED`(400)+`never` updateById |
| deleteLogicRemovesCustomer | deleteById 调用断言（逻辑删由 @TableLogic 承担） |

- [ ] **第 2b case：** profile 资产域段（本 case 归入本测试类第 7 个）：
```java
    @Test
    @DisplayName("profile 返回资产域四段（customer/meters/changes/applies），跨域段留 Java 注释占位")
    void profileReturnsAssetSections() {
        Customer c = new Customer(); c.setId(31L); c.setCustomerNo("C20260001");
        when(customerMapper.selectById(31L)).thenReturn(c);
        when(customerMapper.selectById(31L)).thenReturn(c);
        when(meterInfoMapper.selectList(any())).thenReturn(List.of());
        when(meterChangeMapper.selectList(any())).thenReturn(List.of());
        when(customerApplyMapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> profile = service.profile(31L);

        assertTrue(profile.containsKey("customer"));
        assertTrue(profile.containsKey("meters"));
        assertTrue(profile.containsKey("changes"));
        assertTrue(profile.containsKey("applies"));
        assertEquals(c, profile.get("customer"));
        // 跨域段（抄表/账单/缴费/IC卡）待 step2~4 落表后渐补——D-A2
    }
```
（ customer null → `DATA_NOT_FOUND` 由 Impl 抛，case 内补另一循环或并入下一 Task 5 亦可。）
- [ ] **Step 3:** `mvn test "-pl" "modules/module-asset" "-am" "-q"` → 预期红（编译失败=方法未实现/类缺失；若 Impl 先行则 updateStatus 非法/404 case 红）。实录原文。
- [ ] **Step 4:** Impl port——打源 `water-supply-platform/water-data-center/src/main/java/**/CustomerServiceImpl.java` 逐方法对照 port（语义逐字），适配点只允许：①异常换 BusinessException+ResultCode（映射 spec §7 禁新枚举）②分页骨架换 MP Page（keyword 三字段 OR LIKE：customerNo/customerName/phone）③DTO record setter 平射 ④profile 只返回资产四段+注释占位（D-A2）⑤upsertFromData 不定义。**旧逻辑无而测试需要的值域校验（status 0..2）按 spec §4.1 补**（B 段申报为 spec 驱动增强）。
- [ ] **Step 5:** 复跑同命令 → 预期绿 EXIT=0（module-asset 7 case）。实录数字。
- [ ] **Step 6:** 定点 add 恰 5 文件（2 DTO + 接口 + Impl + 测试）→ commit `feat(asset): Customer 域 port (CRUD/状态/profile 资产域段)`。

### Task 5: CustomerApply 域（DTO + 测试 7 case + Impl port）

**Files:**
- Create: `dto/CustomerApplyCreateRequest.java`、`dto/ApplyAuditRequest.java`
- Create: `service/CustomerApplyService.java`、`service/impl/CustomerApplyServiceImpl.java`
- Create: `src/test/java/org/openwater/asset/service/impl/CustomerApplyServiceImplTest.java`

**DTO：**
```java
/** 过户/销户申请。applicant 由服务端取 SecurityContext username（spec §1）。 */
public record CustomerApplyCreateRequest(Long customerId, Integer applyType,
        String newOwner, String newPhone, String reason) { }
/** 审核（id 由路径传入）。 */
public record ApplyAuditRequest(Boolean approved, String auditRemark) { }
```

**测试上下文注：** 测试类 @BeforeEach 里 `SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(7L, "admin"));`，@AfterEach `SecurityContextHolder.clearContext();`（applicant/auditor 由 Impl 从 `getCredentials()` 取）。

- [ ] **Step 1:** 写接口（page/create/audit 三方法）。
- [ ] **Step 2:** 写测试 7 case：

| case | 断言 |
|---|---|
| createRejectsInvalidType400 | applyType=3 → `VALIDATE_FAILED` |
| createTransferRequiresNewOwner400 | type=1 且 newOwner 空 → 400 |
| createRejectsDuplicatePending409 | selectCount(customerId+ST_PENDING) 返 1 → `DATA_ALREADY_EXISTS`+`never` insert |
| createGeneratesSequenceNo | selectCount 前缀 likeRight("CA"+yyyyMMdd) 返 2 → 落库实体 applyNo=`"CA"+今天+"00003"`（LocalDate.now 动态拼接）+ applicant="admin" + status=ST_PENDING |
| auditTransferUpdatesOwner | 通过过户：apply captor(auditor="admin"/auditRemark/ST_APPROVED/audit_time 非空) + customer captor(customerName=newOwner/phone=newPhone) |
| auditCloseSetsCustomerClosed | 销户通过：customer captor(status=STATUS_CLOSED=2) + apply captor(ST_APPROVED) |
| auditRejectedMarksRejected | approved=false：仅 apply→ST_REJECTED + `never` customer updateById |
| auditRejectedWhenNotPending409 | apply.status≠ST_PENDING → 409（可并 auditReject case 之前，两个分支合一个类 8 case） |

- [ ] **Step 3:** 红（同 Task 4 流程）→ 实录。
- [ ] **Step 4:** Impl port——源 `CustomerApplyServiceImpl.java`/`CustomerApply（Impl）` 逐方法 port，适配点：①单号生成=selectCount likeRight 前缀当日计数+1（%05d 格式，保持低并发窗口登记）②applicant/auditor 用 SecurityContext username ③权限面删旧 isAdmin() 判断（Controller 层 @ss.hasPermi 承担，D-A3）④映射 ResultCode（既有枚举）⑤audit_time 用 LocalDate.now()/LocalDateTime.now() 以旧字段口径为准申报。
- [ ] **Step 5:** 绿（module-asset 合计 7+8=15 case，等效 module-system 28 保持）→ 实录数字。
- [ ] **Step 6:** 定点 add 恰 5 文件 → commit `feat(asset): CustomerApply 域 port (过户/销户审核流)`。

### Task 6: MeterInfo 域（DTO + 测试 8 case + Impl port）

**Files:**
- Create: `dto/MeterSaveRequest.java`、`dto/MeterUpdateRequest.java`、`dto/MeterChangeRequest.java`
- Create: `service/MeterInfoService.java`、`service/impl/MeterInfoServiceImpl.java`
- Create: `src/test/java/org/openwater/asset/service/impl/MeterInfoServiceImplTest.java`

**DTO：**
```java
/** 水表新建。 */
public record MeterSaveRequest(String meterNo, String meterModel, String manufacturer, String caliber,
        LocalDate installDate, String installAddress, String customerNo, String companyCode, String remark) { }
/** 水表更新。 */
public record MeterUpdateRequest(Long id, String meterNo, String meterModel, String manufacturer, String caliber,
        LocalDate installDate, String installAddress, String customerNo, String companyCode, String remark) { }
/** 表务动作（changeType 1换表 2维修 3拆表；operator 服务端取）。 */
public record MeterChangeRequest(Integer changeType, String oldMeterNo, String newMeterNo,
        String customerNo, String companyCode, String reason) { }
```

**测试类注：** 同 Task 5 注入 SecurityContext("admin")。

- [ ] **Step 1:** 写接口（page/saveMeter/updateMeter/updateStatus/changeMeter/changes/stats 七方法）。
- [ ] **Step 2:** 写测试 8 case：

| case | 断言 |
|---|---|
| saveRejectsDuplicateMeterNo409 | selectCount=1 → 409 |
| savePersistsNewMeter | insert captor：meterNo/model/manufacturer/caliber/installDate/installAddress/customerNo/品质字段平射；status=ST_IN_USE(0) |
| updateAppliesProvidedValues | hasText 口径 + null 数值保留（同 Customer update 语义） |
| updateStatusValidated0to4 | status=4 通过；status=5 → 400 |
| changeMeterReplacesCopiesAndClosesOld | type=1：updateById captor 旧表 status→ST_REMOVED(3)；insert captor 新表 meterNo=req.newMeterNo + meterModel/manufacturer/caliber/installAddress=旧表值 + installDate=LocalDate.now() + customerNo=旧表绑定；meterChangeMapper.insert captor type=1+operator="admin" |
| changeMeterRepairRestoresInUse | type=2：旧表 status→ST_IN_USE(0) + record type=2 |
| changeMeterRemoveScrapsOld | type=3：旧表 status→ST_SCRAPPED(4) + record type=3 |
| changeMeterRejectsUnknownOldMeter404 | selectOne 返 null → `DATA_NOT_FOUND` |

另加 2 case 增补：① `changesQueriesByCustomerNo`——changes(customerNo,meterNo) 或条件口径断言（Wrapper 组合 selectList captor）；② `statsReturnsCountsAndFaultRate`——stats() 返回 Map：total/各状态计数/faultRate key 面+数值断言（stub selectList 返混合态样本）。合计 10 case。case 数以最终落库实测为准，Gate 汇总申报 module-asset 实数。

- [ ] **Step 3:** 红 → 实录。
- [ ] **Step 4:** Impl port——源 `MeterInfoServiceImpl.java` 逐方法 port，适配点：①changeMeter operator=SecurityContext username（`getCredentials()`）替代 X-User-Name header ②status 值域校验 0..4 ③ResultCode 映射 ④stats 用 selectList+stream 分组或多次 selectCount（以旧口径为准申报）。
- [ ] **Step 5:** 绿（module-asset 全绿）→ 实录。
- [ ] **Step 6:** 定点 add 恰 6 文件（DTO 3+接口+Impl+测试）→ commit `feat(asset): MeterInfo 域 port (水表档案/表务三动作/统计)`。

### Task 7: 两 Controller 全端点（@ss.hasPermi + @OperLog）

**Files:**
- Create: `controller/CustomerController.java`、`controller/MeterInfoController.java`

**式样基准：** 照 `modules/module-system/.../controller/` 任一 Controller（AuthController/DictAdmin*/)——Result 包装/分页形态/权限注解 `@PreAuthorize("@ss.hasPermi('...')")`/`@OperLog(module="asset", ...)` 形态照抄（OperLog 属性名以 module-system 实际注解定义为准）。

- [ ] **Step 1:** 写 CustomerController（基路径 `/api/asset/customer`），端点=spec §5 前 9 行；权限码逐点挂表一致；写端点 5 处+audit 挂 @OperLog。
- [ ] **Step 2:** 写 MeterInfoController（基路径 `/api/asset/meter`），端点=spec §5 后 7 行；写端点 4 处挂 @OperLog。
- [ ] **Step 3:** 每 Controller 类 javadoc：模块说明+端点表引用 spec+apply:* 码挂 customer 路径桶的说明。
- [ ] **Step 4:** `mvn test "-pl" "modules/module-asset" "-am" "-q"` → EXIT=0（controller 不拆测；Gate 冒烟覆盖）；`mvn clean compile "-pl" "server" "-am" "-q"` 编译通过（server 依赖已接）。
- [ ] **Step 5:** 定点 add 恰 2 文件 → commit `feat(asset): 两 Controller 全端点 (@ss.hasPermi + @OperLog)`。

### Task 8: Gate（全量 verify + 运行级冒烟 + 收官 docs）

**Files:**
- Modify: `docs/superpowers/plans/2026-10-18-openwater-phase2-step1-asset.md`（本文件，checkbox 全翻转）
- Modify: `docs/superpowers/plans/2026-10-17-openwater-phase1-PROGRESS.md`（追加 `## Phase ② Step 1 Gate（验收，YYYY-MM-DD）` 段）

**运行环境事实（Task 7 Gate 实录沿用）：** jar=`openwater-server/server/target/openwater-server-0.1.0-SNAPSHOT.jar`；deploy/.env 仅 4 键 → 启动注入 `MYSQL_HOST=127.0.0.1`/`MYSQL_DB=openwater`/`REDIS_PORT=16379`/`WATER_JWT_SECRET`(现场 64 hex)；MySQL 取证 `docker exec -e MYSQL_PWD="…" deploy-mysql-1 mysql -u"…" openwater -e "…"`；pwsh 用 `curl.exe`；种子密码 admin/admin123、operator/123456（V2 注释只读）；后台 java 双杀用 Win32_Process CommandLine 过滤；停后 `Get-NetTCPConnection -LocalPort 8080` 复核。

- [ ] **Step 1:** `mvn clean verify`（openwater-server 根）→ BUILD SUCCESS 10/10；计数=100 基线 + module-asset 实际 case（预估 25±2=125±2，以 surefire 实数为准）。红→STOP 全报。
- [ ] **Step 2:** 启动应用（环境事实管道）→ Flyway `Successfully validated 5 migrations` + flyway_schema_history v4/v5 行 success=1。
- [ ] **Step 3:** 冒烟链（curl 逐行录 HTTP 状态+body code+message）：
  1. operator 登录 → `POST /api/asset/customer/save` → **403**（asset:customer:save 未授，D-A4 负检查）；
  2. admin 登录（token A）→ `POST /api/asset/customer/save`（body 建全套规约字段）→ **200 code=200**；docker 查 t_customer 行落库；
  3. admin `POST /api/asset/meter/save`（绑 customer_no）→ 200；t_meter_info 落库；
  4. admin `POST /api/asset/meter/change`（type=1 换表 + newMeterNo 新号）→ 200；docker：旧表 status=3 + t_meter_info 新行 + t_meter_change 记录（operator=admin）；
  5. admin `GET /api/asset/meter/changes?customerNo=…` → 200 台账含换表行；
  6. admin `GET /api/asset/customer/profile/{id}` → 200 四段（customer/meters/changes/applies）；
  7. admin `GET /api/asset/meter/stats` → 200 含换表后状态计数。
- [ ] **Step 4:** 权限面抽查：admin `POST /api/asset/customer/apply/create`（type=1 过户申请）→ 200；`apply/audit/{id}` approved=true → 200 + docker 查 t_customer customer_name 已改、t_customer_apply ST_APPROVED、auditor=admin。
- [ ] **Step 5:** update_time 前移抽查（D-S0-2 贯通）：对 t_customer 行 admin `POST /api/asset/customer/update` 一次 → docker 复查 update_time 非空前移 + version=1。
- [ ] **Step 6:** 停应用（双杀+8080 释放）→ 复核。
- [ ] **Step 7:** docs 收官 commit（恰 2 文件）：本 plan 全部 checkbox（实测条目数）全翻 `[x]`；PROGRESS 追加 Gate 验收段（verify 计数/冒烟 7+2 行/update_time 探针/偏离申报/Step 2 预告）；commit `docs: step1 gate 收官`。

---

## 执行方式（Phase ①/Step 0 既定）

三段式 subagent 驱动：每 Task 实现 subagent → spec 评审 subagent → quality 评审 subagent，全部 PASS 后进下一 Task；连续执行不逐 Task 请示（分歧三类：资金链口径/砍除范围扩大/starter 结构性改动）；Task 8 收官后向用户呈 Step 1 总结。
