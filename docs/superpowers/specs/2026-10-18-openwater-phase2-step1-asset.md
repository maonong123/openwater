# OpenWater Phase ② Step 1 · module-asset（客户 + 水表 + 表务）实施规约

- 日期：2026-10-18
- 状态：**已批准**（用户确认 方案 A + D-A1~D-A4 四裁定点）
- 来源：`docs/superpowers/specs/2026-10-17-openwater-open-source-design.md` §10 步骤2 / `docs/superpowers/specs/2026-10-17-openwater-phase2-decomposition.md`（Phase ② 分解授权）
- 旧源：`water-supply-platform/sql/upgrade-005-customer.sql`（t_customer）、`upgrade-006-meter-info.sql`（t_meter_info、t_meter_change）、`upgrade-008-customer-apply.sql`（t_customer_apply）；实体/服务/控制器在 `water-supply-platform/water-data-center`（Customer/MeterInfo/MeterChange/CustomerApply 四实体 + 三 Service(Impl) + 两 Controller）
- 模板：`openwater-server/modules/module-system/`（实体/Mapper/Service/DTO/Controller/@ss.hasPermi/@OperLog/测试形态全部照此式样）

---

## 1. 决策记录（全部已确认）

| # | 决策 | 内容 |
|---|---|---|
| 方案 A | 忠实移植 + 基列归一 | 四表业务列逐字平射旧名（`t_customer`/`t_meter_info`/`t_meter_change`/`t_customer_apply`），基列统一五件套（id/create_time/update_time/deleted/version）继承 `MpBaseEntity`；三 Service + 两 Controller 逻辑逐字 port；测试新写 |
| D-A1 | 补基列 | t_meter_change / t_customer_apply 旧无 update_time/version → **加法补齐**；新库全新建，零迁移摩擦；模块间实体/乐观锁/审计语义一致 |
| D-A2 | profile 降级 | 本步客户360 仅出**资产域段**（档案 + 水表列表 + 表务记录=换表流水+申请记录），跨域段（抄表/账单/缴费/IC卡）注释占位待 step 2~4 渐补 |
| D-A3 | 权限码替代旧 isAdmin() | 旧 apply audit「仅超级管理员」内部校验 → OpenWater 权限模型 `asset:apply:audit`（@ss.hasPermi），admin 角色直通语义自然承担 |
| D-A4 | 种子树 | 菜单根 `4500 资产管理`(DIR) + 权限码树 `asset:*`（清单一览 §6）；默认仅授 admin 角色，operator 留 403 负检查 |
| 迁移拆分 | V4 + V5 | `V4__asset.sql`（四表 DDL）+ `V5__asset_menu_seed.sql`(菜单/权限码/角色授权)；V1/V2/V3 冻结不动 |
| 操作者身份 | SecurityContext 替代 header | 旧 changeMeter 用 `X-User-Name` header → 新口径从 SecurityContext 取 username（Step 0 JWT 过滤器契约：principal=Long userId / credentials=username） |
| 表命名 | 保留旧名 | 跨模块以 customer_no/meter_no 业务键关联（旧仓全库无 FOREIGN KEY，本步沿用无外键仓库风格；跨业务键只建普通索引） |
| create_by/update_by | 保留列、无填充 | t_customer/t_meter_info 原有 create_by/update_by → 列/entity 字段保留，**本步 handler 不新增填充规则**（操作者落列由 meter_change.operator 与 apply.applicant/auditor 显式字段承担）；javadoc 标注禁止 |
| upsertFromData | 不进本步 | 旧 Kafka/适配器自动建档 → step 5 数据接入面实装，本步**不定义幽灵接口** |

## 2. 表结构（V4__asset.sql 内容）

> 逐列长度/注释以旧 `upgrade-005/006/008` 原文为准，实现时逐字转录；下表为结构约定。四表统一追加基列，star = 与旧表差异。

### 2.1 统一基列（四表相同，D-A1）

```sql
  id          BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time DATETIME NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
  deleted     TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
  version     INT    NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
  PRIMARY KEY (id)
```

### 2.2 t_customer（客户主表）

