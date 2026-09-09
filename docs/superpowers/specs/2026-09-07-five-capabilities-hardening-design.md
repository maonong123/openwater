# 五项平台能力设计（Nacos/Feign、网关JWT、协议适配、血缘、支付RBAC、业务幂等）

日期：2026-09-07
范围：`water-supply-platform`（微服务 + 网关）+ `water-web`（前端）
前置条件：本地已部署可用的 Nacos 服务

## 1. 背景与目标

平台登录、抄表、出账、对账等链路已可用，但以下已宣称能力仍是半成品或缺失：

- 网关仅静态端口路由、不做 JWT 校验，鉴权全部下沉在各业务服务
- Nacos / Feign 已引入依赖但未真正使用（网关路由写死 IP:PORT，跨服务调用用 RestTemplate 直连固定端口）
- 数据接入只有固定的 `dataList` JSON 解析分发，无协议抽象、无字段映射配置、无血缘追溯
- `/payment/success`、`/payment/refund` 仅有登录校验，无角色限制
- 抄表 `submitMeterRead`、出账 `generateBill` 每次直接 `save`，重复上报会插入重复业务数据（目前仅靠批次 SUCCESS 跳过重投）

目标：把上述五项按阶段做成真实、可配置、可追溯、可鉴权、可幂等，不引入新业务域，不改整体微服务划分。

## 2. 总体方案与阶段划分

按依赖关系分 4 阶段，每阶段独立可验收：

| 阶段 | 主题 | 依赖 |
|------|------|------|
| 1 | 真实启用 Nacos+Feign、网关 JWT 强制校验 | 无（其余阶段前置） |
| 2 | 协议适配器 + 字段映射 UI + 链路级数据血缘 | 阶段 1（Feign 客户端可用） |
| 3 | 支付成功/退款细粒度 RBAC | 阶段 1（JWT 带 roleKey） |
| 4 | 抄表/出账业务表完整幂等键 | 无 |

新增表：`t_field_mapping`、`t_data_lineage`，以及用户-角色关联新增 `paymanager` 角色。
新增组件：网关 JWT `GlobalFilter`、`@RequireRoles` 注解、Feign 客户端组、`ProtocolAdapter` SPI。

## 3. 阶段 1：Nacos + Feign 真实启用 + 网关 JWT 强制校验

### 3.1 Nacos 服务发现与网关负载均衡

各业务服务与网关均已有 `spring-cloud-starter-alibaba-nacos-discovery` 依赖。补齐/统一注册配置：

- 各服务 `application.yml`（或 Nacos 上的共享配置）配置：
  ```yaml
  spring:
    cloud:
      nacos:
        discovery:
          server-addr: 127.0.0.1:8848
          namespace: water
  ```
- 网关路由由 `uri: http://127.0.0.1:<port>` 改为 `uri: lb://<service-name>`，去掉写死的端口，依靠服务发现转发。服务名沿用现有 `spring.application.name`：
  `water-data-center`(8081)、`water-service-meter`(8082)、`water-service-reconcile`(8083)、`water-service-payment`(8084)、`water-service-iccard`(8085)、`water-service-billing`(8086)、`water-service-user`(8087)。
- 本地未注册的探测兜底不在本轮做；服务需先成功注册到 Nacos 再联调。

### 3.2 Feign 客户端组（water-common 或各服务）

目标：把 `CompanyDataConsumer` 与支付联动中的 RestTemplate 直连替换为声明式 Feign 客户端，内部调用仍带 `X-Internal-Secret`。

- 新增 `@FeignClient` 接口，全部 `@PostMapping` 携带固定 `X-Internal-Secret` 头（通过 `RequestInterceptor` 统一注入，密钥读 `water.internal.secret`）：
  - `MeterClient`：`POST /meter/submit`
  - `BillingClient`：`POST /billing/generate`、`POST /billing/settle`、`POST /billing/rollback`
  - `PaymentClient`：`POST /payment/create`
  - `IcCardClient`：`POST /iccard/open`
  - `UserClient`：`GET /user/roles`（供阶段 3 RBAC 与网关/服务查询角色）
- Feign 响应类型用 `Result<T>`，调用方判断 `code==200` 决定成功/失败（沿用现 `ResultJson` 约定）。
- `pom` 需补 `spring-cloud-starter-openfeign` 依赖并 `@EnableFeignClients`。
- 网关与业务服务均依赖 water-common，Feign 客户端集中放 water-common 便于复用。

### 3.3 网关 JWT 强制校验

