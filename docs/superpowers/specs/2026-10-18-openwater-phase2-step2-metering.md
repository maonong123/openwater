# Phase ② Step 2 设计确认稿 — module-metering（水价+抄表）

日期：2026-10-18 ｜ 状态：用户已确认（「确认」= 方案整体 + D-M1~D-M7）  
上游：`2026-10-17-openwater-open-source-design.md`（§5 机制/§7 种子/§9 收口/§10 七步）、`2026-10-17-openwater-phase2-decomposition.md`（Step 2 行=水价+抄表）  
模板与范式先例：Step 1 `2026-10-18-openwater-phase2-step1-asset.md` 全文范式镜像（模块接线/MpBaseEntity/菜单种子/Gate 口径）。

---

## 1. 范围与砍除

**迁入（分解授权 Step 2 行）**：
- 抄表域全链 7 端点：submit / page / mark-normal / anomaly-count / export / import / template
- 水价域 CRUD 3 端点：list / save / delete（含区间重叠校验 validateTier）
- 两表 DDL（V6）+ 菜单种子与阶梯价种子（V7）
- 实体 ×2、Mapper ×2、Service ×2（逻辑逐字 port）、Controller ×2、EasyExcel 3.3.3 接线

**砍除（不扩大）**：
- `@InternalApi` 微服务内部秘钥机制（单体无对应层；D-M2 收编为登录+权限码）
- `water-common` 侧 MeterReadRecord 平铺副本（缺 read_type 的漂移拷贝；取 water-service-meter 完整版归一）
- 阶梯计费计算（旧仓 `BillingServiceImpl` L210~ 消费 WaterPriceTier——**Step 3 billing 溯源目标**；『抄表 status 置 1=已出账』亦归 Step 3 出账动作，本 Step 只写 0/2 与 mark-normal 回 0）
- `demo-meter-sept.sql` / `demo-bill-overdue.sql` 演示数据
- 无 update/patch 型端点（旧源唯一 update 型=mark-normal 用路径参）→ **本域不造 DTO**（submit/save 沿旧源 entity 直收 RequestBody，逐字保真；偏差说明见 §6.1）

---

## 2. 旧仓溯源档案（取证出处）

| 事项 | 出处 |
|---|---|
| t_water_price_tier DDL + 三档种子 | `water-supply-platform/sql/upgrade-002-price-tiers.sql` |
| t_meter_read_record DDL | `water-supply-platform/sql/init.sql` L98~121 |
| 抄表 Controller 7 端点 | `water-service-meter/.../controller/MeterReadController.java` |
| 抄表 Service 3 方法（幂等/异常检测/导入导出） | `water-service-meter/.../service/impl/MeterReadServiceImpl.java`（接口 `MeterReadService.java`） |
| MeterExcelVO 8 列 | `water-service-meter/.../excel/MeterExcelVO.java` |
| 水价 Controller/Service 3 端点+校验 | `water-service-billing/.../PriceTierController.java` + `PriceTierServiceImpl.java`（接口无自定义方法） |
| WaterPriceTier 实体（平铺） | `water-common/.../entity/WaterPriceTier.java` |
| MeterReadRecord 实体（extends BaseEntity，含 readType） | `water-service-meter/.../entity/MeterReadRecord.java` |
| EasyExcel 版本 | 旧仓父 pom `<easyexcel.version>3.3.3</easyexcel.version>` |
| 旧仓无 sys_menu 权限表 | `sql/` 目录 grep 证 → 菜单/权限码为 OpenWater 新模式补足（@InternalApi/RequireRoles 不迁） |

**幂等红线修正取证**：唯一键为三元组 `uk_meter_natural(customer_no, meter_no, read_time)`（含 customer_no，非旧记忆中的"表号+抄表日期"二元组）。

---

## 3. 决策记录（D-M 系列，已批）