| 列 | 类型/约束 | 备注 |
|---|---|---|
| customer_no | VARCHAR(32) NOT NULL **UNIQUE** uk_customer_no | 客户编号（业务键） |
| customer_name | VARCHAR NOT NULL + INDEX | 客户名称 |
| phone | VARCHAR(20) NULL | 电话 |
| address | VARCHAR(200) NULL | 地址 |
| customer_type | TINYINT NOT NULL DEFAULT 1 | **1居民 2单位** |
| water_use_type | TINYINT NOT NULL DEFAULT 1 | **1居民生活 2非居民 3特种** |
| company_code | VARCHAR(32) NULL + INDEX | 所属公司编码 |
| status | TINYINT NOT NULL DEFAULT 0 | **0正常 1暂停 2销户**（与 sys 域 1启用/0停用 语义相反，忠实旧口径） |
| remark | VARCHAR(255) NULL | 备注 |
| create_by / update_by | BIGINT NULL | 无自动填充（§1 决策） |

### 2.3 t_meter_info（水表档案）

| 列 | 备注 |
|---|---|
| meter_no | VARCHAR(32) NOT NULL UNIQUE uk_meter_no（业务键） |
| meter_model | 型号 |
| manufacturer | 厂商 |
| caliber | VARCHAR(16) 口径 |
| install_date | DATE NULL 装表日期 |
| install_address | VARCHAR(200) 安装位置 |
| customer_no | VARCHAR(32) NULL + INDEX（绑定的客户） |
| company_code | VARCHAR(32) NULL + INDEX |
| status | TINYINT NOT NULL DEFAULT 0，**0在用 1停用 2故障 3已拆除 4已报废** |
| remark | VARCHAR(255) |
| create_by / update_by | BIGINT NULL（无填充） |

### 2.4 t_meter_change（表务流转）★ 旧仅 5 业务 + 基列

change_type NOT NULL **1换表 2维修 3拆表**；old_meter_no/new_meter_no VARCHAR(32)、customer_no VARCHAR(32)+INDEX、company_code VARCHAR(32)、reason VARCHAR(255) NULL、operator VARCHAR(64) NULL；★D-A1：补 update_time/version（基列版）。

### 2.5 t_customer_apply（客户档案变更申请）★ 旧无 update_time

apply_no VARCHAR(32) NOT NULL UNIQUE uk_apply_no；customer_id BIGINT NOT NULL；customer_no VARCHAR(32)+INDEX；apply_type TINYINT NOT NULL **1过户 2销户**；old_owner/new_owner VARCHAR 新户owner字段、new_phone VARCHAR(20)；reason VARCHAR(255)；status TINYINT NOT NULL DEFAULT 0 **0待审核 1已通过 2已驳回** + INDEX idx_status；applicant/auditor VARCHAR(64) NULL；audit_remark VARCHAR(255) NULL；audit_time DATETIME NULL；★D-A1：补 update_time/version。

## 3. 实体与 Mapper（module-asset）

- 包：`org.openwater.asset.entity` / `org.openwater.asset.mapper`
- 四实体 `@TableName` 对应表名，`extends MpBaseEntity`；Customer/MeterInfo 额外含 createBy/updateBy 字段（javadoc 标注"无自动填充"）；实体业务常量照旧枚举字面平移（Customer.STATUS_NORMAL=0/SUSPENDED=1/CLOSED=2；MeterInfo.ST_*0..4；MeterChange.TYPE_REPLACE=1/TYPE_REPAIR=2/TYPE_REMOVE=3；CustomerApply.TYPE_TRANSFER=1/TYPE_CLOSE=2、ST_PENDING=0/ST_APPROVED=1/ST_REJECTED=2）
- 四 Mapper：纯 `BaseMapper<T>` + `@Mapper`，接口契约 javadoc；**无手写 SQL**；计数/查询全部 Wrapper（apply 单号当日计数用 `likeRight(apply_no, "CA" + yyyyMMdd)` + selectCount）
- 旧 DDL 均无 FOREIGN KEY → 本步同风格不加外键

## 4. Service 契约（逻辑 port 面 + 唯一适配点）

### 4.1 CustomerService(Impl)

| 方法 | 旧语义（逐字 port） | 适配点 |
|---|---|---|
| page(分页 + keyword) | customer_no / customer_name / phone 三字段 OR LIKE 模糊，create_time 倒序 | 分页骨架=module-system 式样（MP Page） |
| saveCustomer | 编号唯一性校验 → 409 `DATA_ALREADY_EXISTS`；必填校验 → 400 | BusinessException+ResultCode（禁新增枚举）；DTO=record |
| updateCustomer | 定点更新；可选字段 hasText 口径（Step 0 dict 先例） | 同上 |
| updateStatus(id,status) | 值域 0..2 校验 → 400 `VALIDATE_FAILED`；updateById | 同上 |
| profile(id) | **D-A2**：档案 + meters（t_meter_info by customer_no）+ changes（t_meter_change by customer_no）+ applies（t_customer_apply by customer_no），返回 Map；跨域四段**注释占位**（io 记录去向） | — |
| ~~upsertFromData~~ | 不定义（step 5） | §1 决策 |