- 网关 `pom` 加入 `jjwt-api/impl/jackson` 依赖与 `water.jwt.secret` 配置项（与用户服务/各服务用同一密钥）。
- 新建 `GlobalFilter`（`Ordered.HIGHEST_PRECEDENCE`，早于 `InternalAuthGatewayFilter`）：
  1. OPTIONS 预检直接放行。
  2. 白名单放行（与 `AuthInterceptor.isWhitelistUri` 对齐，按网关完整路径）：`/api/user/user/login`、`/api/user/user/register`、`/api/user/login`、`/api/user/register`、`/api/auth/**`、`/doc.html`、`/swagger-resources/**`、`/v3/api-docs/**`、`/webjars/**`、`/favicon.ico`、`/actuator/**`。
  3. 携带有效 `X-Internal-Secret` → 放行（内部调用，网关只透传不下发）。
  4. 携带合法 JWT（`Authorization: Bearer`，用共享密钥验签且未过期）→ 放行。
  5. 其余 → 返回 401/403 标准 JSON `{code, message, msg, data:null}`。
- 网关只验签名与有效期，不解析角色；角色校验仍在各服务完成。验证逻辑从 `AuthInterceptor` 抽公共静态方法复用，避免两处密钥不一致。

### 3.4 登录签发追加 roleKey

- `JwtConfig`（用户服务签发侧）签名时在 claims 追加 `roleKey`（`water-common` 的 `JwtUtil.verify` 不变）。
- 多角色用户：追加 `roleKeys` 数组 claim，`@RequireRoles` 判交集；单角色用户只写 `roleKey` 兼容。
- 现有 `/user/login` 返回体结构不变（token 仍是同一 JWT），前端无需改登录逻辑。

### 3.5 阶段 1 验收

- 各服务注册到 Nacos，网关经 `lb://` 路由可达（登录、业务接口可用）
- 跨服务 Feign 调用（接入分发、支付联动）带内部密钥成功
- 不带 token 访问非白名单接口 → 网关返回 401；伪造/过期 JWT → 401；带有效 JWT 或内部密钥 → 放行
- 白名单（登录、文档、健康检查）无需 token 可达

## 4. 阶段 2：协议适配器 + 字段映射 UI + 链路级数据血缘

### 4.1 适配器 SPI（water-data-center）

```java
public interface ProtocolAdapter {
    String protocol();                       // 协议名：http-json / csv
    StandardRecord parse(String raw, Map<String,String> context);
}
```
- `StandardRecord`：归一化的中间结构，含 `dataType`、字段 Map、来源信息（协议、原始文本摘要）。
- 适配器注册表：`Map<String, ProtocolAdapter>`，按协议名解析；未知协议抛业务异常并记入血缘失败。
- 首批实现：
  - `HttpJsonAdapter`：解析外部上报的 HTTP/JSON 载荷。
  - `CsvAdapter`：解析上传的 CSV 文件内容（按 `companyCode,dataType,batchNo` + 业务列）。
- 数据接入上报链路改走适配器：`/data-access/report`、`/data-access/save` 入参扩展为可携带 `protocol`（默认 `http-json` 兼容现状），先经适配器解析为 `StandardRecord`，再做字段映射，最后走 Kafka/落库。

### 4.2 字段映射存库与后端 CRUD

新表 `t_field_mapping`：

```sql
id BIGINT PK, protocol VARCHAR(32), data_type VARCHAR(32),
source_field VARCHAR(128), target_field VARCHAR(128),
transform VARCHAR(64),          -- 转换：none/trim/upper/lower/number 等
enabled TINYINT, version INT,   -- 版本化，同协议+类型可多版本
create_time, update_time, deleted
```

- 后端 `FieldMappingController`：分页查询、按 `protocol+dataType` 查询启用映射、新增/修改/删除/启停。写操作要求登录（可进一步 `@RequireRoles({"admin"})`）。
- 映射应用：适配器产出 `StandardRecord` 后，按 `protocol+dataType` 的启用映射把 source 字段映射到 target 字段，未配置映射的字段保持原 key 直通。
- 映射应用失败（target 冲突、转换失败）记入该批次血缘失败原因，单条失败不阻断整批。

### 4.3 链路级数据血缘

新表 `t_data_lineage`：

```sql
id BIGINT PK, batch_no VARCHAR(64), company_code VARCHAR(64), data_type VARCHAR(32),
protocol VARCHAR(32), sync_record_id BIGINT,       -- 关联 t_data_sync_record.id
target_entity VARCHAR(64),                          -- 落库业务表/实体
target_biz_no VARCHAR(64),                          -- 下游业务单号（如 meterNo/billNo/paymentNo）
status TINYINT,                                     -- 0成功 1失败
fail_reason VARCHAR(500), node_no INT,              -- 链路节点顺序
create_time
```

