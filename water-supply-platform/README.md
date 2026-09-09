# 水务数据资源整合平台（water-supply-platform）

面向 B 端水务业务的**微服务系统资源整合平台**，将二级、三级供水公司的数据统一接入到总公司，实现抄表、对账、支付、IC 卡、账单等核心业务的一体化数字化管理。

## 一、技术栈

| 分类 | 技术 |
| --- | --- |
| 语言/运行时 | JDK 17 |
| 框架 | Spring Boot **3.2.x**、Spring MVC、Spring Cloud **2023.0.1** |
| 注册/配置中心 | Spring Cloud Alibaba **Nacos** 2023.0.1.0 |
| ORM | **MyBatis-Plus** 3.5.5（分页、乐观锁、逻辑删除、自动填充） |
| 数据库 | **MySQL 8.x** |
| 缓存 | **Redis**（缓存、分布式锁、token、限流计数） |
| 消息队列 | **Kafka**（数据接入/抄表/对账/支付/IC卡/账单主题） |
| 网关 | Spring Cloud Gateway |
| 接口文档 | Knife4j / springdoc-openapi |
| 工具 | Lombok、Hutool、MapStruct |

## 二、模块结构

```
water-supply-platform
├── pom.xml                       # 父工程：依赖版本统一管理
├── water-common                  # 公共模块（各服务依赖）
│   ├── result/                   #   Result、ResultCode、PageResult 统一响应
│   ├── exception/                #   BusinessException、GlobalExceptionHandler
│   ├── entity/                   #   BaseEntity（ID、时间、逻辑删除、乐观锁字段）
│   ├── config/                   #   MybatisPlus、MetaObjectHandler、Redis 配置
│   ├── constant/                 #   Kafka 主题、Redis Key 常量
│   └── enums/                    #   公司层级、数据同步、账单、支付状态枚举
├── water-gateway                 # 网关：JWT/内部密钥校验、lb:// 服务发现路由 (8080)
├── water-data-center             # 数据接入中心：二级/三级公司数据接入整合 (8081)
├── water-service-meter          # 抄表服务 (8082)
├── water-service-reconcile      # 对账服务 (8083)
├── water-service-payment        # 支付服务 (8084)
├── water-service-iccard         # IC 卡服务 (8085)
├── water-service-billing        # 账单服务 (8086)
├── water-service-user           # 用户/鉴权服务 (8087)
├── sql/init.sql                 # 初始化建库建表 + 示例数据
├── docker-compose.yml           # 基础设施：MySQL/Redis/Zookeeper/Kafka/Nacos
└── start-all.sh                 # 一键打包 + 启动全部服务
```

## 三、端口规划

| 服务 | 端口 |
| --- | --- |
| water-gateway | 8080 |
| water-data-center | 8081 |
| water-service-meter | 8082 |
| water-service-reconcile | 8083 |
| water-service-payment | 8084 |
| water-service-iccard | 8085 |
| water-service-billing | 8086 |
| water-service-user | 8087 |

## 四、核心业务链路

### 1. 数据接入整合（二级/三级供水公司 → 总公司）
- 各二级/三级供水公司通过 `POST /api/data-center/data-access/report` 上报数据（含 `companyCode`、`companyLevel`、`dataType`、`batchNo`）。
- `CompanyDataProducer` 按 `dataType` 路由到对应 Kafka 主题（抄表/账单/支付/IC卡/公司档案）。
- `CompanyDataConsumer` 消费消息，落库到 `t_data_sync_record`（接入记录）。
- `WaterCompanyService` 维护公司档案（1 级总公司、2/3 级分/子公司），并支持 `API /company/register` 接入新公司。

### 2. 业务模块
- **抄表**：`/api/meter/submit` 提交读数，自动计算本期用量。
- **账单**：`/api/billing/generate` 生成水费/污水/附加费汇总账单。
- **支付**：`/api/payment/create` 创建支付单，`/success` 回调，`/refund` 退款。
- **IC 卡**：`/api/iccard/open` 开卡、`/recharge` 充值、`/consume` 扣费、`/report-loss` 挂失。
- **对账**：`/api/reconcile/run` 批量比对应付/实付，计算差额与一致性。

### 3. 幂等约定
- **抄表**提交以 `customerNo + meterNo + readTime` 为自然键，重复提交返回已有记录；`t_meter_read_record` 对应唯一索引兜底并发重复。
- **账单**生成以 `customerNo + billMonth` 为自然键，重复生成返回已有账单；`t_bill` 对应唯一索引兜底并发重复。

## 五、快速启动

### 1. 启动基础设施（Nacos/MySQL/Kafka/Redis）
```bash
docker compose up -d
```

