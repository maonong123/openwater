# OpenWater · 智慧水务开源平台

模块化单体智慧水务平台：客户档案 / 表务台账 / 阶梯水价 / 抄表 / 账单核销 / 支付与退款 / IC 卡 / 对账 / 报警中心 / 工单巡检 / 统计报表 / 驾驶舱。

- 技术栈：Java 17 + Spring Boot 3 + MyBatis-Plus 3.5.7 + Flyway + MySQL 8 + Redis + Vue3 + Element Plus + Vite
- 协议：[MIT](LICENSE)

## 快速开始

### 后端（openwater-server）

```bash
cd openwater-server
# 1. 准备 MySQL 8 与 Redis（可用任意实例；建库 openwater）
# 2. 配置环境变量（或 deploy/.env）：
#    MYSQL_HOST / MYSQL_PORT / MYSQL_USER / MYSQL_PASSWORD / MYSQL_DB / REDIS_HOST / REDIS_PORT
#    WATER_JWT_SECRET（必填，≥32 字符；空值 SecretValidator 拒启动）
# 3. 启动（Flyway 自动建表 V1~V15）：
mvn -pl server -am package -DskipTests
java -jar server/target/openwater-server-0.1.0-SNAPSHOT.jar
```

默认账号（V2 种子）：`admin / admin123`（管理员）、`operator / 123456`（受限演示账号，用于 403 遮罩演示）。

### 前端（openwater-web）

```bash
cd openwater-web
npm install
npm run dev        # 开发：http://localhost:5173（/api 代理到 127.0.0.1:8080）
npm run build      # 产物 dist/
```

### 一键链路（本地最小跑通）

```bash
# 1. 起 MySQL 8（宿主 3306）+ Redis 7（宿主端口 REDIS_PORT 可调，冲突环境示例 16379）
cd openwater-server/deploy && docker compose up -d && cd ../..
# 2. 配置 deploy/.env 四键（凭据现场生成，文件不入库；键名用途表见 docs/deploy.md）：
#    MYSQL_USER / MYSQL_PASSWORD / MYSQL_ROOT_PASSWORD / REDIS_PORT
# 3. 打包后端（首次执行前置：单测跑批用 mvn verify，跳过测试一键打包如下）
mvn -pl openwater-server/server -am package -DskipTests
# 4. 启动后端（Flyway 自动建表 V1~V15；WATER_JWT_SECRET 必填 ≥32 字符，空值拒启动）
java -jar openwater-server/server/target/openwater-server-0.1.0-SNAPSHOT.jar
# 5. 启动验证（HTTP 探针）：POST /api/system/auth/login → code=200 且 data.accessToken 非空（口径见 docs/deploy.md「启动验证」）
```

> 后端启动 env 注入表见 [docs/deploy.md](docs/deploy.md)：必填 `MYSQL_HOST / MYSQL_USER / MYSQL_PASSWORD / WATER_JWT_SECRET`（≥32 字符）；`MYSQL_PORT / MYSQL_DB / REDIS_HOST / REDIS_PORT` 有默认值。

## 模块结构

Maven 多模块单体（`openwater-server`）+ Vue3 前端（`openwater-web`）：

| 模块 | 职责 |
|---|---|
| framework/openwater-common | 统一响应/异常/结果码（纯 POJO 基建） |
| framework/starter-web | Web 装配：Result 信封/全局异常/OperLog 切面 |
| framework/starter-security | JWT 认证 + `@PreAuthorize("@ss.hasPermi(...)")` 鉴权 |
| framework/starter-data | MyBatis-Plus 装配：`@MapperScan("org.openwater.**.mapper")`/MpBaseEntity/乐观锁/逻辑删除 |
| framework/starter-cache | Redis 缓存装配 |
| framework/starter-job | 任务调度装配 |
| framework/starter-mq | 消息装配 |
| module-system | 用户/角色/部门/菜单/字典/操作日志/登录认证 |
| module-asset | 客户档案/水表台账/表务变更/过户申请 |
| module-metering | 阶梯水价/抄表记录（幂等三元组 customer_no+meter_no+read_time） |
| module-billing | 账单生成/核销/回滚/欠费催缴 |
| module-payment | 支付单/退款/IC 卡/对账 |
| module-ops | 报警中心/维修工单/巡检/通知公告（`openwater.modules.ops.enabled` 按需启停） |
| module-report | 月度报表（CJJ92）/DMA 水量平衡/驾驶舱（120s 缓存，`openwater.modules.report.enabled` 按需启停） |
| server | 单体启动器：Flyway V1~V15 自动迁移 + 统一打包入口 |
| openwater-web | Vue3 前端（动态菜单/v-perms 按钮权限） |

本地基础设施编排（MySQL/Redis）见 `openwater-server/deploy/`（docker-compose + `.env`，凭据文件不入库）。

## 演示数据

应用启动后 Flyway 自动执行 `V14__demo_showcase.sql`，内置 2026-07~09 三账期端到端演示链：6 客户 / 10 水表 / 50 抄表（含近期日读）/ 18 账单（未缴·已缴·逾期三态）/ 12 支付 / 6 IC 卡（含挂失与低余额）/ 12 资金流水 / 6 对账（含差异）/ 8 报警（四类型×处理态）/ 8 工单（三态机）/ 6 巡检（含异常上报）。全部显式 800 段 id + 业务 uk 防重，重放快速失败。

## 文档

- 部署指南：[docs/deploy.md](docs/deploy.md)
- 开发指南：[docs/dev.md](docs/dev.md)
- 设计与实施计划（specs/plans）：[docs/superpowers/](docs/superpowers/)
- Release Notes：[docs/RELEASE-NOTES.md](docs/RELEASE-NOTES.md)（[网页版](docs/release-notes.html)）

## License

[MIT](LICENSE)
