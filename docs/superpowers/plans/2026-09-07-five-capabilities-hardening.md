# 五项平台能力实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` (recommended) or `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox syntax for tracking.

**Goal:** 在不改变现有微服务边界的前提下，完成真实 Nacos/Feign、网关 JWT 强校验、HTTP/JSON+CSV 协议适配与可配置字段映射、链路级血缘、支付 RBAC，以及抄表/出账业务幂等。

**Architecture:** 先统一服务发现和共享鉴权基础，再将数据接入拆成适配器、映射、分发、血缘四层；支付权限由共享方法注解和 JWT 角色声明执行；抄表与账单分别用数据库唯一索引和服务层查重提供双重幂等。每个阶段都以编译、接口联调和手工验收闭环。

**Tech Stack:** Java 17, Spring Boot 3.2, Spring Cloud Gateway, Spring Cloud Alibaba Nacos, OpenFeign, JJWT 0.12.6, MyBatis-Plus, Kafka, MySQL 8, Vue 3, TypeScript, Element Plus, Vite。

---

## 文件责任地图

- 网关：`water-gateway/src/main/java/com/water/supply/config/AuthGatewayFilter.java` 负责入口 JWT/内部密钥校验；`application.yml` 负责 `lb://` 路由和 Nacos 参数。
- 共享安全：`water-common/src/main/java/com/water/supply/security/RequireRoles.java`、`AuthInterceptor.java`、`JwtUtil.java` 负责方法级角色与统一验签。
- 共享调用：`water-common/src/main/java/com/water/supply/feign/` 负责客户端接口与内部密钥拦截器；各启动类负责 `@EnableFeignClients`。
- 接入中心：`water-data-center/.../adapter/` 只负责协议解析和字段映射；`CompanyDataConsumer` 只负责分发、Feign 调用、血缘回写。
- 前端接入：`water-web/src/api/fieldMapping.ts`、`lineage.ts` 封装接口；`views/dataAccess/index.vue` 增加配置和血缘视图。
- 业务幂等：`MeterReadServiceImpl` 和 `BillingServiceImpl` 负责自然键查重；`sql/init.sql` 负责唯一索引。

---

## Task 1: 建立可重复执行的验证基线

**Files:**
- Modify: `water-supply-platform/pom.xml`
- Modify: each module `pom.xml` only if test dependency is absent
- Create: `water-common/src/test/java/com/water/supply/security/JwtUtilTest.java`
- Create: `water-service-meter/src/test/java/com/water/supply/service/MeterReadServiceImplTest.java`
- Create: `water-service-billing/src/test/java/com/water/supply/service/BillingServiceImplTest.java`

- [ ] **Step 1: Add the test dependency once at the parent level**

在父 POM 的依赖管理/公共依赖中加入 `spring-boot-starter-test`，保持 JUnit 5、Mockito 与 AssertJ 版本由 Spring Boot 管理；不要给每个模块重复声明版本。

- [ ] **Step 2: Add focused failing tests for pure security and idempotency contracts**

测试必须覆盖：JWT 正确密钥可验证、篡改 token 拒绝；相同抄表自然键返回已有记录；相同账单自然键返回已有记录。数据库测试用 Mockito stub `lambdaQuery`/mapper，不依赖真实数据库。

- [ ] **Step 3: Run the baseline tests**

Run: `cd /d/shuiwu/water-supply-platform && mvn -q test`
Expected: 新增测试在实现变更前至少有明确失败断言；现有模块无隐藏编译错误。

- [ ] **Step 4: Record baseline build output**

Run: `mvn -q -DskipTests package`
Expected: 当前基线若失败，记录首个真实编译错误，后续任务不得把它误判为新回归。

---

## Task 2: 真实启用 Nacos 服务发现和 Feign