必须先启动 Nacos、MySQL、Kafka、Redis；待各微服务注册成功后，再统一经 8080 网关访问。网关通过 Nacos 服务发现并以 `lb://` 路由分发，服务未注册时不可联调。

### 2. 初始化数据库
`MySQL` 首次启动会自动执行 `sql/init.sql`，生成 `water_platform` 库及各业务表与示例数据。

### 3. 打包并启动服务
```bash
# 确保本机已安装 JDK17 与 Maven3.6+
./start-all.sh
```
或手动逐个启动：
```bash
mvn -q clean package -DskipTests
java -jar water-gateway/target/water-gateway-1.0.0-SNAPSHOT.jar
java -jar water-data-center/target/water-data-center-1.0.0-SNAPSHOT.jar
# ... 其余服务同理
```

### 4. 访问
- Nacos 控制台：http://127.0.0.1:8848/nacos
- 各服务接口文档（Knife4j）：
  - 网关聚合 / 各服务自身 `http://127.0.0.1:<port>/doc.html`

## 六、环境变量（可按需覆盖）
| 变量 | 默认值 |
| --- | --- |
| `NACOS_ADDR` | `127.0.0.1:8848` |
| `NACOS_NS` | `public` |
| `MYSQL_HOST` / `MYSQL_PORT` | `127.0.0.1` / `3306` |
| `MYSQL_DB` | `water_platform` |
| `MYSQL_USER` / `MYSQL_PWD` | `root` / `123456` |
| `REDIS_HOST` / `REDIS_PORT` | `127.0.0.1` / `6379` |
| `KAFKA_SERVERS` | `127.0.0.1:9092` |
| `WATER_JWT_SECRET`（`water.jwt.secret`） | `water-platform-secret-key-must-be-at-least-256-bits-long`（网关与 user 统一签发/验签 JWT） |
| `WATER_INTERNAL_SECRET`（`water.internal.secret`） | `water-internal-secret-2026`（Feign 内部请求注入 `X-Internal-Secret` 头，不下发给浏览器） |

## 七、扩展建议
- 在 `water-common` 中可进一步补充鉴权拦截器、操作日志 AOP、分布式锁（Redis）等通用能力。
- 各业务服务可结合 Redis 做数据缓存与接口幂等（`RedisKeyConstants` 已预留）。
- 可基于 Kafka 主题实现跨服务的对账/账单联动通知。

---

## 八、平台增强功能（v2）

> 参照 tpt-water-utility（阶梯计费/异常检测/NRW）、neozhu/iot_water（统计图表）、SCADA（消息总线）等开源水务项目的最佳实践实现。

### 8.1 认证与安全
- **登录鉴权**：water-service-user（8087）签发 JWT（HS256，30 天），Sa-Token 会话存 Redis；前端 axios 拦截器自动携带 Bearer Token，路由守卫未登录跳转 /login
- **操作日志审计**：`@SysLog` 注解 + AOP 切面（SysLogAspect），从 JWT 解析操作人写入 t_sys_log；日志查询页支持模块/操作人/状态下拉筛选 + 耗时排序
- 默认账号：admin/admin123（超管）、operator/op123（操作员）

### 8.2 业务闭环
- **支付↔账单联动**：支付成功自动核销对应账单（settle），退款自动回滚账单至未缴（rollback）
- **阶梯水价计费**：t_water_price_tier 三档水价，生成账单时不填水费即按用量分段自动计费（如 200 吨=580 元、300 吨=1032 元）；水价管理页支持档位 CRUD
- **对账去重**：自动对账跳过已"一致"的账单，"不一致"账单持续复查
- **账单逾期**：XxlJob 每日 1 点（billOverdueJobHandler）将超 30 天未缴账单标记逾期；支持 POST /api/job/bill-overdue 手动触发
- **异常读数检测**：抄表提交时若用量超该用户历史均值 3 倍（≥3 条历史且 >10 吨）自动标记异常；抄表页支持异常筛选与"标记正常"处置

### 8.3 数据接入链路
- Kafka 消费者（CompanyDataConsumer）按 `protocol` 解析 `dataList`，当前支持 `http-json` 与 `csv` 两类适配器，随后按字段映射转换并分发（meter/bill/payment/iccard/company）。
- 分发通过 OpenFeign 服务客户端访问各业务服务（Nacos 服务发现），内部请求携带 `X-Internal-Secret`；不再依赖可配的 `water.dispatch.*` 直连 URL。
- 每次接入按节点写数据血缘（`t_data_lineage`），`GET /api/data-center/data-lineage` 可按批次号/公司编码查询。
- 字段映射配置（`t_field_mapping`）接口：`GET /api/data-center/field-mapping/page|enabled`、`POST /api/data-center/field-mapping`、`PUT /api/data-center/field-mapping/{id}`、`DELETE /api/data-center/field-mapping/{id}`、`PUT /api/data-center/field-mapping/{id}/enabled`；数据接入页提供「字段映射配置」「数据血缘」两个新增 Tab。