### 4.2 MeterInfoService(Impl)

| 方法 | 旧语义 | 适配点 |
|---|---|---|
| page/saveMeter/updateMeter | 同 customer 对称；save 唯一性 uk_meter_no | — |
| updateStatus(0..4) | 值域校验 | — |
| **changeMeter(MeterChange)** | 状态机逐字：1换表=新表建档（copy 旧表 model/manufacturer/caliber/install_address，install_date=今天，customer_no 继续旧表绑定）+ 旧表 status→3；2维修=旧表 status→0；3拆表=旧表 status→4；旧表不存在→404 `DATA_NOT_FOUND`；换表时新表号已存在→409 | operator 取 SecurityContext username（AuthController 读取方式同款），替代 X-User-Name header |
| changes(customerNo, meterNo) | 流水查询（或条件..均有值取交集口径照旧） | — |
| stats() | 总量/各状态计数/故障率（st=2 占比） | — |

### 4.3 CustomerApplyService(Impl)

| 方法 | 旧语义 | 适配点 |
|---|---|---|
| create | apply_type∈{1,2} 校验；过户必填 new_owner；**同客户存在 ST_PENDING 申请→409**；单号 `CA+yyyyMMdd+%05d`（当日计数+1；并发窗口低风险登记 §8）、applicant=当前 username | — |
| audit(id, 通过与否 + remark) | 非 pending→409；通过：过户=updateCustomer→改 customer_name/phone（new_owner/new_phone）+status=ST_APPROVED；销户=customer.status→STATUS_CLOSED(2)+ST_APPROVED；驳回=ST_REJECTED；auditor/audit_time 落列 | 权限面=asset:apply:audit（D-A3） |
| page | 分页（apply_no/customer_no/status 筛选照旧） | — |

## 5. Controller 端点表（16 个）

Controller 基础：`@RestController` + `Result` 包装（module-system 同款）。

| 路由 | 方法 | 功能 | 权限码 | @OperLog |
|---|---|---|---|---|
| /api/asset/customer/page | GET | 分页 keyword 模糊 | asset:customer:list | - |
| /api/asset/customer/save | POST | 新建 | asset:customer:save | ✓ |
| /api/asset/customer/update | POST | 更新 | asset:customer:update | ✓ |
| /api/asset/customer/status/{id}/{status} | POST | 状态 | asset:customer:status | ✓ |
| /api/asset/customer/delete/{id} | DELETE | 逻辑删 | asset:customer:delete | ✓ |
| /api/asset/customer/profile/{id} | GET | 客户360 资产域段 | asset:customer:profile | - |
| /api/asset/customer/apply/create | POST | 过户/销户申请 | asset:apply:create | ✓ |
| /api/asset/customer/apply/page | GET | 申请分页 | asset:apply:page | - |
| /api/asset/customer/apply/audit/{id} | POST | 审核 | asset:apply:audit | ✓ |
| /api/asset/meter/page | GET | 分页 | asset:meter:list | - |
| /api/asset/meter/save | POST | 新建 | asset:meter:save | ✓ |
| /api/asset/meter/update | POST | 更新 | asset:meter:update | ✓ |
| /api/asset/meter/status/{id}/{status} | POST | 状态 | asset:meter:status | ✓ |
| /api/asset/meter/change | POST | 表务动作 | asset:meter:change | ✓ |
| /api/asset/meter/changes | GET | 流水查询 | asset:meter:changes | - |
| /api/asset/meter/stats | GET | 统计 | asset:meter:stats | - |

DTO record 命名：`CustomerSaveRequest/CustomerUpdateRequest/MeterSaveRequest/MeterUpdateRequest/MeterChangeRequest/CustomerApplyCreateRequest/ApplyAuditRequest`（字段=实体业务列，metadata 排除）。

## 6. 权限/菜单种子（V5__asset_menu_seed.sql）

行结构照 `V2__seed.sql` 菜单行式样（menu_type 等）。