**Files:**
- Modify: `water-gateway/src/main/resources/application.yml`
- Modify: `water-service-user/src/main/resources/application.yml`
- Modify: all other service `src/main/resources/application.yml`
- Modify: `water-gateway/src/main/java/com/water/supply/GatewayApplication.java`
- Modify: `water-data-center/src/main/java/com/water/supply/DataCenterApplication.java`
- Modify: `water-service-payment/src/main/java/com/water/supply/PaymentApplication.java`
- Modify: `water-service-meter/src/main/java/com/water/supply/MeterApplication.java`
- Modify: `water-service-billing/src/main/java/com/water/supply/BillingApplication.java`
- Modify: `water-service-iccard/src/main/java/com/water/supply/IcCardApplication.java`
- Modify: `water-service-reconcile/src/main/java/com/water/supply/ReconcileApplication.java`
- Modify: `water-service-user/src/main/java/com/water/supply/UserApplication.java`
- Modify: `water-gateway/pom.xml`, service POMs missing OpenFeign
- Create: `water-common/src/main/java/com/water/supply/feign/FeignInternalSecretConfig.java`
- Create: `water-common/src/main/java/com/water/supply/feign/MeterClient.java`
- Create: `water-common/src/main/java/com/water/supply/feign/BillingClient.java`
- Create: `water-common/src/main/java/com/water/supply/feign/PaymentClient.java`
- Create: `water-common/src/main/java/com/water/supply/feign/IcCardClient.java`
- Create: `water-common/src/main/java/com/water/supply/feign/UserClient.java`
- Modify: `water-data-center/src/main/java/com/water/supply/kafka/CompanyDataConsumer.java`
- Modify: `water-service-payment/src/main/java/com/water/supply/service/impl/PaymentServiceImpl.java`

- [ ] **Step 1: Normalize Nacos configuration**

所有服务统一使用：

```yaml
spring:
  cloud:
    nacos:
      server-addr: ${NACOS_ADDR:127.0.0.1:8848}
      discovery:
        namespace: ${NACOS_NS:public}
```

删除用户服务旧的顶层 `nacos:` 配置；保留 `server.port` 作为本地实例端口。确认八个服务的 `spring.application.name` 唯一。

- [ ] **Step 2: Convert gateway routes to service IDs**

将所有 `uri: http://127.0.0.1:<port>` 替换为对应 `uri: lb://<spring.application.name>`，保留 predicates 和 StripPrefix；启用 `spring.cloud.gateway.discovery.locator` 仅作为显式路由的补充，不删除现有路由。

- [ ] **Step 3: Enable Feign and define internal-secret propagation**

给需要客户端的模块加入 OpenFeign；启动类添加 `@EnableFeignClients(basePackages = "com.water.supply.feign")`。`FeignInternalSecretConfig` 用 `RequestInterceptor` 从 `water.internal.secret` 注入 `X-Internal-Secret`，不得把 secret 暴露给浏览器。

- [ ] **Step 4: Replace data consumer RestTemplate calls with Feign**

`CompanyDataConsumer` 注入 `MeterClient`、`BillingClient`、`PaymentClient`、`IcCardClient`；每个客户端返回 `Result<T>`，统一检查 `code == 200`，保留现有逐条失败统计和批次回写语义。

- [ ] **Step 5: Replace payment-to-billing direct call with BillingClient**

支付成功/退款联动只通过 `BillingClient.settle/rollback`，保留“远端确认成功后才更新支付单终态”的事务顺序。

- [ ] **Step 6: Verify discovery and calls**

Run: `mvn -q -DskipTests package`

Manual checks: 启动 Nacos 和全部服务，Nacos 服务列表出现全部 service name；经 8080 登录；上报一批 meter/bill；确认日志显示 Feign 调用成功且带内部密钥。

---

## Task 3: Add gateway JWT enforcement

**Files:**
- Modify: `water-gateway/pom.xml`
- Create: `water-gateway/src/main/java/com/water/supply/config/AuthGatewayFilter.java`
- Modify: `water-gateway/src/main/resources/application.yml`
- Modify: `water-common/src/main/java/com/water/supply/security/JwtUtil.java`
- Modify: `water-common/src/main/java/com/water/supply/security/AuthInterceptor.java`
- Modify: `water-service-user/src/main/java/com/water/supply/config/JwtConfig.java`

- [ ] **Step 1: Extract shared JWT verification behavior**

让网关和业务层均使用 `water.jwt.secret`、HS256、同一过期规则；验证缺失、Bearer 前缀、过期和签名异常均映射为 401。不要更改现有响应体字段 `code/message/msg/data` 约定。

- [ ] **Step 2: Add the gateway GlobalFilter**

顺序高于路由：OPTIONS 和完整白名单放行；有效 `X-Internal-Secret` 放行；其余请求必须验证 `Authorization: Bearer <jwt>`；无 token/非法 token 返回 HTTP 200、body code 401。内部 secret 错误且无 JWT 返回 code 403。

- [ ] **Step 3: Add role claims at login**

`JwtConfig.sign` 接收用户角色列表，写入 `roleKey` 与 `roleKeys` claim；保留旧 `sign(Long,String)` 重载供兼容调用。登录返回结构不变。