### 8.4 数据大屏（Dashboard）
- 6 张指标卡（仪表设备/本月账单/应收总额/支付金额/IC卡/异常读数）
- ECharts 图表：近 7 日抄表/账单趋势（双线）、账单状态分布（环形）、各公司用水量 TOP（柱状）
- NRW 产销差分析：供水量 vs 售水量 vs 损失量 vs 产销差率（>15% 红 / 5-15% 橙 / <5% 绿）

### 8.5 系统管理
- **用户管理页**：分页查询/新增用户/重置密码（重置为 123456）/停用启用（禁止停用自己）
- **修改密码**：右上角用户菜单入口，改密后强制重新登录
- **Excel 导入导出**：抄表记录支持导出、批量导入、导入模板下载（含示例行）
- **供水公司管理**：登记/编辑/删除/停用启用，编码唯一性校验

### 8.6 分布式能力
- **IC 卡分布式锁**：@RedisLock 注解（Redisson），充值/扣费/挂失按卡号粒度防并发超扣
- **XxlJob 分布式调度**：每日对账（dailyReconcileJobHandler）、账单逾期（billOverdueJobHandler）
- **统一响应/异常**：Result + GlobalExceptionHandler；分页筛选参数语义化（companyCode/status/payStatus）

### 8.7 资金安全与数据质量（v3）
- **IC 卡资金流水**：t_ic_card_trans 记录充值/扣费的变动前后余额快照+操作人，充值/扣费同事务写流水；IC卡页"流水"按钮分页查询（充值绿 +、扣费红 -）
- **水价档位重叠校验**：保存档位时校验区间合法性与同 scope 启用档位不重叠，防止阶梯计费错误
- **登录防暴力破解**：Redis 失败计数，同用户名 5 次错误锁定 15 分钟；统一"用户名或密码错误"文案防用户名枚举
- **数据接入增强**：状态映射修正（0待处理/1处理中/2成功/3失败）、失败原因列、批次详情弹窗、上报支持粘贴 JSON 数据行（打通上报→Kafka→分发全链路 UI 入口）
- **对账按钮修复**：消除本地函数覆盖导入 API 导致的调用链错位
- **导航分组**：侧边栏按 总览/业务管理/系统管理 分组

### 8.8 鉴权体系与安全加固（v4）

#### 8.8.1 网关鉴权与服务发现路由

- 网关通过 Nacos 服务发现，以 `lb://water-*` 显式路由分发请求（`application.yml` 现共 **19 条**显式 `lb://` 路由，并启用 discovery locator）。
- `AuthGatewayFilter` 在网关入口做强校验：OPTIONS、白名单路径直接放行；携带合法 `X-Internal-Secret`（常量时间比较）放行；否则必须提供由 `water.jwt.secret` 验签且未过期的 Bearer JWT。无凭据返回 401，带错误内部密钥返回 403。
- JWT 有效时透传 `X-User-Id`、`X-Role-Key`（取 JWT 的 `roleKey` claim）供下游可选读取；下游业务服务仍执行自身 Sa-Token/JWT 鉴权，透传头不得绕过下游鉴权。
- `InternalAuthGatewayFilter` 仅负责内部密钥透传、带密钥请求审计日志与 CORS 头暴露，不替代 `AuthGatewayFilter` 的校验。

#### 8.8.2 JWT 与内部密钥配置

- Nacos 地址由 `NACOS_ADDR` 配置，命名空间由 `NACOS_NS` 配置，默认分别为 `127.0.0.1:8848`、`public`。
- 网关与用户服务使用 `water.jwt.secret`（环境变量 `WATER_JWT_SECRET`）统一签发/验签 JWT。
- 服务间 Feign 请求由拦截器注入 `X-Internal-Secret`，密钥由 `water.internal.secret`（默认 `water-internal-secret-2026`）配置，不会下发给前端浏览器。
- 网关白名单：`/api/user/user/login`、`/api/user/user/register`、`/api/user/login`、`/api/user/register`、`/api/auth/**`、Swagger 文档路径、`/favicon.ico`、`/actuator`（见 `AuthGatewayFilter.isWhitelisted`）。

#### 8.8.3 角色与支付权限