- **D-M1 路由前缀**：`/api/metering/**`（meter 抄表域 `/api/metering/meter/**`；price-tier 水价域 `/api/metering/price-tier/**`）。
- **D-M2 submit 权限归属**：旧 `@InternalApi` 收编为登录 + `metering:meter:submit` 权限码（@PreAuthorize 同款）。
- **D-M3 权限码粒度**：逐端点 10 码（Step 1 同款 16 端点 16 码），见 §5 端点矩阵。
- **D-M4 export 日志口径**：export 挂 @OperLog（数据导出审计价值）。写端 OperLog 合计 6：submit/mark-normal/import/export/save/delete。
- **D-M5 种子位置**：D=L V6；菜单 13 行 + 阶梯价 3 行种子在 V7（种子归种子，V4/V5 同款）。
- **D-M6 读数倒挂红线**：`currentRead < lastRead` → 业务异常拦截，逐字保留、不放宽、不增设校正端点。
- **D-M7 version 补齐（无争议默认）**：两表补 `version INT NOT NULL DEFAULT 0` 归一基类五件套（D-A1 同款）；t_water_price_tier 旧无 by 列 **不造列**（D-A1 有则留无则不造先例）、t_meter_read_record 保留旧 by 列且实体平铺（无自动填充，t_customer 同款）。
- **id 策略（V4 同款继承）**：DDL 声明 AUTO_INCREMENT + 实体 ASSIGN_ID 雪花显式携 id（自增休眠），V6 头注释声明语义。

---

## 4. V6__metering.sql（两表逐字 + 基列归一）

### 4.1 t_meter_read_record（抄表记录；源 init.sql 逐字 + 五件套补 version）

```sql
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
  -- 统一基列（D-M7：version 补齐；create_by/update_by 为 init.sql 原列，无自动填充）
  create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time   DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP,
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
```

注：uk 名逐字保留旧名（`uk_meter_natural`）；普通索引按规约前缀化 `idx_mrr_*`。

### 4.2 t_water_price_tier（阶梯水价；源 upgrade-002 逐字 + 五件套补 version，不造 by）

```sql
CREATE TABLE t_water_price_tier (
  id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  tier_name     VARCHAR(32)   NOT NULL COMMENT '档位名:第一档/第二档/第三档',
  min_ton       DECIMAL(10,2) NOT NULL COMMENT '起始水量(吨,含)',
  max_ton       DECIMAL(10,2) DEFAULT NULL COMMENT '截止水量(吨,不含),NULL=无上限',
  price_per_ton DECIMAL(10,4) NOT NULL COMMENT '每吨单价(元)',
  company_code  VARCHAR(64)   DEFAULT NULL COMMENT '适用公司编码,NULL=通用',
  status        TINYINT       DEFAULT 1 COMMENT '0停用 1启用',
  -- 统一基列（D-M7；旧表无 create_by/update_by → 不造列）
  create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time   DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP,
  deleted       TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
  version       INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
  PRIMARY KEY (id),
  KEY idx_mrt_company (company_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='阶梯水价配置';
```

两表零外键（V4 惯例沿用；跨表仅业务键普通索引）。

---

## 5. Controller 端点矩阵（10 端点 × 权限码 × 日志）

所有端点必需登录基线之上按码 @PreAuthorize("@ss.hasPermi('...')")：

| # | 方法+路由 | 旧源 | 权限码 | @OperLog action | 说明 |
|---|---|---|---|---|---|
| 1 | POST `/api/metering/meter/submit` | POST /meter/submit | `metering:meter:submit` | `submit-meter-read` | body=MeterReadRecord entity；**幂等重放语义**：同自然键已存在→直接返回已存在行 |
| 2 | GET `/api/metering/meter/page` | GET /meter/page | `metering:meter:query` | —（读） | 参 current(1)/size(10)/companyCode/status；eq 条件 + orderByDesc(readTime) → PageResult |
| 3 | POST `/api/metering/meter/mark-normal/{id}` | POST /meter/mark-normal/{id} | `metering:meter:mark-normal` | `mark-normal` | 仅 status=2 可标（否则业务异常）；置 status=0 |
| 4 | GET `/api/metering/meter/anomaly-count` | GET /meter/anomaly-count | `metering:meter:anomaly-count` | —（读） | status=2 count（前端角标） |
| 5 | GET `/api/metering/meter/export` | GET /meter/export | `metering:meter:export` | `export-meter-read`（D-M4） | EasyExcel xlsx 流下载，sheet 名「抄表记录」 |
| 6 | POST `/api/metering/meter/import` | POST /meter/import | `metering:meter:import` | `import-meter-read` | MultipartFile → EasyExcel doReadSync → 批量导入，返回条数 |
| 7 | GET `/api/metering/meter/template` | GET /meter/template | `metering:meter:template` | —（读） | 示例行 CUST-001/张三/HQ001/METER-A001/0→100 |
| 8 | GET `/api/metering/price-tier/list` | GET /price-tier/list | `metering:price:list` | —（读） | 参 companyCode 可空；status=1 且（company 为 NULL 或 =参）升序 minTon |
| 9 | POST `/api/metering/price-tier/save` | POST /price-tier/save | `metering:price:save` | `save-price-tier` | saveOrUpdate + validateTier 全校验 |
| 10 | POST `/api/metering/price-tier/delete/{id}` | POST /price-tier/delete/{id} | `metering:price:delete` | `delete-price-tier` | removeById 逻辑删除 |