- [ ] **Step 4: Verify gateway rejection before downstream**

Run: `mvn -q -pl water-gateway,water-common -am test`

Manual checks: 不带 token、篡改 token、过期 token 均在网关被拦；登录白名单可用；有效 token 到达下游；内部 Feign secret 可通过。

---

## Task 4: Add fine-grained payment RBAC

**Files:**
- Create: `water-common/src/main/java/com/water/supply/security/RequireRoles.java`
- Modify: `water-common/src/main/java/com/water/supply/security/AuthInterceptor.java`
- Modify: `water-service-payment/src/main/java/com/water/supply/controller/PaymentController.java`
- Modify: `water-service-user/src/main/java/com/water/supply/service/impl/UserServiceImpl.java`
- Modify: `water-service-user/src/main/java/com/water/supply/controller/UserController.java` if role query endpoint is needed
- Modify: `sql/init.sql`
- Modify: `water-web/src/views/payment/index.vue`
- Modify: `water-web/src/store/user.ts` if multi-role helper is needed

- [ ] **Step 1: Seed paymanager role**

在角色初始化数据加入 `paymanager`，名称“支付管理员”；补充一个明确的演示用户分配记录，避免只插角色而无法验收。

- [ ] **Step 2: Implement `@RequireRoles` check**

认证成功后读取 JWT `roleKeys`/`roleKey`，与注解值取交集；无交集写 code 403。`@InternalApi` 且内部 secret 有效时跳过角色检查。不得只依赖前端按钮隐藏。

- [ ] **Step 3: Protect payment state transitions**

在 `/payment/success` 和 `/payment/refund` 加 `@RequireRoles({"admin", "paymanager"})`；`/payment/create` 保持内部调用语义。

- [ ] **Step 4: Add frontend visibility as UX only**

支付页通过 `userStore.hasRole(['admin','paymanager'])` 隐藏成功/退款按钮；接口 403 仍由统一 request 拦截器提示。

- [ ] **Step 5: Verify RBAC**

Run: `mvn -q -pl water-service-user,water-service-payment -am test && cd /d/shuiwu/water-web && npm run build`

Manual checks: operator 调成功/退款返回 403；admin/paymanager 成功；内部 Feign 调用不被角色拦截；非授权前端无操作按钮。

---

## Task 5: Implement protocol adapters, mapping persistence, and lineage

**Files:**
- Create: `water-data-center/src/main/java/com/water/supply/adapter/ProtocolAdapter.java`
- Create: `StandardRecord.java`, `AdapterRegistry.java`, `HttpJsonAdapter.java`, `CsvAdapter.java`
- Create: `FieldMapping.java`, `FieldMappingMapper.java`, `FieldMappingService.java`, `FieldMappingServiceImpl.java`, `FieldMappingController.java`
- Create: `DataLineage.java`, `DataLineageMapper.java`, `DataLineageService.java`, `DataLineageServiceImpl.java`, `DataLineageController.java`
- Modify: `CompanyDataDTO.java`, `DataAccessController.java`, `CompanyDataConsumer.java`
- Modify: `sql/init.sql`
- Create: `water-web/src/api/fieldMapping.ts`, `water-web/src/api/lineage.ts`
- Modify: `water-web/src/views/dataAccess/index.vue`

- [ ] **Step 1: Add database tables and migration-safe indexes**

创建 `t_field_mapping` 和 `t_data_lineage`，字段严格按已确认规格；`protocol + data_type + source_field + version` 建索引；血缘按 `batch_no/sync_record_id` 建索引。不要删除历史接入表数据。

- [ ] **Step 2: Define adapter and standard record contracts**

`ProtocolAdapter` 暴露 `protocol()` 与 `parse(...)`；`StandardRecord` 保存协议、dataType、原始来源、字段 Map。未知协议抛带中文原因的业务异常。

- [ ] **Step 3: Implement HTTP/JSON and CSV adapters**

HTTP/JSON 兼容现有 `CompanyDataDTO.dataList`；CSV 使用表头映射生成同一标准结构，明确 UTF-8、空行跳过、列数不足报错规则。协议默认 `http-json`，老请求无需增加字段。

- [ ] **Step 4: Implement mapping CRUD and safe transforms**

提供分页、按协议/类型查询、增改删、启停 API。`transform` 仅允许 `none/trim/upper/lower/number`，禁止脚本表达式；同一启用版本不允许 target 冲突。映射未命中字段保持原 key。

- [ ] **Step 5: Apply mapping before dispatch**