- 在「接入受理 → 适配解析 → 字段映射 → 分发/落库 → 下游单号」各环节写血缘行，构成链路。
- `t_data_sync_record` 仍是批次主记录；`t_data_lineage` 记录每一条目的流向，两者用 `sync_record_id` 关联。
- 血缘写入与业务分发同事务或紧随其后；失败时写 `fail_reason` 并把批次状态置失败（沿用阶段 B 的 `markResult`）。

### 4.4 前端：字段映射配置 + 数据血缘

- 数据接入页（`views/dataAccess/index.vue`）新增两个 Tab/卡片：
  - **字段映射配置**：表格展示 `protocol+dataType+sourceField+targetField+transform+enabled`，行内编辑 + 新增 + 启停；保存调用后端 CRUD。
  - **数据血缘**：选择批次号或公司编码，按 `node_no` 顺序展示链路图（接入→适配→映射→分发→落库/单号），用 Element Plus 步骤条或简单列表 + 状态标签。
- 新增前端 `api/fieldMapping.ts`、`api/lineage.ts` 封装对应接口。

### 4.5 阶段 2 验收

- 通过 HTTP/JSON 上报数据，可在字段映射页配置映射后正确落库（含字段改名/trim/数值转换）
- CSV 文件上传解析，按公司/类型/批次接入
- 数据血缘页能看到「批次→适配→映射→分发→下游单号」完整链路，失败环节有原因
- 未配置映射的数据仍能按原字段直通（向后兼容）

## 5. 阶段 3：支付成功/退款细粒度 RBAC

### 5.1 角色与数据

- `t_sys_role` 新增 `paymanager`（支付/退款操作员）；`t_sys_user_role` 可按用户分配。
- 登录 JWT 已带 `roleKey`/`roleKeys`（阶段 1）。

### 5.2 注解与拦截器

- `water-common` 新增 `@RequireRoles(String[] value)`，目标方法级。
- `AuthInterceptor.preHandle`：登录校验通过后，若方法标注 `@RequireRoles`，读取请求用户角色（优先从 JWT `roleKeys`/`roleKey` claim，未命中再回退 `UserClient` 查询），无交集返回 403。
- `@InternalApi` 分支：内部密钥放行时跳过角色校验（系统内部调用不受业务角色限制）。

### 5.3 应用点与前端

- `PaymentController`：`/success`、`/refund` 加 `@RequireRoles({"admin","paymanager"})`。`/create` 保持 `@InternalApi`。
- 前端 `views/payment/index.vue` 按 `userStore.roleKey` 控制「支付成功」「退款」按钮显隐（admin/paymanager 可见）。

### 5.4 阶段 3 验收

- 无角色/operator 用户调 `/payment/success`、`/refund` → 403
- admin 与 paymanager 用户可正常支付成功/退款
- 前端非支付角色看不到操作按钮
- 系统内部（Feign 带内部密钥）调用不受角色限制

## 6. 阶段 4：抄表/出账完整幂等键

### 6.1 抄表幂等

- 自然键：`customerNo + meterNo + readTime`。
- `submitMeterRead`：`customerNo/meterNo/readTime` 任一为空则抛业务异常（写接口必须携带幂等键）；先按自然键查重，已存在直接返回已有记录；不存在则插入。
- 数据库建唯一索引 `uk_meter_natural(customer_no, meter_no, read_time)`，唯一冲突（并发）捕获后返回已有记录，不抛错。

### 6.2 出账幂等

- 自然键：`customerNo + billMonth`。
- `generateBill`：`customerNo/billMonth` 为空则抛业务异常；先按自然键查重，已存在返回已有；不存在则插入并生成 `billNo`。
- `generateBatch` 循环内幂等逻辑复用 `generateBill`（同批重复自然键不重复插）。
- 唯一索引 `uk_bill_natural(customer_no, bill_month)` 兜底并发。

### 6.3 幂等冲突语义

- 在批次消费/手动上报场景，自然键重复按「成功」处理（返回已有记录），不记失败、不重复插入业务数据。
- 幂等判断发生在业务服务内，与阶段 B 的「批次 SUCCESS 跳过重投」双层防护互补。

### 6.4 阶段 4 验收