@OperLog(module="metering") 统一模块名。旧端点均在各单据于 @SysLog 全端点；OpenWater 挂牌口径=Step 1 同款（读端不挂，写端+export 挂）。

---

## 6. 实体与 Service（逐字 port）

### 6.1 实体 ×2

- `MeterReadRecord`（`org.openwater.metering.entity`）extends MpBaseEntity：@Data+@EqualsAndHashCode(callSuper=true)+@TableName("t_meter_read_record")；类内常量 `STATUS_PENDING=0(待出账)/STATUS_BILLED=1(已出账)/STATUS_ABNORMAL=2(异常)`、`READ_TYPE_MANUAL/AUTO/IC`；列投影：customerNo/customerName/companyCode/meterNo/lastRead/currentRead/usageAmount(BigDecimal)/readTime(LocalDateTime)/status(Integer)/readType(String) + 平铺 createBy/updateBy（无自动填充，Customer 同款）。**read_type 迁入**（water-common 副本缺此列，漂移证明）。
- `WaterPriceTier`（`org.openwater.metering.entity`）extends MpBaseEntity：@Data+@EqualsAndHashCode(callSuper=true)+@TableName("t_water_price_tier")；列投影 tierName/minTon/maxTon/pricePerTon/companyCode/status。**无 by 平铺**（旧表无此列）。

包结构（asset 同款）：`org.openwater.metering.{entity,mapper,service,service.impl,controller,excel}`；MeterExcelVO 置 `excel` 包（逐字出处位置），8 @ExcelProperty 列不改（用户编号/用户名/公司编码/表号/上次读数/本次读数/本期用量/抄表时间 `yyyy-MM-dd HH:mm:ss`）。

偏差说明（§1 对应）：submit/save 用 entity 直收（旧源同形态，本域无 patch-型入参故不造 DTO），为 Step 1「请求 DTO 化」惯例的显式例外，理由=逐字保真 + 端点形态差异。

### 6.2 MeterReadService（接口 3 方法 + page 增补）

逐字 port MeterReadServiceImpl，语义红线：

1. **submitMeterRead(MeterReadRecord record) @Transactional(rollbackFor=Exception.class)**：
   - 幂等键校验：customerNo/meterNo/readTime 为 null 或 isBlank → `METER_READ_FAILED(1101)` +「抄表幂等键缺失：用户编号/表号/抄表时间不能为空」（业务级，200+body code，D-S0-1）
   - **自然键重放**：findByNaturalKey = selectOne(customer_no=, meter_no=, read_time=, deleted=0) → 命中即直接返回该行（幂等）
   - 读数校验：currentRead/lastRead 为 null → 1101+「读数不能为空」
   - **D-M6 倒挂红线**：currentRead.compareTo(lastRead)<0 → 1101+「本次读数不能小于上次读数」
   - usage = currentRead.subtract(lastRead)
   - **异常检测三闸（逐字）**：同 customerNo 历史 count（`ne(id, id==null?-1L:id)`）≥ **3** 且 usage > **10 吨** 且 usage > 近 20 条（orderByDesc(readTime) last("LIMIT 20")）平均用量 × **3** → status=2 + `log.warn("异常读数检测: customerNo={}, usage={}, 历史均值={}, 触发异常标记", ...)`；均值=过滤 null 后累加 ÷ history.size()，scale 2 HALF_UP
   - status null→0；readTime null→now（旧源死分支随逐字移植保留，前置于幂等键校验已保证非 null，spec 备案）
   - save；**并发兜底**：catch DataIntegrityViolationException → 再查自然键，命中返回 existing；仍无 → 1101+「抄表保存失败」
2. **listForExport()**：list() 全量 → BeanUtils.copyProperties → List<MeterExcelVO>
3. **importFromExcel(List<MeterExcelVO>)**：空表返回 0；逐行 copyProperties、status null→0、usageAmount 为 null 且双读数齐 → 算差；saveBatch；返回条数
4. **page(current, size, companyCode, status)**（controller 层查询逻辑归 Service，Step 1 同款）：eq 条件按非空拼 + orderByDesc(readTime) → PageResult.of

### 6.3 PriceTierService（saveOrUpdate override + validateTier 逐字）

