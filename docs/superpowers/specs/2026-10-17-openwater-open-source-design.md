# OpenWater 开源化改造 · 设计文档

- 日期：2026-10-17
- 状态：已获用户逐节确认（§1 架构 / §2 前端与交付 / 命名 / RBAC / 用户端路径）
- 前置：现有 water-supply-platform（9 服务微服务）+ water-web（Vue3 管理端），历经多轮安全与资金一致性加固，作为移植源代码库。

## 1. 一句话定位

OpenWater 是面向水务营业单位的**开源收费管理系统**：模块化单体架构，下载即用（MySQL+Redis 即可运行），模块边界清晰便于二次开发。MIT 许可。

参考标杆：ruoyi-vue-pro（多模块单体四层结构、MQ 抽象、starter 切分）；开源卫生对标 tpt-water-utility。国内无成熟 Java 开源水务系统为直接对标，生态位空白。

## 2. 决策记录（全部已确认）

| # | 决策点 | 结论 |
|---|--------|------|
| 1 | 总体路径 | 新目录重建「模块化单体」，从旧工程逐模块移植（不原地改造、不做打包层假单体） |
| 2 | 命名 | OpenWater；`groupId: org.openwater`；包路径 `org.openwater.*`；仓库沿用当前 git 库发布 |
| 3 | 用户端（水用户自助门户） | v1 不做，入 Roadmap |
| 4 | 权限体系 | 标准 RBAC：菜单管理 + 动态菜单 + 按钮级权限（v-hasPermi）；部门数据权限入 Roadmap |
| 5 | 业务范围 | 核心漏斗：客户档案、水表、水价、抄表、账单、收费、IC卡、催缴、报表、大屏；运营次级模块：工单/巡检/报警（表务并入 asset）；砍掉：多级公司数据接入中心（字段映射/血缘/同步流水） |
| 6 | 组织模型 | 单组织 + 部门（一个部署实例 = 一个供水单位；去 1/2/3 级公司层级） |
| 7 | 许可证 | MIT |
| 8 | 鉴权栈 | Spring Security 6 + JWT 自建（替代 Sa-Token；复用旧 JwtUtil/防暴破/安全加固成果） |
| 9 | 可选增强 | Kafka / Nacos / XXL-Job 不是运行必需；默认栈只要 MySQL + Redis |

## 3. 仓库布局

```
D:\shuiwu\                      # 即未来 OpenWater 公开仓库
├── openwater-server\           # ★ 新后端（Maven 多模块，开源主体）
├── openwater-web\              # ★ 新前端（复制 water-web 后改造）
├── water-supply-platform\      # 旧后端：开发期只读对照，发版前整体移除
├── water-web\                  # 旧前端：同上
└── docs\                       # 面向用户文档：quickstart / architecture / development
```

- 开发期旧目录一个字节不动，作为移植活字典。
- 仓库内同时存在无关杂物（safe-code/、pelican-3d/、.venv/ 等）——发版前统一清理，另记清理清单，不属于本设计范围。

## 4. 后端架构（openwater-server，16 个 pom 含聚合根）

```
openwater-server/
├── pom.xml                        # 根：dependencyManagement 统一版本 + 聚合
├── framework/                     # 纯技术零业务
│   ├── openwater-common/          # 零依赖内核：Result/PageResult/BusinessException/常量/工具/注解/雪花ID
│   ├── starter-web/               # Web + Jackson(雪花ID→String) + 参数校验 + 全局异常 + Excel 导出
│   ├── starter-security/          # Spring Security 6 + JWT：登录、防暴力破解、过滤器链、权限注解
│   ├── starter-data/              # MyBatis-Plus：BaseEntity(主键/审计字段/逻辑删除/乐观锁)、分页、字段填充
│   ├── starter-cache/             # Redis + Redisson + 幂等组件
│   ├── starter-job/               # @Scheduled 实现 + 可选 XXL-Job profile
│   └── starter-mq/                # 默认 ApplicationEvent 实现 + 可选 Kafka profile（接口不变）
├── modules/                       # 业务模块，依赖方向严格自上而下单向
│   ├── module-system/             # RBAC：用户/角色/菜单/部门/字典/操作日志/登录日志（新写为主，登录防暴破逻辑移植）
│   ├── module-asset/              # 客户档案 + 水表台账 + 表务（换表/移表/拆装）
│   ├── module-metering/           # 水价配置 + 抄表 + 用量自动计算
│   ├── module-billing/            # 账单生成 + 阶梯水价 + 逾期/违约金 + 催缴
│   ├── module-payment/            # 收费/退款/回调幂等 + IC卡(开卡/充值/消费/挂失) + 对账
│   ├── module-ops/                # 工单 + 巡检 + 报警
│   └── module-report/             # 报表统计 + 大屏聚合接口（只读，SQL 聚合下推保留）
└── server/                        # 唯一启动器：OpenWaterApplication + application.yml 模板 + Banner
```