- 系统角色：`admin` / `manager` / `operator` / `paymanager`（见 `sql/init.sql` 种子数据）。
- 支付成功回调 `/payment/success` 与退款 `/payment/refund` 标注 `@RequireRoles({"admin", "paymanager"})`，仅超级管理员或支付管理员可执行；不满足返回 403。
- 登录 JWT 写入 `roleKey`（主角色，取第一个启用角色）与 `roleKeys`（完整列表）claim；`AuthInterceptor` 识别 `@RequireRoles` 并从已验证 claims 读取当前角色集合做任一命中即可通过的判定（纯函数 `RequireRolesCheck.matches`）。

#### 8.8.4 内部服务互调（Feign + 服务发现）

跨服务调用统一使用 Spring Cloud OpenFeign 客户端（data-center、payment 均 `@EnableFeignClients`），按 Nacos 服务名定位目标并由 `FeignInternalSecretConfig` 的 `RequestInterceptor` 注入 `X-Internal-Secret`。已提供 `BillingClient`/`MeterClient`/`PaymentClient`/`IcCardClient`/`UserClient`。示例：
- data-center 的 `CompanyDataConsumer` 用 Feign 分发 meter/bill/payment/iccard 数据；
- payment 用 `BillingClient` 联动账单核销（settle）与退款回滚（rollback）；
- `FeignErrorDecoder` 把远端业务错误 JSON（如“已存在”）解析为 `InternalApiException`，供调用方按幂等语义判断。

#### 8.8.5 AutoConfiguration 机制

`water-common` 通过 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 向所有业务服务自动注册 `AuthInterceptor`，无需在每个服务重复配置。user 服务通过 `@ConditionalOnMissingBean` 兼容（自身已有 Sa-Token 登录处理）。

#### 8.8.6 Profile 修改

`PUT /user/update-profile` 校验：昵称非空 + 手机号格式 `^1\d{10}$` + 邮箱格式合规；数据自动 trim 后写入。

### 8.9 报警中心与统计报表中心（v5，参照主流智慧水务平台）

> 功能选型参照国内主流智慧水务方案（营收六件套之外的两大标配缺失项），指标口径遵循 CJJ92-2016《城镇供水管网漏损控制及评定标准》。

#### 8.9.1 统一报警中心

- **数据表**：`t_alarm`（`sql/upgrade-004-alarm.sql`），`uk_type_biz(alarm_type, biz_no)` 唯一键防重复生成
- **报警来源与分级**（扫描规则引擎 `AlarmServiceImpl`）：

| 类型 | 级别 | 触发规则 |
|------|------|----------|
| 抄表异常 METER_ANOMALY | 重要 | 用量超历史均值3倍（status=2 记录） |
| 账单逾期 BILL_OVERDUE | 重要 | 出账超30天未缴清 |
| 对账差异 RECONCILE_DIFF | 紧急 | 应付/实付金额不一致 |
| IC卡低余额 IC_LOW_BALANCE | 一般 | 正常卡余额 < 10元预警线 |

- **接口**：`GET /api/alarm/alarm/page`（类型/级别/状态筛选）、`GET /api/alarm/alarm/stats`（未处理角标）、`POST /api/alarm/alarm/scan`（手动扫描）、`POST /api/alarm/alarm/handle/{id}`（处理闭环：处理人取 `X-User-Name`，记录备注+时间）
- **定时扫描**：`AlarmScanJob` 每5分钟自动扫描（`@Scheduled`），处理闭环后同 bizNo 不再重复生成
- **前端**：`/alarm` 报警中心页——五张统计卡、三级别彩色标签（一般/重要/紧急）、筛选、处理弹窗

#### 8.9.2 统计报表中心

- **接口**：`GET /api/report/report/monthly?year=`（年度月度报表）、`GET /api/report/report/monthly/export`（EasyExcel 导出）
- **指标口径**（CJJ92-2016 / 城镇供水价格管理办法）：
  - 产销差率 NRW =（供水总量 − 售水量）÷ 供水总量 × 100%
  - 水费回收率 = 实收水费 ÷ 应收水费 × 100%
  - 同比 = 较去年同月增速；环比 = 较上月增速；基期为 0 或负时显示 `-`
- **取数**：供水量按抄表时间聚合 `t_meter_read_record`（剔除异常读数 status=2，`COALESCE(read_time, create_time)` 兜底）；售水量/应收/实收按出账时间聚合 `t_bill`（剔除作废 status=3）
- **前端**：`/report` 报表中心页——年度 KPI 卡（供水量/售水量/NRW/回收率）、供售水量柱状 + NRW 折线双轴图、月度明细表（同比环比着色：涨绿跌红）、Excel 导出

#### 8.9.3 后续路线图（本次未实施）

按调研结论，进阶功能按需排期：欠费催缴/违约金（营收补齐）→ 简易 DMA 分区水量平衡（按公司/片区）→ 表务全生命周期管理 → GIS 管网/工单巡检/水质在线监测（需引入对应数据源）。