- `saveOrUpdate(WaterPriceTier tier)` override：先 validateTier 再 super
- **validateTier 分支（ResultCode 对位取证：OpenWater 枚举同源现成）**：
  - tier==null → `VALIDATE_FAILED(400)`+「档位信息不能为空」
  - tierName 空 → 400+「档位名不能为空」
  - minTon null 或 <0 → 400+「起始水量不能为空且必须>=0」
  - maxTon!=null 且 maxTon<=minTon → 400+「截止水量必须大于起始水量」
  - pricePerTon null 或 <=0 → 400+「单价必须大于0」
  - **同 scope 重叠校验（逐字）**：lambdaQuery(status=1, deleted=0, ne(id 自身)) 取全部启用档位 → **内存过滤** `Objects.equals(t.getCompanyCode(), tier.getCompanyCode())`（NULL 与具体值不可用等值条件统一表达，旧源注释口径）→ 区间重叠判定 `(tier.getMaxTon()==null || t.getMinTon().compareTo(tier.getMaxTon())<0) && (t.getMaxTon()==null || tier.getMinTon().compareTo(t.getMaxTon())<0)` → 400+「水价区间[a,b)与现有档位[a,b)重叠（档位：tier 名）」，∞ 记号替换 null
- `listEnabled(companyCode)`（controller 查询逻辑归 Service，Step 1 同款）：status=1；companyCode 非空时 `isNull(companyCode).or().eq(companyCode, 参)`；orderByAsc(minTon)
- `delete(id)`：removeById（@TableLogic 逻辑删除）

旧 code→OpenWater 对位表（**不新增枚举**；OpenWater ResultCode 系旧仓家族裁剪版）：METER_READ_FAILED→现成 1101；VALIDATE_FAILED→现成 400；NOT_FOUND→现成 404；mark-normal 非异常记录→1101+「仅异常记录可标记」；记录不存在→404+「抄表记录不存在」。

---

## 7. V7__metering_seed.sql（菜单 13 行 + 阶梯价 3 行）

- menu：4600 DIR 仪表计量（parent 0，perm=NULL）＋ 4610 MENU 抄表管理（parent 4600，perm=NULL）＋ 4620 MENU 水价管理（parent 4600，perm=NULL）＋ BUTTON 4611~4617（父 4610，perm=§5 #1~#7 码）＋ BUTTON 4621~4623（父 4620，perm=§5 #8~#10 码）。V5 同款列型。
- role_menu：role **2001 全授 13 行**；role **2002 零授**（403 负检查 Gate 用）。
- 阶梯价种子（upgrade-002 逐字，显式 id，reuse 休眠 AUTO_INCREMENT）：

```sql
INSERT INTO t_water_price_tier (id, tier_name, min_ton, max_ton, price_per_ton, company_code, status) VALUES
(1, '第一档', 0,   180,  2.8000, NULL, 1),
(2, '第二档', 180, 260,  3.8000, NULL, 1),
(3, '第三档', 260, NULL, 5.6000, NULL, 1);
```

---

## 8. pom 接线（module-metering=module-asset 模板换名）

artifactId `openwater-module-metering`、parent openwater-parent 0.1.0-SNAPSHOT（relativePath ../../pom.xml 同款注释）、name `OpenWater :: Modules :: Metering`、description「仪表计量模块：阶梯水价配置与抄表记录」，dependencies 与 module-asset 完全一致（common/starter-web/security/data/cache/mq + module-system 单源 @OperLog + lombok provided + spring-boot-starter-test test）＋ 新增：

```xml
<!-- EasyExcel（抄表导入导出；旧仓父 pom 定版 3.3.3，OpenWater BOM 无条目→本 pom 自管版本） -->
<dependency><groupId>com.alibaba</groupId><artifactId>easyexcel</artifactId><version>3.3.3</version></dependency>
```

根 pom `<modules>` 增 module-metering（module-asset 同款位置后）；server pom dependencies 增 openwater-module-metering（无版本，同 asset 先例）。不动任何 BOM（结构性改动禁止线：本项为模块级局部接线，非 starter/framework 结构改动）。

---

## 9. 测试编排（Mockito 单模块，controller 不单测、Gate 冒烟覆盖）

`module-metering` 新增约 20~24 测试：

