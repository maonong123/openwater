# 已有功能打磨设计（A → B → C）

日期：2026-09-06  
范围：`water-supply-platform` + `water-web`  
不做：MQTT / GIS / 水质 / 真实 DMA / 新微服务 / 网关 JWT 过滤器 / Nacos 服务发现 / Feign

## 1. 背景与目标

平台营收与运营页面已上线，但若干已宣称功能实际不可用或数据不可信：

- 一键启动缺少用户服务，登录链路断
- 抄表提交、出账、对账写接口标了 `@InternalApi`，前端只带 JWT，页面按钮 403
- 支付标成功后账单核销失败只打日志，营收状态分裂
- Kafka 只分发 meter/bill；接入记录落库即 SUCCESS，`fail_reason` 不写
- 客户 upsert 只插不更新；对账对不一致账单重复插行
- 导出与列表筛选不一致；部分前端 `id` 仍是 `number`；JWT 密钥硬编码；README 与实现不符

目标：按 A → B → C 依次把现有功能做可信、可操作，不扩新业务域。

## 2. 总体方案

采用**方案 2：同一写接口双鉴权**。

`@InternalApi` 含义改为：

- 携带合法 `X-Internal-Secret` → 通过（Kafka / 支付联动 / 定时任务）
- 否则走现有 JWT / Sa-Token 登录校验
- secret 不下发浏览器

实施分三批，每批可独立验收；后一批可依赖前一批。

## 3. 阶段 A（P0）：核心链路可跑通

### A1. 启动脚本补用户服务

文件：`water-supply-platform/start-all.sh`

在 billing 之后增加：

```
start_jar "water-service-user" "${ROOT_DIR}/water-service-user/target/water-service-user-1.0.0-SNAPSHOT.jar" 8087
```

注释改为「网关、数据中心、6 个业务服务」。不改 `docker-compose.yml`。

### A2. `@InternalApi` 双鉴权 + 错误字段对齐

文件：`water-common/.../security/AuthInterceptor.java`

`preHandle` 对标注 `@InternalApi` 的方法：

1. 若 `X-Internal-Secret` 与 `water.internal.secret` 常量时间相等 → 放行
2. 否则执行与非 Internal 相同的 JWT / Sa-Token 逻辑
3. secret 错误且无有效登录 → 403「内部接口需要有效的 X-Internal-Secret 或登录态」

`writeUnauthorized` 同时写 `message` 与 `msg`（前端 `request.ts` 读 `message`，旧调用可能读 `msg`）。

保持 `@InternalApi` 标注的接口不变（不拆新 URL）：

- `POST /meter/submit`
- `POST /billing/generate`、`/generate-batch`、`/settle`、`/rollback`
- `POST /reconcile/run`

前端 billing / meter / reconcile 写 API URL 不改。

### A3. 支付与账单同成败

文件：`water-service-payment/.../PaymentServiceImpl.java`

**paySuccess**

- `billNo` 为空：保持现行为，支付单标成功（2），不调账单
- `billNo` 非空：先 `POST {billing}/billing/settle`（带 secret），解析响应 JSON 的 `code`，仅当 HTTP 未抛错且 `code==200` 才把支付单标 2 并写入 `tradeNo`/`payTime`
- settle 失败：抛 `BusinessException`，支付单保持原状态（通常为 0），前端能看到错误

**refund**

- 仅 `payStatus==2` 可退（已有）
- `billNo` 非空：先 `POST /billing/rollback`，`code==200` 后才把支付单标 4
- rollback 失败：抛 `BusinessException`，支付单保持 2

远程调用与本地库无法 2PC：以「未确认对端成功则不改本地终态」为唯一保证。settle 已成功但本地更新失败的极端情况只打 error 日志，本轮不做补偿任务。

`/payment/success`、`/refund` 本轮不加更严角色限制（演示页按钮继续用 JWT）。

### A 验收

- `start-all.sh` 启动后 `/api/user/user/login` 可用
- 登录后抄表提交、生成账单、执行对账不再 403，错误提示有中文 `message`
- 对存在账单的支付单点「支付成功」后账单必核销；人为让账单服务不可达时，支付单仍为待支付

## 4. 阶段 B（P1）：接入与对账可信

### B1. 批次状态机

状态枚举沿用：`0 PENDING / 1 PROCESSING / 2 SUCCESS / 3 FAILED`。

`DataSyncService.saveSyncRecord`：

- 插入后状态为 **PROCESSING(1)**，不写 SUCCESS
- `fail_reason` 先空；`sync_start_time` 按现逻辑

新增 `markResult(Long id, int status, String failReason)`：

- 写 `status`、`fail_reason`（截断至 500 字符，列长 512）、`sync_end_time=now`
- 仅允许将记录从 PROCESSING/FAILED 更新为 SUCCESS 或 FAILED

`CompanyDataConsumer.onMessage`：