| 种子 id | 类型 | parent | 名称 | 绑定 |
|---|---|---|---|---|
| 4500 | DIR | 0 | 资产管理 | — |
| 4510 | MENU | 4500 | 客户管理 | 路由前瞻 /asset/customer |
| 4520 | MENU | 4500 | 水表管理 | /asset/meter |
| 4530 | MENU | 4500 | 表务台账 | /asset/meter/changes |

BUTTON 行（**16 个**，设计呈现稿笔误 14，以本清单为准）：4511 customer:list / 4512 customer:save / 4513 customer:update / 4514 customer:status / 4515 customer:delete / 4516 customer:profile；4521 meter:list / 4522 meter:save / 4523 meter:update / 4524 meter:status / 4525 meter:change / 4526 meter:changes / 4527 meter:stats；4531 apply:create / 4532 apply:page / 4533 apply:audit。perm 码前缀 `asset:`（customer:* flower 4510 子行，meter:* 挂 4520/4530，apply:* 挂 4530）。

`sys_role_menu`：role 2001(admin) 授全部 20 行；operator(2002) 不授（403 负检查偏正面样本）。

## 7. HTTP 分型与机制接线（沿用 Step 0，零新框架）

- HTTP 分型照 D-S0-1：协议级 400/401/403/404/409/429 → HTTP 同码；业务级 500/1000 → 200+body code
- `@ss.hasPermi` 拒绝 → rethrow → ExceptionTranslationFilter → JsonAccessDeniedHandler 403（实测已通）
- updateFill 无条件覆填 update_time（D-S0-2）；乐观锁 version 由 MP @Version 承担
- @OperLog 全写端点 10 处挂（§5 ✓ 列）；module-system 同款切面
- **禁新增 ResultCode 枚举**（防漂移守卫）；缺语义码时映射最接近的既有码（404→DATA_NOT_FOUND、409→DATA_ALREADY_EXISTS、400→VALIDATE_FAILED）

## 8. 测试计画（~20 case，Mockito-only；禁 Redis/DB 直连）

| # | 测试类 | case |
|---|---|---|
| 1..5 | CustomerServiceImplTest | page keyword 模糊 / save 编号重复 409 / update hasText 口径 / updateStatus 合法值落数据 + 非法 400 / delete 逻辑删 |
| 6..11 | CustomerApplyServiceImplTest | create 类型非法 400 / 过户缺 new_owner 400 / 同客户重复 pending 409 / 单号格式+递增 / audit 过户改名称+phone / audit 销户置 CLOSED / audit 驳回 ST_REJECTED |
| 12..19 | MeterInfoServiceImplTest | updateStatus 值域边界 / changeMeter 换表三断言（新表 copy+旧表 status→3+record insert）/ changeMeter 维修 status→0 / changeMeter 拆表 status→4 / changeMeter 旧表缺失 404 / changes 查询口径 / stats 各状态+故障率 / save meter 编号唯一 |
| 20 | CustomerServiceImplTest(profile) | profile 返回 档案+meters+changes+applies 四资产段标志 |

已知限制（登记非阻塞）：apply 单号 `当日计数+1` 高并发窗口（旧同款，低流量场景接受）；create_by/update_by 无填充。

## 9. Gate 收口标准（设计 §9 口径）

1. `mvn clean verify` 全模块全绿（计数=100 基线+module-asset 新增，plan 落实时按实际数入账）
2. 应用可启动，Flyway 至 v5（v4/v5 rows success=1）
3. 冒烟链（HTTP 运行级实录）：admin 登录 → 建客户 → 建水表 → 表务动作（换表）→ 台账（GET /changes + /stats + 客户 profile 四段可见）→ operator 访问写端点 → 403 JSON
4. docker exec mysql 实证 t_customer/t_meter_info/t_meter_change 行落库 + update_time 前移

## 10. 非目标（本步不做）

客户360 跨域段；Excel 导入（旧 excel 包 6 文件）；upsertFromData/Kafka/适配器（step 5）；Notice/RepairOrder/Alarm/Inspection/DataLineage/FieldMapping/DataSyncRecord 等域；前端切换；装/模块停启演练（step 5/6）。

## 11. 登记备查

- 设计呈现稿 D-A4 笔误 14→实际 BUTTON 16（本 spec §6 为准）
- profile 资产域段口径以 Map 契约（keys：customer/meters/changes/applies），跨域 keys 注释占位待补
- operator 取 username 契约 principal=Long userId / credentials=username（Step 0 JwtAuthenticationFilter 事实）
- 客户/水表 status 语义（0 正常在用起点，止值高）与 sys 域不同，忠实旧仓