> 注：`sql/demo-meter-sept.sql` 为演示数据补齐脚本（9月正常抄表记录），保证产销差率等指标有合理演示值。

### 8.10 客户档案与欠费催缴（v6，营收体系补齐）

> 参照智慧水务营收系统标配：客户（用水户）档案是营收六件套的核心主数据，此前平台仅有零散的 customerNo 字段；欠费催缴与违约金依据《城镇供水价格管理办法》（发改价格规〔2021〕1584号）第三十二条及《民法典》第585条。

#### 8.10.1 客户档案管理

- **数据表**：`t_customer`（`sql/upgrade-005-customer.sql`），`uk_customer_no` 唯一；字段含客户类型（居民/单位）、用水性质（居民生活/非居民/特种，对应水价类别）、地址、电话、所属公司
- **状态生命周期**：0正常 / 1暂停 / 2销户（参照行业"新装→正常→暂停→销户"，过户等变更留痕列入后续路线图）
- **存量数据自动建档**：迁移脚本从抄表/账单表 DISTINCT 建档；此后 Kafka 数据接入分发抄表/账单时自动 upsert（`CompanyDataConsumer`）
- **接口**：`GET /api/customer/customer/page`（编号/户名/电话模糊+公司+状态筛选）、`POST save/update/status/{id}/{status}/delete/{id}`（编号唯一校验、逻辑删除）
- **客户 360 视图**：`GET /api/customer/customer/profile/{id}` 聚合档案 + 最近抄表 + 账单 + 缴费记录 + IC卡及资金流水（各10条）；前端抽屉四 Tab 展示

#### 8.10.2 欠费催缴

- **进入条件**：账单出账满 30 天未缴清（`water.urge.overdue-days` 可配）
- **违约金口径**：欠费本金 × 日千分之一 × 逾期天数，**封顶不超欠费本金**（`water.urge.late-fee-daily-rate` 可配；本金 = 应收总额 − 已缴金额）
- **接口**：`GET /api/urge/urge/page`（分页 + 汇总：逾期笔数/欠费本金/违约金/应缴合计）、`GET /api/urge/urge/export`（催缴单 Excel：户号/户名/地址/账单号/逾期天数/本金/违约金/应缴合计/缴费截止日）
- **前端**：`/urge` 页——规则提示、四张汇总卡、逾期天数超60天红色高亮、催缴单导出

#### 8.10.3 全局修复：Long 精度丢失

雪花 ID（64位）超过 JS Number 安全整数上限（2^53），浏览器端按 ID 操作会因精度丢失命中错误记录（如"客户不存在：800000000000000100"）。修复：water-common 新增 `JacksonConfig`，全局将 Long 序列化为字符串；全部服务已统一重建生效。另新增 `utils/format.ts`（fmtTime/fmtMoney）统一各页时间与金额展示格式。

### 8.11 前端 UI 设计系统（v7）

> 参照主流开源 Vue3 admin 模板（soybean-admin / vue-pure-admin / RuoYi-Vue3）与智慧水务平台视觉惯例，建立全局设计系统。大屏科技风与管理后台浅色风格分离，CRUD 界面保持现代浅色管理风格。

#### 8.11.1 设计规范（styles/index.css）

| 项 | 值 |
|----|-----|
| 主色 | 水务蓝 `#1684FC`（含 light-3~9 / dark-2 全色阶覆盖 EP CSS 变量） |
| 页面背景 | `#F5F7FA`；内容卡片白色 |
| 侧边栏 | 深蓝灰 `#1D2B3A`，菜单文字 `#A3B1C2`，分组标题 `#5C6F84` |
| 菜单选中 | 圆角药丸（margin 3px 10px / radius 6px / 主色底白字） |
| 卡片 | 8px 圆角 + 软阴影 `0 1px 4px rgba(0,21,41,.08)` + 无边框 |
| 表格 | 表头 `#F5F7FA` 加粗、行 hover `#ECF5FF`、8px 圆角、10px 行距 |
| 圆角 | 基准 6px，弹窗 10px，按钮 6px |

#### 8.11.2 布局重构（MainLayout）

- **侧边栏**：品牌区（渐变"水"字 logo + 平台名）+ 深色菜单 + 药丸选中；折叠时隐藏分组标题、品牌名
- **顶栏**（白底 56px）：折叠按钮 + **面包屑**（路由匹配链自动生成）+ 全屏切换 + 头像下拉（图标化菜单项）
- **路由过渡**：fade-slide 动画；细滚动条全局美化

#### 8.11.3 登录页与仪表盘