**依赖规则**：`server → module-* → framework → common`；业务模块之间只允许「下层被上层用」（如 payment 可 import billing 的 Service 接口，反之禁止；report 只读其余模块的数据）。单向依赖由模块拆分物理保证，违反即编译不过。

## 5. 机制映射（旧 → 新）

| 旧机制 | 新方案 |
|---|---|
| Nacos + Gateway 双前缀 `/api/{模块}/{模块}/{方法}` | 单应用直连，`/api/{module}/{resource}` REST 风格 |
| OpenFeign 跨服务调用 | 本地 Service 接口调用 |
| AuthGatewayFilter + Sa-Token 双层鉴权 | starter-security 单过滤器链 + `@PreAuthorize` / 前端 `v-hasPermi` |
| Kafka 事件总线 | `ApplicationEvent`（starter-mq 可切 Kafka，业务代码零改动） |
| XXL-Job 调度 | `@Scheduled`（xxl 保留可选开关） |
| 9 服务多库 | 单库 `openwater`，Flyway 管理迁移 + 种子脚本 |
| 多级公司层级 | 单组织 + 部门树 |

**原样保留的资产**：支付回调幂等/退款校验、账单核销原子累加、IC卡 Redisson 条件更新、催缴违约金 SQL、抄表与账单幂等唯一索引、雪花 ID Long→String 序列化、GlobalExceptionHandler 全家桶、既有单测。

**彻底砍掉**：多级公司数据接入/字段映射/血缘、t_data_sync_record 同步流、Nacos 依赖、网关层。

## 6. 前端（openwater-web = 复制 water-web 后改造）

- 动态菜单：登录后从 `/api/system/auth/routes` 拉菜单树注册路由；淘汰 `meta.roles` 静态过滤；静态路由仅 login/404/守卫。
- 按钮权限：`v-hasPermi` 指令；权限码集合存 Pinia，后端下发。
- API 层：22 个 api 模块 URL 改单前缀 REST；`request.ts` 的 Bearer Token / 401 跳登录逻辑不动。
- 新增页面：system 模块 6 个管理页（用户/角色/菜单/部门/字典/日志），左树右表布局。
- 大屏：保留，数据源切 `/api/report/dashboard/*`，1920×1080 自适应逻辑不动。
- 品牌：登录页/标题/OpenAPI 面板统一 OpenWater。

## 7. 数据、种子与交付

- 单库 `openwater`；`Flyway`：`V1__schema.sql`（全套表）+ `V2__seed.sql`（种子数据）。
- 种子数据集：1 供水组织 / 3 部门 / ~200 客户与水表 / 近 6 个月账单（含欠费、违约金样例）/ 若干工单与报警。
- 默认账号 admin/admin123，README 显著提醒修改密码；敏感配置从 `.env.example` 注入，必填、无内置默认口令。
- docker-compose 默认栈 = MySQL + Redis；增强栈（Kafka/Nacos/XXL）放 `docker-compose.extra.yml`。
- 一键启动：`start.bat` + `start.sh`；健康检查 `/actuator/health`；README 快速开始 ≤3 条命令。

## 8. 开源工程卫生

- `LICENSE`(MIT)、`README.md`(中文为主+英文简介)、`CONTRIBUTING.md`、`SECURITY.md`、`CHANGELOG.md`、`ROADMAP.md`（用户端小程序/多租户/部门数据权限/远传水表 IoT 接入）。
- GitHub Actions CI：JDK17 `mvn verify` + 前端 build。
- `EditorConfig`；API 文档 springdoc + Knife4j 自动生成。

## 9. 测试策略

- **资金链红线**：账单核销原子性、支付回调幂等+重放、退款核销回滚、IC卡流水与余额一致性——旧单测随迁移带入并补强边界。
- 每模块核心 Service 必有单测；不设形式化总覆盖率指标。
- **模块收口标准**：`mvn verify` 全绿 + 应用可启动 + 该模块经种子数据冒烟跑通一条业务链。

## 10. 迁移节奏（7 步，顺序即依赖序）

1. 骨架 + framework 全部 starter + module-system（登录/RBAC 全通）
2. module-asset（客户 + 水表 + 表务）
3. module-metering（水价 + 抄表）
4. module-billing（账单 + 阶梯 + 催缴）
5. module-payment（收费 + IC卡 + 对账）
6. module-ops + module-report
7. openwater-web 切换 + 种子打磨 + 文档集 + 开源文件 + 发 v0.1.0

每步完成一个模块，收口标准见 §9；核心漏斗（②→⑤）优先，⑥ 可整体裁剪装/不装（模块化单体按需启停能力自 ① 起同时验证）。

## 11. 非目标（v1 明确不做）

水用户自助门户 / 小程序、多租户、部门数据权限、GIS、生产设备 IoT 直连、多语言界面（仅 README 双语简介）。

## 12. Roadmap（v0.1.0 之后）

消费端 H5/小程序（账单查询+缴费）、部门数据权限、多租户、远传水表接入与产销差分析、同业报表模板市场。