1. 按 `batchNo` 查已有记录（表有 `uk_batch_no`）
2. 已 SUCCESS → 跳过（防 Kafka 重投重复入业务）
3. 无记录 → `saveSyncRecord` 得 PROCESSING
4. 有 PROCESSING/FAILED → 复用该行，重试分发
5. `dispatch` 结束后 `markResult`
6. 解析/未捕获异常 → 若已有记录则 `markResult(FAILED, 异常信息)`；尚无记录且 `batchNo` 可用则先落一条 FAILED

`POST /data-access/save`（同步落库、不分发）：`saveSyncRecord` 后立刻 `markResult(SUCCESS, null)`，避免永远停在 PROCESSING。

`POST /data-access/report` 仍只发 Kafka，由消费者落库与回写。

分发结果规则：

| 情况 | status | failReason |
|------|--------|------------|
| dataList 非空且 fail==0 | 2 | null |
| 部分失败 | 3 | `成功{ok}/失败{fail}：{首条异常摘要}` |
| 全失败 | 3 | 首条或汇总摘要 |
| dataList 空 | 3 | `dataList 为空` |
| HTTP 未抛错但 `Result.code != 200` | 该条计 fail | 使用 `Result.message` |

### B2. 分发补齐

`CompanyDataConsumer.dispatch` 增加配置：

- `water.dispatch.payment-url` 默认 `http://127.0.0.1:8084`
- `water.dispatch.iccard-url` 默认 `http://127.0.0.1:8085`

| dataType | 动作 |
|----------|------|
| meter | 已有：upsert 客户 + `POST /meter/submit` |
| bill | 已有：upsert 客户 + `POST /billing/generate` |
| payment | 反序列化 `PaymentOrder`，`POST {payment}/payment/create` |
| iccard | 反序列化 `IcCard`，`POST {iccard}/iccard/open` |
| company | 反序列化 `WaterCompany`，进程内 `WaterCompanyService.registerCompany` |
| 其他 | 该条 fail，原因 `未知 dataType` |

幂等（重试安全）：

- **payment**：`createPayment` 若入参 `paymentNo` 已存在则返回已有单，不新建；若 `paymentNo` 非空且不存在则使用该号，不再覆盖生成
- **iccard**：目标卡号已存在则视为成功（不重复开卡）
- **company**：`companyCode` 已存在则视为成功（不抛「编码已存在」到批次失败）

未知 dataType 或单条 JSON 解析失败计入 fail，不中断其余条。

### B3. 客户 upsert 合并

`CustomerServiceImpl.upsertFromData`：

- `customerNo` 空 → return
- 不存在 → 按现逻辑插入（类型/用水性质默认 1，状态正常）
- 已存在 → 仅当入参非空时更新 `customerName`、`companyCode`；不改 `customerType`、`waterUseType`、`status`、`deleted`

### B4. 对账按 billNo 复查

`ReconcileServiceImpl`：

- 仍跳过无成功支付单的账单
- 仍跳过最新记录已为一致（status=1）的 `billNo`
- 若该 `billNo` 已有不一致（status=2）行：更新差额、状态、时间、本批次号，不 insert
- 无历史行：insert
- `reconcileBatch` 对调用方传入的列表同样按 `billNo` upsert，避免手动入参制造重复

查询「已有行」取该 `billNo` 最近一条（`id` 或 `reconcile_time` 倒序 limit 1）。

### B 验收

- 上报 payment / iccard / company 且 dataList 合法 → 业务表有数据，接入记录 SUCCESS
- 故意让下游 8082 停掉后上报 meter → 记录 FAILED，质量页失败 TOP5 非空
- 同一 customerNo 再次接入改名 → 档案名称更新
- 同一不一致账单连续点两次「执行对账」→ 该 billNo 仍一条记录，时间/差额被更新

## 5. 阶段 C（P2）：体验与安全对齐

### C1. 前端雪花 ID 用字符串

将下列接口的 `id` 改为 `string` 或 `string | number`，路径参数一律 `String(id)`：

- `water-web/src/api/customer.ts`：`id`、`updateCustomerStatus`、`deleteCustomer`、`customerProfile`
- `water-web/src/api/alarm.ts`：`id`、`handleAlarm`
- `water-web/src/api/meter.ts`：`markNormal`
- `water-web/src/api/company.ts`：`deleteCompany`、`updateCompanyStatus`
- `water-web/src/types/index.ts` 中业务实体 `id`

已是 `number | string` 的 inspection / workorder / notice / meterinfo 保持。

### C2. 筛选与导出同一条件

| 模块 | 后端 | 前端 |
|------|------|------|
| 账单 | `GET /billing/export` 增加可选 `status`；`listForExport(status)` 与 page 同条件 | `exportBillingExcel(status)` 传入当前筛选 |
| 支付 | `/payment/page` 已有 `payStatus`，不改 | 页头增加支付状态下拉 |
| 对账 | `/reconcile/page` 已有 `status`，不改 | 页头增加结果下拉（一致/不一致） |
| 接入 | `/data-access/page` 增加可选 `status`、`dataType`（已有 `companyCode`） | 增加状态、数据类型筛选；公司编码输入若尚无则一并补上 |