- **登录页**：蓝青渐变背景（`#0EA5E9→#1684FC→#1D2B3A`）+ 装饰圆 + 白色玻璃拟态卡片（品牌 logo/中英文标题/图标输入框）
- **登录页水元素动效**（纯 CSS）：底部三层波浪漂移（SVG 循环平移，深浅层视差反向）、12 颗上升气泡（随机尺寸/速度/摆动）、品牌 Logo 涟漪扩散、卡片轻微悬浮、背景渐变缓流；适配 `prefers-reduced-motion` 自动停用
- **仪表盘 KPI 卡**：参照 Ant Pro StatisticCard——彩色浅底（12% 透明度）圆角图标、标签在上大数字在下、字号与内边距调优消除金额截断

### 8.12 可视化大屏与 DMA 分区水量平衡（v8）

> 参照开源智慧水务项目（IofTV-Screen-Vue3 大屏底座、DataRoom 大屏设计器）与漏损控制方案（威派格/新天科技 DMA 分区计量）。

#### 8.12.1 可视化数据大屏（/bigscreen）

- **独立全屏路由**，与管理后台浅色风格分离：深蓝科技风 `#0A1E3C` 底 + 青色 `#00D4FF` 高亮（符合行业大屏配色惯例）
- **1920×1080 设计稿 + transform scale 自适应**任意分辨率，ECharts 按固定像素渲染无需 resize
- **布局**：顶栏（实时时钟 + 发光标题 + 未处理报警呼吸灯胶囊 + 返回控制台）→ 6 张发光 KPI 卡 → 三栏五图（NRW 仪表盘、各公司供水量排行、近7日供水/账单趋势面积图、账单状态环形、报警类型玫瑰图）+ 最近账单滚动流水
- **面板四角描边**用 background 多渐变实现（8 层 linear-gradient，无额外 DOM）；数据 60s 自动刷新
- 数据全部复用现有接口（dashboard/stats|nrw|trend|company-usage|bill-status|recent-bills + alarm/stats），零新增后端依赖

#### 8.12.2 DMA 分区水量平衡

- **接口**：`GET /api/report/report/dma-balance?year&month`（data-center）——按供水公司分区聚合当期供水量（抄表口径，剔除异常读数）与售水量（出账口径，剔除作废账单）
- **口径**：简化 IWA 水量平衡——漏损水量 = 供水量 − 售水量；漏损率 = 漏损/供水×100%；售水大于供水（未抄表先出账的计量口径不齐）时漏损水量/漏损率按 0 展示
- **前端**：报表中心新增「分区水量平衡」Tab——口径说明、四张汇总卡（分区供水/售水/漏损/综合漏损率）、各分区漏损率排行条形图（≥20% 红 / ≥10% 橙 / 正常绿）、分区明细表
- 用途：漏损率越高的分区优先开展管网检漏，是 DMA 分区计量的起步形态（进阶需分区流量计数据）

### 8.13 表务管理与通知中心（v9）

> 参照表务全生命周期方案（成都长城开发等：入库→装表→周检→换表→报废）与主流后台的通知中心惯例。

#### 8.13.1 表务管理（水表档案全生命周期）