**MeterReadServiceTest**
1. 幂等键缺失三断言论（customerNo/meterNo/readTime 各 null 或空白）→ 1101 + 消息逐字
2. 自然键已存在 → 直接返回 existing（mock selectOne 命中），**此路径不触发读数校验/异常检测**（幂等重放优先序）
3. 读数为 null → 1101+「读数不能为空」
4. 倒挂 → 1101+「本次读数不能小于上次读数」
5. usage 计算（1220-1100=120.00）
6. 异常检测三闸分档：a) 历史<3 → status 保持 0；b) 历史≥3 但 usage≤10 → status 0；c) usage>均值×3 → status=2 + 均值精确断言（近 20 条 orderByDesc readTime + LIMIT 20 mock 口径）
7. 并发撞键：save 抛 DataIntegrityViolationException → selectOne 复查命中 → 返回 existing；复查仍空 → 1101+「抄表保存失败」
8. status/readTime 补位（null→0 / 逐字死分支备案）
9. importFromExcel：空→0；补 status；补 usage 差值；saveBatch 计数
10. listForExport 全量映射

**PriceTierServiceTest**
11. 四参数校验全分支（消息逐字、400）
12. 同 scope 重叠 → 400 + 报文含档位名与∞记号
13. 不同 scope（companyCode 一个 NULL 一个 SEC001）不误伤（Objects.equals 内存过滤口径）
14. max 与 min 端点相接（[0,180) vs [180,260)）合法不重叠
15. maxTon NULL（∞ 档）重叠判定双边
16. ne(id) 自身排除（update 场景）
17. delete → removeById 逻辑删除断言

测试基建纪律（Step 0/1 沿用）：全 Mockito 不接真 DB/Redis；MP lambda 链测试陷阱用已有先例（paramNameValuePairs/getSqlSegment 或 TableInfoHelper.initTableInfo @BeforeAll 纯内存步法——T4 实施时按实际陷阱现场选用并留预防案）。

---

## 10. Gate 验收（Step 1 同款三件）

1. **mvn clean verify** 全绿（新增 metering 测试全过 + 既有 125 条零回归）
2. **应用可启动**：Flyway history 增 v6/v7 两行 success=1（总行数 7）；启动日志 FATAL 0
3. **种子冒烟一条业务链（admin JWT）**：
   - GET price-tier/list → 三档升序；save 重叠档 → 400；save 合法新档 → 成功后 delete
   - POST meter/submit（正常）→ 返回带 id 行 + usage=差值 + status=0
   - POST meter/submit 同三元组 → **返回与上一步完全相同的记录（幂等重放红线）**
   - POST meter/submit（触发异常：先造 3 条历史再提交 4×均值>10 吨档）→ status=2
   - GET anomaly-count ≥1；POST mark-normal/{id} 回 status=0
   - GET export → 200 xlsx；POST import round-trip 计数≥1
   - operator JWT：任意端点 → 403（负检查）

---

## 11. 红线与已知限制（备案移交）

- **R-M1 幂等三元组**：uk = (customer_no, meter_no, read_time)，含 customer_no；并发重放断言=双路径（先查重放 + 撞键回查兜底）。
- **R-M2 继承限制（旧源同款，备案不修）**：逻辑删行仍占 uk（deleted 行不参与 deleted=0 查重查询，但唯一索引含 deleted 行 → 同自然键已逻辑删后原行块住重录，DDL 设计使然）；mark-normal 期间竞态未加锁（旧源同款）；readTime null 死分支前置于幂等键校验（逐字保留）。
- **R-M3 出账边界**：status=1（已出账）在 OpenWater 全链中仅 Step 3 billing 出账动作可写；本 Step 端点均不得置 1。
- **R-M4 SecurityContext 契约**：principal=Long userId / credentials=username（LoginServiceImpl/AuthController 同款；本域 controller 不写 operator 取值——旧源 mark-normal/submit 均不取操作人，by 列无自动填充保旧形态）。
- **R-M5 断言红线带入**：本域幂等三元组为 spec §9 必测；资金链四断言（核销原子性等）自 Step 3 billing 起触发。
- **R-M6 复制三处 SecurityContext 取值抽 util** 归 Phase ③ 债务（Step 0 备案沿用，本域无新增取值点）。

---

## 12. 参考文件

- 迁移落点：`openwater-server/server/src/main/resources/db/migration/V6__metering.sql` / `V7__metering_seed.sql`（V1~V3 冻结；V4/V5 已应用）
- 模块骨架：`openwater-server/modules/module-metering/`（entity/mapper/service/service.impl/controller/excel六包）
- 旧源（只读）：`water-supply-platform/water-service-meter/**`、`water-service-billing/.../PriceTier*`、`sql/upgrade-002-price-tiers.sql`、`sql/init.sql` L98~
- 台账：`docs/superpowers/plans/2026-10-17-openwater-phase1-PROGRESS.md`（Gate 验收段落追加处）
- 计划：`docs/superpowers/plans/2026-10-18-openwater-phase2-step2-metering.md`（writing-plans 生成，待落盘）