- 同一 `customerNo+meterNo+readTime` 连续提交两次 → 仅一条抄表记录，第二次返回已有记录
- 同一 `customerNo+billMonth` 连续出账两次 → 仅一条账单
- 缺幂等键字段时抛中文错误，不插入

## 7. 错误处理约定

- 网关 401/403：HTTP 仍 200，body `{code, message, msg, data:null}`，与现有 `writeUnauthorized` 一致。
- 网关/拦截器均读同一 `water.jwt.secret`，避免密钥不一致。
- 适配/映射失败不抛未捕获异常；单条失败记入血缘并计入批次失败，不影响其余条。
- 幂等冲突按成功返回已有记录，不向批次写失败。
- 内部密钥错误且无有效登录 → 403（沿用现有约定）。

## 8. 测试要点（每阶段收尾做对应项）

1. 阶段 1：Nacos 注册列表含全部服务；网关 lb:// 路由可达；无 token 401、有效 token 放行、内部密钥放行。
2. 阶段 1：接入分发/支付联动经 Feign + 内部密钥成功。
3. 阶段 2：配置字段映射后 HTTP/JSON 与 CSV 数据按映射落库；血缘链路完整；未配置映射兼容。
4. 阶段 3：operator 403、admin/paymanager 放行；内部调用不受限；前端按钮显隐正确。
5. 阶段 4：抄表/出账重复提交仅一行；缺幂等键报中文错误。
6. 回归：登录、抄表提交、出账、对账、支付成功/退款全链路不因改造回归。

关键单测（若已有相关单测则同步改断言）：网关 JWT 校验（有效/无效/过期/内部密钥）、`@RequireRoles` 判定、抄表/出账幂等查重与唯一冲突捕获。

## 9. 涉及文件（预期）

后端：

- 根 `pom.xml`、`water-common/pom.xml`、`water-gateway/pom.xml`（feign/jjwt 依赖）
- `water-common`：`security/JwtUtil.java`（抽公共校验）、`security/RequireRoles.java`（新）、`security/AuthInterceptor.java`（角色校验）、`feign/*.java`（新客户端）、`feign/FeignRequestInterceptor.java`（新）
- `water-gateway`：`config/AuthGatewayFilter.java`（新）、`application.yml`（lb:// 路由、jwt secret、nacos）
- 各业务服务：`application.yml`（nacos 注册）
- `water-service-user`：`JwtConfig`（追加 roleKey）、`UserController`/`UserService`（角色查询、paymanager 种子）
- `water-data-center`：`adapter/ProtocolAdapter.java`、`adapter/HttpJsonAdapter.java`、`adapter/CsvAdapter.java`、`adapter/AdapterRegistry.java`、`entity/FieldMapping.java`、`entity/DataLineage.java`、`mapper/*.java`、`service/FieldMappingService.java`、`service/DataLineageService.java`、`controller/FieldMappingController.java`、`controller/DataLineageController.java`、`controller/DataAccessController.java`（协议入参）、`kafka/CompanyDataConsumer.java`（Feign 化 + 血缘）
- `water-service-payment`：`controller/PaymentController.java`（@RequireRoles）、`service/impl/PaymentServiceImpl.java`（Feign 化）
- `water-service-meter`：`service/impl/MeterReadServiceImpl.java`（幂等）
- `water-service-billing`：`service/impl/BillingServiceImpl.java`（幂等）
- `sql/init.sql`：`t_field_mapping`、`t_data_lineage`、`paymanager` 角色种子、抄表/出账唯一索引
- `README.md`：网关职责、Nacos/Feign、协议适配、血缘、RBAC、幂等描述对齐

前端（`water-web`）：

- `src/api/fieldMapping.ts`、`src/api/lineage.ts`（新）
- `src/api/payment.ts`（如需按角色/权限字段）
- `src/views/dataAccess/index.vue`（字段映射 + 血缘视图）
- `src/views/payment/index.vue`（按钮权限）
- `src/store/user.ts`、`src/directives/permission.ts`（若需按钮指令扩展）

## 10. 明确不做

- 协议字段映射的任意脚本/表达式引擎（transform 仅白名单内置转换）
- 字段级血缘（本轮只做到链路级，`t_data_lineage` 的 `target_field` 预留不落地）
- 数据血缘 UI 的复杂图形库（用 Element Plus 步骤条/列表）
- 网关解析角色做细粒度鉴权（角色校验仍在各服务）
- 抄表/出账幂等的异步补偿与死信重试
- 迁移既有历史数据到 `t_data_lineage`
- 阶段 1 中为未注册服务做本地端口兜底探测
