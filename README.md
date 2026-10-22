# OpenWater · 智慧水务开源平台

模块化单体智慧水务平台：客户档案 / 表务台账 / 阶梯水价 / 抄表 / 账单核销 / 支付与退款 / IC 卡 / 对账 / 报警中心 / 工单巡检 / 统计报表 / 驾驶舱。

[![License](https://img.shields.io/github/license/jiandandian12/openwater)](LICENSE)
[![Java Version](https://img.shields.io/badge/Java-17+-green)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3-brightgreen)](https://spring.io/projects/spring-boot)
[![Vue3](https://img.shields.io/badge/Vue-3+-42b883)](https://vuejs.org/)

## 技术栈

| 层级 | 技术 |
|------|------|
| 后端 | Java 17 + Spring Boot 3 + MyBatis-Plus 3.5.7 + Flyway |
| 数据库 | MySQL 8 + Redis |
| 前端 | Vue3 + Element Plus + Vite |
| 安全 | Spring Security 6 + JWT |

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

默认账号（V2 种子）：
- 管理员：`admin / admin123`
- 受限演示：`operator / 123456`（用于 403 遮罩演示）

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
# 2. 配置 deploy/.env 四键（凭据现场生成，文件不入库）：
#    MYSQL_USER / MYSQL_PASSWORD / MYSQL_ROOT_PASSWORD / REDIS_PORT
# 3. 打包后端
mvn -pl openwater-server/server -am package -DskipTests
# 4. 启动后端（WATER_JWT_SECRET 必填 ≥32 字符）
java -jar openwater-server/server/target/openwater-server-0.1.0-SNAPSHOT.jar
# 5. 启动验证：POST /api/system/auth/login → code=200 且 data.accessToken 非空
```

> 后端启动环境变量说明：必填 `MYSQL_HOST / MYSQL_USER / MYSQL_PASSWORD / WATER_JWT_SECRET`（≥32 字符）；`MYSQL_PORT / MYSQL_DB / REDIS_HOST / REDIS_PORT` 有默认值。

## 模块结构

Maven 多模块单体（`openwater-server`）+ Vue3 前端（`openwater-web`）：

| 模块 | 职责 |
|------|------|
| **framework/openwater-common** | 统一响应/异常/结果码（纯 POJO 基建） |
| **framework/starter-web** | Web 装配：Result 信封/全局异常/OperLog 切面 |
| **framework/starter-security** | JWT 认证 + `@PreAuthorize("@ss.hasPermi(...)")` 鉴权 |
| **framework/starter-data** | MyBatis-Plus 装配：@MapperScan/MpBaseEntity/乐观锁/逻辑删除 |
| **framework/starter-cache** | Redis 缓存装配 |
| **framework/starter-job** | 任务调度装配 |
| **framework/starter-mq** | 消息装配 |
| **module-system** | 用户/角色/部门/菜单/字典/操作日志/登录认证 |
| **module-asset** | 客户档案/水表台账/表务变更/过户申请 |
| **module-metering** | 阶梯水价/抄表记录（幂等三元组 customer_no+meter_no+read_time） |
| **module-billing** | 账单生成/核销/回滚/欠费催缴 |
| **module-payment** | 支付单/退款/IC 卡/对账 |
| **module-ops** | 报警中心/维修工单/巡检/通知公告（`openwater.modules.ops.enabled` 按需启停） |
| **module-report** | 月度报表（CJJ92）/DMA 水量平衡/驾驶舱（120s 缓存，`openwater.modules.report.enabled` 按需启停） |
| **server** | 单体启动器：Flyway V1~V15 自动迁移 + 统一打包入口 |
| **openwater-web** | Vue3 前端（动态菜单/v-perms 按钮权限） |

本地基础设施编排（MySQL/Redis）见 `openwater-server/deploy/`（docker-compose + `.env`）。

## 核心功能

### 客户与表务管理
- 客户档案 CRUD 及状态管理
- 水表台账全生命周期管理
- 表务变更（换表/维修/拆表）
- 客户变更申请（过户/销户）带审批流

### 计量与计费
- 抄表记录录入与异常检测
- 阶梯水价配置与自动计算
- 账单生成与核销
- 欠费催缴与违约金计算

### 支付与资金
- 支付单创建与回调处理
- 退款与回滚
- IC 卡开户/充值/消费/挂失
- 支付对账（含自动对账）
- 资金链 Outbox 模式保证一致性

### 运营与报表
- 统一报警中心（表具异常/账单逾期/对账差异/IC卡低余额）
- 维修工单派发与闭环
- 巡检任务管理与异常上报
- 月度报表与 DMA 水量平衡分析
- 驾驶舱数据大屏

### 系统管理
- RBAC 权限模型
- 动态菜单与路由
- 按钮级权限控制（v-perms 指令）
- 操作日志与登录日志

## 演示数据

应用启动后 Flyway 自动执行 `V14__demo_showcase.sql`，内置 2026-07~09 三账期端到端演示链：
- 6 客户 / 10 水表 / 50 抄表（含近期日读）
- 18 账单（未缴·已缴·逾期三态）
- 12 支付 / 6 IC 卡（含挂失与低余额）
- 12 资金流水 / 6 对账（含差异）
- 8 报警（四类型×处理态）
- 8 工单（三态机）/ 6 巡检（含异常上报）

全部显式 800 段 id + 业务 uk 防重，重放快速失败。

## 文档

- [部署指南](docs/deploy.md)
- [开发指南](docs/dev.md)
- [设计与实施计划](docs/superpowers/plans)
- [Release Notes](docs/RELEASE-NOTES.md)

## License

[MIT](LICENSE)