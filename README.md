# OpenWater · 智慧水务开源平台

OpenWater is an open-source modular monolith for water utility operations, billing, and customer service.

面向单个供水单位的水务业务演示与二次开发基线，采用模块化单体后端与 Vue 3 前端，覆盖客户表务、抄表计费、人工收款、IC 卡账务、运营和报表。组织与授权基于部门、角色和权限码（RBAC），不提供多租户隔离承诺。

> 当前交付适合本地演示、学习与二次开发。首次启动会自动导入演示账号和业务数据；微信/支付宝、读卡硬件、短信通道尚未真实接入。正式使用前请阅读[能力边界](#能力边界)与[部署指南](docs/deploy.md)。

## 快速开始

需要已启动的 Docker Engine / Docker Desktop，以及支持 `up --wait` 的 Docker Compose v2；Bash 首次生成配置还需 `openssl`。从仓库根目录执行；无需在宿主机安装 Java、Maven 或 Node.js。

Windows PowerShell：

```powershell
./scripts/start.ps1
```

Linux、macOS 或 Git Bash：

```bash
bash scripts/start.sh
```

脚本首次生成根目录 `.env`，为数据库密码和 JWT 密钥生成随机值；已有 `.env` 不会被覆盖，随后执行 `docker compose up --build -d --wait`。首次构建需要下载镜像与依赖。

- 页面：<http://127.0.0.1:8088>
- 健康检查：<http://127.0.0.1:8088/actuator/health>
- 默认管理员：`admin / admin123`
- 受限演示账号：`operator / 123456`

**随机基础设施密码不会改变演示账号密码。首次登录后请修改默认账号密码，不要将含演示数据的部署直接暴露到公网。**

默认 Compose 项目名为 `openwater`，包含 `mysql`、`redis`、`backend`、`frontend` 四个服务，仅将前端绑定到本机 `127.0.0.1:${WEB_PORT:-8088}`。前端 Nginx 将 `/api` 转发到 `backend:8080`，健康检查也通过前端同域访问。

### 修改端口与日常启停

如需先生成配置而不启动服务：

```powershell
./scripts/start.ps1 -InitOnly
```

```bash
bash scripts/start.sh --init-only
```

在本地编辑 `.env` 中的 `WEB_PORT`，再运行启动脚本；后续修改端口后执行 `docker compose up -d --wait` 应用配置。

```bash
docker compose ps
docker compose stop
docker compose up -d --wait
```

`stop` 保留容器和数据卷。不要将删除数据卷的命令作为日常停止操作；备份、升级与恢复见[部署指南](docs/deploy.md)。

## 业务范围

| 业务域 | 模块 | 主要功能 |
|---|---|---|
| 系统 | `module-system` | 用户、角色、部门、菜单、字典、登录与操作日志 |
| 资产 | `module-asset` | 客户档案、水表台账、表务变更、过户/销户申请 |
| 计量 | `module-metering` | 阶梯水价、抄表记录、异常识别 |
| 计费 | `module-billing` | 账单生成、核销与回滚、欠费催缴 |
| 支付 | `module-payment` | 支付单、人工确认收款、退款、IC 卡账务、对账、Outbox 补偿 |
| 运营 | `module-ops` | 报警、维修工单、巡检、通知公告 |
| 报表 | `module-report` | 月度统计、DMA 水量平衡、驾驶舱 |

前端侧栏从后端获取菜单树，页面组件由静态路由表注册，按钮使用 `v-perms` 控制显示；最终授权由后端权限校验负责。运营域与报表域可按配置关闭，详见[开发指南](docs/dev.md)。

## 能力边界

- **支付**：现有流程支持人工确认与账务演示；未接入微信/支付宝真实商户下单、签名验签及资金结算，不能据此宣称支持线上真实支付。
- **IC 卡**：提供软件账户与流水操作；没有读卡器驱动、硬件协议或实体卡读写集成。
- **通知**：没有真实短信通道；不要把系统内通知或催缴记录视为短信送达。
- **部署与数据**：Flyway 当前迁移为 V1–V15，V14 演示数据随迁移自动加载，没有独立的纯生产初始化模式；不会自动清除演示账号和业务数据。
- **组织模型**：面向单供水单位与部门 RBAC；多供水单位的租户级隔离、生产初始化分离及外部集成见[路线图](ROADMAP.md)。

## 技术与目录

| 层级 | 技术 |
|---|---|
| 后端 | Java 17、Spring Boot 3.2.10、MyBatis-Plus 3.5.7、Flyway |
| 存储 | MySQL 8、Redis 7 |
| 前端 | Vue 3、TypeScript、Element Plus、Pinia、Vite |
| 安全 | Spring Security 6、JWT、后端方法级权限 |
| 默认部署 | Docker Compose v2、Nginx 同域反向代理 |

```text
openwater-server/       后端 Maven 多模块单体：framework / modules / server
openwater-web/          Vue 3 前端
scripts/                启动、冒烟和源码发行脚本
docker-compose.yml      根目录四服务演示部署
.env.example            配置项模板；实际 .env 不入库
docs/deploy.md          部署、备份与故障排查
docs/dev.md             本地开发、权限与迁移约定
```

完整开发仓库可能保留旧系统和历史内部资料；它们不属于新版默认运行入口，也不属于白名单源码发行包。不要混用旧前后端与新版数据库。

## 验证与源码发行

以下维护脚本要求 Node.js 22 或更高版本，无需额外安装 npm 依赖。

```bash
# 默认检查健康、登录、权限及模块探针，不执行业务写链路
node scripts/smoke.mjs --base-url http://127.0.0.1:8088

# 按白名单生成源码发行包
node scripts/release.mjs
```

改过账号密码时，通过 `SMOKE_ADMIN_PASSWORD`、`SMOKE_OPERATOR_PASSWORD` 环境变量传入，避免把密码写入命令行。`--allow-writes` 会显式启用写链路，仅建议用于可丢弃的隔离测试部署，详见[部署指南](docs/deploy.md)。

源码产物为 `artifacts/openwater-source.tar.gz`，包含新版应用、根部署文件、用户文档、LICENSE、协作文件、脚本与 CI；排除旧系统、环境密钥、依赖目录、编译产物和历史内部计划。源码包不等于数据库备份，也不是预编译的离线安装包。

后端测试和前端构建命令见[开发指南](docs/dev.md)。请以当前提交实际执行的测试报告和 CI 结果为准，文档不将历史测试数量当作本次通过证明。

## 文档与协作

- [部署指南](docs/deploy.md)
- [开发指南](docs/dev.md)
- [贡献指南](CONTRIBUTING.md)
- [安全策略与私密漏洞报告](SECURITY.md)
- [变更记录](CHANGELOG.md)
- [路线图与待实现能力](ROADMAP.md)

## License

本项目采用 [MIT License](LICENSE)。