`CompanyDataConsumer` 在 switch 分发前完成适配和映射；每条记录成功/失败都写 `t_data_lineage`，记录目标实体和业务单号（meterNo/billNo/paymentNo/cardNo/companyCode），再回写批次状态。

- [ ] **Step 6: Add backend APIs and frontend panels**

字段映射页支持协议、数据类型、来源字段、目标字段、转换、启用状态的增删改；血缘页按批次/公司查询，按 `node_no` 展示接入→适配→映射→分发→落库步骤和失败原因。UI 不引入复杂图形库。

- [ ] **Step 7: Verify adapters and lineage**

Run: `mvn -q -pl water-data-center -am test && cd /d/shuiwu/water-web && npm run build`

Manual checks: HTTP/JSON 和 CSV 各上报一批；配置字段改名/trim/number 后业务表字段正确；未知协议/转换错误有血缘失败记录；数据接入页能展示完整链路。

---

## Task 6: Add complete meter and bill business idempotency

**Files:**
- Modify: `water-service-meter/src/main/java/com/water/supply/service/impl/MeterReadServiceImpl.java`
- Modify: `water-service-billing/src/main/java/com/water/supply/service/impl/BillingServiceImpl.java`
- Modify: `sql/init.sql`
- Modify: `water-common/src/main/java/com/water/supply/entity/MeterReadRecord.java` only if field types/annotations need alignment
- Modify: `water-common/src/main/java/com/water/supply/entity/Bill.java` only if field types/annotations need alignment

- [ ] **Step 1: Validate required natural-key fields**

抄表提交要求 `customerNo`, `meterNo`, `readTime`；账单生成要求 `customerNo`, `billMonth`。缺失时抛 `METER_READ_FAILED`/`BILLING_FAILED` 中文错误，不插入。

- [ ] **Step 2: Add service-layer lookup-before-insert**

抄表按三字段查询；账单按两字段查询。查到未删除记录直接返回已有实体；计算 usage/total 只对新记录执行，避免重复调用修改旧数据。

- [ ] **Step 3: Add database unique indexes**

为 `t_meter_read_record(customer_no,meter_no,read_time)` 与 `t_bill(customer_no,bill_month)` 添加唯一索引。先用 SQL 检查历史重复，再决定清理策略；若存在重复，迁移脚本必须先报告并停止，不得静默删除业务数据。

- [ ] **Step 4: Handle concurrent unique conflicts**

捕获唯一约束冲突后按自然键重新查询并返回已有记录；只有重新查询不到时才返回业务失败，避免并发重复被误报。

- [ ] **Step 5: Verify idempotency and regression**

Run: `mvn -q -pl water-service-meter,water-service-billing -am test`

Manual checks: 同一自然键重复提交只保留一条；不同月份/不同表号可正常插入；缺键报错；重复批次消费与手工提交均返回已有记录。

---

## Task 7: Documentation, integration regression, and completion gate

**Files:**
- Modify: `water-supply-platform/README.md`
- Modify: `water-web/README.md`
- Modify: `docs/superpowers/specs/2026-09-07-five-capabilities-hardening-design.md` only if implementation decisions materially differ
- Create: `docs/superpowers/verification/2026-09-07-five-capabilities-verification.md`

- [ ] **Step 1: Align documentation**

说明 Nacos 地址/namespace、`lb://` 路由、Feign 内部密钥、网关 JWT 白名单、paymanager、协议适配/映射/血缘接口、抄表/出账自然键；删除仍声称“静态端口/仅批次去重”的旧描述。

- [ ] **Step 2: Run backend full build**

Run: `cd /d/shuiwu/water-supply-platform && mvn -q clean verify`
Expected: BUILD SUCCESS；若环境服务未启动导致集成测试无法执行，明确记录为环境限制，不伪报成功。

- [ ] **Step 3: Run frontend build**

Run: `cd /d/shuiwu/water-web && npm run build`
Expected: `vue-tsc` 与 Vite build 均成功。

- [ ] **Step 4: Execute end-to-end checklist**

按顺序验证：Nacos 注册 → 网关无 token 拦截 → 登录 → Feign 分发 → HTTP/JSON/CSV 映射 → 血缘查询 → operator 403/admin/paymanager 放行 → 抄表/账单重复提交不重复插入。

- [ ] **Step 5: Record evidence before claiming completion**

把命令输出、接口请求/响应摘要、Nacos 服务列表和数据库唯一索引结果写入 verification 文件；只有证据齐全才宣称完成。