抄表 / 报警 / 工单 / 巡检已对齐，不改。

### C3. JWT 密钥可配置 + 文档对齐

- `JwtUtil`、`JwtConfig` 均改为 `@Value("${water.jwt.secret:water-platform-secret-key-must-be-at-least-256-bits-long}")`，默认值与现网一致，避免本地立刻掉登录
- 两处必须读同一配置项；算法保持 HS256，过期仍 30 天
- `water-service-user` 的 `application.yml` 增加 `water.jwt.secret`（可被环境变量覆盖）
- README §8.8.1：删除「L1 AuthGatewayFilter 校验 JWT」；改为 L1 只透传、L2 `AuthInterceptor` 验 JWT；算法改为 HS256；补充 `@InternalApi` = secret **或** JWT
- 本轮不实现网关 JWT 过滤器，不引入 Nacos/Feign，不删除未使用依赖

### C4. 看板失败提示

`dashboard/index.vue` 的六处请求均走 `request.ts`，拦截器已在 `code !== 200` 或网络错误时 `ElMessage.error`。本项只删除这六处 `console.error`，**页面不再补第二次 toast**，避免重复弹窗。验收标准仍是：接口失败时用户能看到一条错误提示。

### C5. 支付回调权限

明确不改：`/payment/success`、`/refund` 维持登录可调。

### C 验收

- 账单筛「未缴」再导出，Excel 仅未缴
- 支付 / 对账 / 接入可按状态（及接入 dataType）过滤
- 超长雪花 ID 的客户启停/删除/360、报警处置命中正确行
- 改 `water.jwt.secret` 后新旧密钥不能混用（新登录签发与校验一致）
- README 与代码对网关职责、HS256、双鉴权的描述一致

## 6. 错误处理约定

- 业务失败继续走 `Result` / `BusinessException` + `GlobalExceptionHandler`
- 拦截器 401/403：HTTP 仍 200，body `code` 为 401/403，同时有 `message` 与 `msg`
- Kafka 消费不向 broker 抛异常（避免毒消息死循环）；失败只回写批次 FAILED
- `fail_reason` 去掉堆栈，只留异常类简名 + message，最长 500 字

## 7. 测试要点

手工（每阶段结束做对应项）：

1. A：`start-all.sh` 含 8087；登录 admin；抄表提交、生成账单、执行对账成功
2. A：创建支付 → 支付成功 → 账单已缴；停 billing 再支付成功 → 接口报错且支付单仍待支付
3. B：数据接入页分别上报 meter/bill/payment/iccard/company JSON，业务页能查到
4. B：停 meter 后上报 meter，接入记录失败且质量 TOP5 有原因
5. B：改名再上报同一客户号，档案名称变
6. B：造一笔金额不一致对账，连点两次执行对账，该账单仍一行
7. C：账单筛选导出；支付/对账/接入筛选；客户/报警用列表返回的 id 操作成功
8. C：看板接口失败时页面有 toast

不强制本轮补自动化测试；若改 `AuthInterceptor` / `PaymentServiceImpl` / `ReconcileServiceImpl` 已有单测则同步改断言。

## 8. 涉及文件（预期）

后端：

- `start-all.sh`
- `water-common/.../AuthInterceptor.java`
- `water-common/.../JwtUtil.java`
- `water-service-user/.../JwtConfig.java`
- `water-service-user/.../application.yml`
- `water-service-payment/.../PaymentServiceImpl.java`
- `water-service-payment/.../PaymentService.java`（若调整 create 语义）
- `water-data-center/.../CompanyDataConsumer.java`
- `water-data-center/.../DataSyncService.java` / `DataSyncServiceImpl.java`
- `water-data-center/.../DataAccessController.java`
- `water-data-center/.../CustomerServiceImpl.java`
- `water-data-center/.../application.yml`（dispatch URL）
- `water-service-reconcile/.../ReconcileServiceImpl.java`
- `water-service-billing/.../BillingController.java` / `BillingService.java` / `BillingServiceImpl.java`
- `README.md`（§8.8 与启动模块列表）

前端：

- `src/api/customer.ts`、`alarm.ts`、`meter.ts`、`company.ts`、`billing.ts`
- `src/types/index.ts`
- `src/views/billing/index.vue`、`payment/index.vue`、`reconcile/index.vue`、`dataAccess/index.vue`、`dashboard/index.vue`

## 9. 明确不做

- 新协议适配器、字段映射 UI、数据血缘产品化
- 网关层 JWT 强制校验
- 把 Nacos / Feign 真正用起来
- 支付成功/退款的细粒度 RBAC
- 抄表/出账在业务表上的完整幂等键（本轮仅靠批次 SUCCESS 跳过重投）
- GIS / 水质 / 真实 DMA / MQTT