- **数据表**：`t_meter_info`（表号唯一；型号/厂商/口径/安装日期/安装位置/所属客户/公司；状态 0在用 1停用 2故障 3已拆除 4已报废）+ `t_meter_change`（换表/维修/拆表流转留痕）；`sql/upgrade-006-meter-info.sql` 含存量抄表数据自动建档
- **接口**：`/api/meterinfo/*` 分页（表号/客户/位置模糊）、新装（表号唯一校验）、更新、状态流转、**换表**（新表自动建档在用 + 旧表转已拆除 + 流转记录，事务）、流转记录、统计（总量/各状态/**故障率 = 故障/(在用+故障)**）
- **前端**：`/meterinfo` 页——六张统计卡、筛选、新装/编辑弹窗、换表弹窗、维修完成（走流转记录）、停用/报废

#### 8.13.2 通知中心（顶栏铃铛）

- **数据表**：`t_notice`（公告/通知）
- **顶栏铃铛**：红色角标显示未处理报警数（60s 轮询），下拉面板 = 未处理报警（点击跳转报警中心）+ 最近公告（类型标签/摘要/发布人/时间）
- **发布权限**：仅超级管理员（前端按 roleKey 控制入口；后端从 **Sa-Token 会话**解析当前用户校验，不信任可伪造的 `X-User-Name` 头——无 token 伪造头实测 401）
- **接口**：`/api/notice/notice/latest|save|delete/{id}`

#### 8.13.3 角色键修复

`/user/me` 此前不返回 roleKey，导致个人中心"角色权限"恒显"普通用户"。修复：`UserVO` 增加 `roleKey`（查询用户角色取第一个启用角色的 roleKey）；前端 MainLayout 挂载时检测本地缓存缺 roleKey 则自动刷新用户信息，旧缓存自愈。

### 8.14 维修工单（报警联动派单闭环）（v10）

> 参照智慧水务报警处置闭环流程：产生 → 分级 → 派单 → 处置 → 闭环归档。补齐报警中心到现场处置的工单环节。

- **数据表**：`t_repair_order`（`sql/upgrade-007-workorder.sql`；工单号唯一 `WO-yyyyMMdd+seq`；来源报警ID可空=手工创建；状态 0待派单 1处理中 2已完成）
- **接口**：`/api/workorder/*` 分页（状态/类型/关键字）、创建（`alarmId` 非空则**联动闭环来源报警**，备注"已转工单处理：工单号"，事务内）、派单（指定处理人→处理中）、完成（处理结果+完成时间）、统计
- **前端**：`/workorder` 工单管理页——四张状态统计卡、类型/状态筛选、新建工单、派单弹窗（指定维修人员）、完成弹窗（处理结果）
- **报警中心联动**：未处理报警操作列新增"转工单"，弹窗预填报警标题/内容/级别并按报警类型映射默认工单类型（抄表异常→现场复核、账单逾期/IC卡低余额→催缴协办、对账差异→故障维修核查）
- **实测**：真实报警转工单后报警自动闭环（备注"已转工单处理：WO-xxx"）、派单王师傅→处理中、完成→闭环，统计计数准确

### 8.15 接入质量监控与档案变更审批（v11）

#### 8.15.1 数据接入质量监控

- **接口**：`GET /api/data-center/data-access/quality?days=7`（data-center）——汇总（批次数/成功/失败/成功率）、按日趋势、分公司接入分布、失败原因 TOP5（status 口径：0待处理 1处理中 2成功 3失败）
- **前端**：数据接入页顶部新增质量监控区——周期切换（7/14/30 天）+ 五张统计卡 + 接入趋势堆叠柱状图（成功/失败）+ 失败原因 TOP5 环形图

#### 8.15.2 客户档案变更审批流（过户/销户）

- **数据表**：`t_customer_apply`（`sql/upgrade-008-customer-apply.sql`；申请单号唯一 `CA-yyyyMMdd+seq`；状态 0待审核 1已通过 2已驳回；同客户存在待审核申请时拒绝重复提交）
- **接口**：`/api/customer/customer/apply/*` 分页 / 创建 / 审核（**仅超级管理员**，从 Sa-Token 会话鉴权）
- **审核通过自动执行**：过户 → 更新客户户名/电话；销户 → 客户状态置「销户」（事务内）
- **前端**：客户档案页拆为双 Tab——「客户档案」（原列表，操作列"更多"新增变更申请入口）+「变更审批」（申请列表、状态/类型筛选、审核弹窗通过/驳回）；审核按钮仅管理员可见
- **实测**：提交过户申请（测试客户 → 测试新业主）→ 管理员审核通过 → 客户户名/电话自动更新

### 8.16 系统服务健康监控（v12）

- **接口**：`GET /api/system/system/health`（data-center）——并行探测 8 个微服务端口（Socket connect，超时 800ms）、MySQL（SELECT 1）、Redis（PING）、Kafka（端口），返回在线状态/延迟/检测时间
- **前端**：`/system` 系统监控页（系统管理组）——总体状态横幅（正常/异常计数）、微服务 8 卡（状态灯+地址+延迟）、基础设施 3 卡（MySQL/Redis/Kafka），**15 秒自动刷新** + 手动刷新
- **价值**：微服务静默宕机（进程退出/休眠中断）可第一时间在页面发现；探测结果真实反映环境（如 Kafka 未启动时显示离线）

### 8.17 工作台与巡检管理（v13）

#### 8.17.1 首页工作台（/workbench，总览组第一项）

- **待办中心**：未处理报警 / 待派单工单 / 待审核变更 / 逾期催缴账单四张可点击待办卡（数据复用各模块统计接口），点击直达对应模块
- **快捷入口**：8 个高频功能入口宫格；**系统公告**（最近 5 条）与**最近工单**（最近 5 条）动态两栏
- **服务健康摘要**：微服务在线/离线标签（复用 /system/health）
- 纯前端聚合，零新增后端接口

#### 8.17.2 巡检管理（/inspection，业务管理组）

- **数据表**：`t_inspection`（`sql/upgrade-009-inspection.sql`；巡检单号 `INS-yyyyMMdd+seq`；类型：管网巡检/表井巡检/大表核查；状态 0待巡检 1已完成 2异常上报）
- **接口**：`/api/inspection/*` 分页 / 新建 / 完成（正常结果）/ **异常上报**（自动创建「故障维修」工单进入派单流程，回写工单号到巡检单）/ 统计
- **联动闭环**：巡检发现异常 → 一键上报 → 自动生成工单（标题含巡检类型与位置）→ 工单管理派单处置；实测 INS-2026090670159 异常上报自动生成 WO-2026090670102
- **前端**：四张状态统计卡、筛选列表、新建任务/完成登记/异常上报三个弹窗

### 8.19 路由约定统一与时效统计（v15）

#### 8.19.1 网关路由前缀统一（双前缀 StripPrefix=2）

此前 4 个模块（dashboard/user/log/job）为 RewritePath 单前缀，与其余 14 个模块的 StripPrefix=2 双前缀并存。现统一为 **`/api/模块/模块/方法` 双前缀约定**：
- 网关：dashboard/user/log/job 四条路由 RewritePath → StripPrefix=2
- 前端 URL 批量迁移（login/me/logout、/user/admin/*、/user/me、/log/*、/dashboard/*、日志导出）
- 后端 Controller **零改动**（StripPrefix 后到达路径不变）
- 实测：登录/用户/看板/日志/日志导出在新路径下全部 200

#### 8.19.2 报警/工单时效统计

- **报警**：`GET /api/alarm/alarm/timeliness` — 平均处理时长(h)、24h 内处理率(%)、超 48h 未处理数、已闭环数、分级别平均处理时长
- **工单**：`GET /api/workorder/workorder/timeliness` — 平均派单时长、平均完成时长、24h 内完成率、超 48h 未完成数
- **前端**：报警中心 / 工单管理统计卡下方各新增一行"时效分析"四卡（超时指标红色高亮）
- **实测**：报警平均处理 6.0h、24h 处理率 100%、紧急级别 2 条平均 6.0h；工单秒级派单/完成、24h 完成率 100%

### 8.20 时效趋势图与报表工单维度（v16）

#### 8.20.1 工单/巡检时效趋势图（近 14 天）

- **接口**：`GET /api/workorder/workorder/timeliness/trend?days=14`（每日新建/完成/平均完成时长）、`GET /api/inspection/inspection/trend?days=14`（每日新增/完成/异常上报）；days 可配 7~60
- **前端**：工单管理页新增"工单时效趋势"卡（新增/完成柱状 + 平均完成时长折线双轴图）；巡检管理页新增"巡检趋势"卡（新增/完成/异常三色柱状图）

#### 8.20.2 报表中心工单维度（第三 Tab）

- **接口**：`GET /api/report/report/workorder-report?year=` — 年度汇总（总量/已完成/完成率）、12 个月明细行（新增/完成/完成率）、**类型分布**（故障维修/现场复核/催缴协办）、**来源分布**（报警转工单/巡检转工单/手工创建）
- **前端**：报表中心新增「工单统计」Tab——四张 KPI 卡（年度工单量/已完成/完成率/联动工单数）、月度新增完成柱状+完成率折线双轴图、类型与来源分布双列
- 完成率口径：已完成工单数 ÷ 当月新增工单数；来源按 alarmId 与标题前缀（"巡检异常"）自动归类

### 8.18 既有功能打磨（v14）

#### 8.18.1 角色权限落地（前后端）

- **后端**：`/user/admin/*`（分页/新增/重置密码/启停用）此前任何登录用户可调，现全部要求超级管理员（从 Sa-Token 会话解析角色，roleKey=admin，实测 operator 403）
- **前端**：路由 meta.roles（/user、/system 仅 admin）+ 路由守卫拦截；侧边栏"用户管理/系统监控"按 roleKey 过滤隐藏（operator 实测不可见）
- **测试账号**：operator 密码已重置为 `123456`

#### 8.18.2 人员选择下拉化

工单派单"处理人"、巡检任务"巡检人"由自由文本改为**可搜索用户下拉**（复用 `/log/operators` 聚合接口，选项带职位后缀，支持手输自定义）。

#### 8.18.3 导出补齐（四处）

操作日志 / 报警列表 / 维修工单 / 巡检任务 新增 Excel 导出（后端 EasyExcel 端点同筛选条件导出 + 前端统一 `utils/download.ts` 下载工具）。

#### 8.18.4 其他修复

- 数据接入"上报数据"成功后同步刷新质量监控区（此前需手动刷新）
- 客户 360 视图 IC 卡流水由逐卡 N 次查询改为单次 IN 查询
- 注意：网关 `/api/log/**` 为 RewritePath 规则（单前缀 `/api/log/export`），与 StripPrefix=2 的模块（`/api/alarm/alarm/export` 等）前缀约定不同
