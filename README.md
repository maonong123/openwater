# 水务数据资源整合平台

面向 B 端水务业务的一体化数字化管理平台：将二级、三级供水公司的数据统一接入总公司，覆盖 **数据接入、抄表、账单、支付、IC 卡、对账、客户档案、催缴、表务、工单、巡检、报警、报表、大屏** 等核心业务。

## 仓库结构

```
shuiwu（本仓库根目录）
├── water-supply-platform/    # 后端：Java 17 + Spring Cloud 微服务（9 个模块）
├── water-web/                # 前端：Vue 3 + TypeScript + Vite 管理后台 + 数据大屏
├── docs/                     # 设计/计划/验证文档（superpowers）与学习资料
├── _tools/                   # 数据库检查/初始化辅助脚本（DbCheck、InitDb）
└── README.md                 # 本文件
```

## 技术架构

| 端 | 技术 |
| --- | --- |
| 后端 | JDK 17 · Spring Boot 3.2.x · Spring Cloud 2023.0.1 · Spring Cloud Alibaba（Nacos）· MyBatis-Plus · MySQL 8 · Redis(Redisson) · Kafka · XXL-Job · Sa-Token/JWT · Knife4j |
| 前端 | Vue 3.4 · TypeScript · Vite 5 · Element Plus · Pinia · Vue Router · Axios · ECharts 6 |

### 微服务与端口

| 服务 | 端口 | 职责 |
| --- | --- | --- |
| water-gateway | 8080 | 网关：JWT/内部密钥强校验、`lb://` 服务发现路由（统一 `/api/模块/模块/方法` 双前缀约定） |
| water-data-center | 8081 | 数据接入中心 + 报警/报表/客户/催缴/表务/工单/巡检/通知/日志/系统监控 |
| water-service-meter | 8082 | 抄表 |
| water-service-reconcile | 8083 | 对账 |
| water-service-payment | 8084 | 支付（与账单联动核销/回滚） |
| water-service-iccard | 8085 | IC 卡（Redisson 分布式锁、资金流水） |
| water-service-billing | 8086 | 账单（阶梯水价、逾期标记） |
| water-service-user | 8087 | 用户/鉴权（JWT 签发、登录防暴力破解） |
| water-common | - | 公共库：统一响应/异常/BaseEntity/AuthInterceptor 自动装配/Jackson Long→String |

## 快速开始

### 1. 启动基础设施

```bash
cd water-supply-platform
docker compose up -d          # Nacos / MySQL / Kafka / Redis（首次启动自动执行 sql/init.sql）
```

### 2. 启动后端

```bash
./start-all.sh                # 一键打包 + 启动全部服务
```

### 3. 启动前端

```bash
cd ../water-web
npm install
npm run dev                   # http://localhost:5173，/api 代理至网关 8080
```

### 默认账号

| 账号 | 密码 | 角色 |
| --- | --- | --- |
| admin | admin123 | 超级管理员 |
| operator | 123456 | 操作员 |

## 关键约定

- **鉴权**：网关 `AuthGatewayFilter` 校验 JWT/内部密钥；JWT 透传 `X-User-Id`/`X-Role-Key`；下游服务 Sa-Token 二次鉴权，`@RequireRoles` 控制接口级角色。
- **服务间调用**：OpenFeign + Nacos 服务发现，拦截器自动注入 `X-Internal-Secret`；`FeignErrorDecoder` 解析远端业务错误。
- **幂等**：抄表以 `customerNo + meterNo + readTime`、账单以 `customerNo + billMonth` 为自然键，数据库唯一索引兜底并发重复。
- **消息**：各公司数据上报按 `dataType` 路由 Kafka 主题，消费者按字段映射转换后经 Feign 分发至各业务服务。
- **Long 精度**：雪花 ID 全局序列化为字符串（`JacksonConfig`），避免前端 JS 精度丢失。

## 文档索引

| 文档 | 位置 |
| --- | --- |
| 后端详细说明（模块/链路/环境变量/v2~v16 演进记录） | [water-supply-platform/README.md](water-supply-platform/README.md) |
| 前端页面/接口映射说明 | [water-web/README.md](water-web/README.md) |
| 设计与实施计划（specs/plans/verification） | [docs/superpowers/](docs/superpowers/) |
| 数据库脚本（初始化 + upgrade-002~009 增量） | [water-supply-platform/sql/](water-supply-platform/sql/) |