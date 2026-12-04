# 开发指南

本文针对 `openwater-server` 与 `openwater-web` 的新版模块化单体。默认演示部署先看[部署指南](deploy.md)；贡献流程见[CONTRIBUTING](../CONTRIBUTING.md)。

## 1. 环境与目录

开发环境使用 Java 17、Maven 3.8+、Node.js 22+、MySQL 8、Redis 7。Node.js 22+ 同时用于仓库维护脚本；容器部署本身不要求宿主机安装这些构建工具。

```text
openwater-server/
├── pom.xml                         Maven 聚合与版本管理
├── framework/                      common / starter-web / security / data / cache / job / mq
├── modules/                        七个业务域
│   ├── module-system/
│   ├── module-asset/
│   ├── module-metering/
│   ├── module-billing/
│   ├── module-payment/
│   ├── module-ops/
│   └── module-report/
├── server/                         单体入口与 db/migration/V1–V15
└── deploy/docker-compose.yml       仅 MySQL/Redis 的宿主机开发基础设施
openwater-web/
├── src/api/                        HTTP 请求封装与业务接口
├── src/views/                      业务页面
├── src/layouts/                    布局与动态侧栏
├── src/router/                     显式注册的静态路由与守卫
├── src/store/                      用户、角色、权限状态
└── src/directives/                 角色及权限指令
scripts/                            启动、冒烟、源码发行
docker-compose.yml                  默认四服务演示部署
```

完整仓库中可能还有旧系统与历史内部资料；二次开发和源码发行以新版路径为准，不需要旧系统才能运行。不要在新旧系统之间混用数据库或前端接口。

## 2. 宿主机运行

以下命令除注明外均从仓库根目录执行。不要同时启动根四服务部署和开发基础设施；如必须并存，应自行隔离项目名、端口和数据卷。

### 基础设施

可以使用自备的 MySQL 8、Redis 7，也可使用开发专用编排。先生成根 `.env`：

```powershell
./scripts/start.ps1 -InitOnly
```

```bash
bash scripts/start.sh --init-only
```

仅启动开发基础设施，显式指定独立项目名与配置文件：

```bash
docker compose --env-file .env -p openwater-dev -f openwater-server/deploy/docker-compose.yml up -d --wait
```

开发编排固定创建 `openwater` 数据库，将 MySQL 绑定到 `127.0.0.1:3306`，将 Redis 绑定到 `127.0.0.1:${REDIS_PORT:-6379}`。它复用根 `.env` 的 MySQL 账号配置；如需更换 Redis 宿主端口，在本地配置中补充 `REDIS_PORT` 并同步后端环境变量。根默认部署也使用 `openwater` 库，若自行调整数据库名，必须同时核对编排和应用连接配置。

停止时使用相同参数，保留开发数据：

```bash
docker compose --env-file .env -p openwater-dev -f openwater-server/deploy/docker-compose.yml stop
```

### 后端环境变量

Spring Boot 不会自动读取根 `.env`。在 IDE 的私有运行配置或当前进程环境中注入以下变量，不要提交含真实值的运行配置，也不要把 `.env` 当 shell 脚本执行。

| 变量 | 默认值 | 说明 |
|---|---|---|
| `MYSQL_HOST` | 无 | 宿主机开发通常为 `127.0.0.1` |
| `MYSQL_PORT` | `3306` | 数据库端口 |
| `MYSQL_DB` | `openwater` | 数据库名 |
| `MYSQL_USER` | 无 | 已授权的业务账号 |
| `MYSQL_PASSWORD` | 无 | 与数据库实际账号一致的密码 |
| `REDIS_HOST` | `localhost` | Redis 地址 |
| `REDIS_PORT` | `6379` | 与宿主机映射一致 |
| `REDIS_PASSWORD` | 空 | 使用认证时设置 |
| `WATER_JWT_SECRET` | 无 | 至少 32 字符的强随机密钥；禁止公开默认值 |
| `OPENWATER_MODULES_OPS_ENABLED` | `true` | 运营域装配开关 |
| `OPENWATER_MODULES_REPORT_ENABLED` | `true` | 报表域装配开关 |
| `SPRINGDOC_ENABLED` | `false` | Springdoc 文档开关 |
| `KNIFE4J_ENABLE` | `false` | Knife4j 开关 |

启动前先运行测试和打包：

```bash
mvn -f openwater-server/pom.xml -B clean verify
java -jar openwater-server/server/target/openwater-server-0.1.0-SNAPSHOT.jar
```

JAR 名称以当前 `pom.xml` 版本及 `target` 实际产物为准。默认后端端口 `8080`，首次连接空库会自动执行 V1–V15，包括演示数据。不能把这一步当作纯生产初始化。

### 前端

另开终端：

```bash
npm --prefix openwater-web ci
npm --prefix openwater-web run dev -- --host 127.0.0.1
```

默认访问 <http://127.0.0.1:5173>，Vite 将 `/api` 代理到 `http://127.0.0.1:8080`；修改后端端口时同步修改开发代理。开发代理目前针对 `/api`，宿主机开发的健康检查可直接访问 `http://127.0.0.1:8080/actuator/health`。

请将开发服务保持在受控环境，不要将 Vite 开发服务器作为生产入口。容器部署的 Nginx 同域健康检查与此开发代理是不同配置。

## 3. 后端约定

- 业务类按域位于 `org.openwater.system`、`asset`、`metering`、`billing`、`payment`、`ops`、`report` 等包中。沿用相邻模块实际结构，不要求每个模块都有全部分层。
- `server` 是单体装配入口。`ops`、`report` 由 `org.openwater.module.*` 中的条件配置扫描，业务代码仍位于各自业务根包；关闭域会取消相应控制器、服务和任务装配，不会删除数据库表或自动清理前端菜单。
- Mapper 由数据 starter 的统一扫描注册；业务实体沿用 `MpBaseEntity` 的主键、审计、逻辑删除与版本字段约定。
- 控制器返回 `Result<T>` 信封（`code/message/data/timestamp`），业务错误使用既有 `BusinessException` 与 `ResultCode`。
- 写操作沿用 `@OperLog` 和 `@PreAuthorize("@ss.hasPermi('权限码')")`；权限码应与菜单种子中的 `perm` 完全一致，不能只在前端控制按钮。
- 跨域在单体内调用明确的服务接口，保持依赖单向；不要新增内部 HTTP/Feign 调用或循环依赖。
- 支付当前是人工确认流程。外部支付接入需另行实现渠道通信、验签、幂等与退款对账，不能把现有成功确认端点当作匿名渠道回调。

### 新模块接入

1. 在 `openwater-server/modules/module-xxx` 建立模块，按需依赖现有 starter。
2. 在聚合 POM 注册模块，并在启动器 POM 中声明依赖；需要统一管理版本时同步父 POM 的依赖管理。
3. 明确包扫描和 Mapper 扫描范围；可选域参照运营域、报表域条件装配，避免意外进入常驻扫描。
4. 增加实体、服务、控制器、后端权限、操作日志及相应测试；按实际业务需要分层。
5. 用下一个可用 Flyway 版本增加结构和菜单权限，随后增加前端 API、页面及静态路由。

### Flyway 迁移纪律

- 当前迁移链为 **V1–V15，全部保留原样**。新增迁移从下一可用版本开始（当前为 V16），提交前检查是否有并行开发占用版本号。
- 不修改已应用的 SQL，不删除、编辑迁移历史表，不以任意 baseline/repair 绕过校验。
- 明确 DDL、数据变更及兼容性，检查唯一约束、已有业务数据与种子 ID 冲突；结构与种子变更应清晰分离。
- V14 演示数据随现有迁移执行，生产初始化分离仍是[待实现事项](../ROADMAP.md)，不要通过改写旧 V14 达成。
- 变更应同时考虑空库安装与已有库升级。单元测试不替代真实 MySQL 上的迁移验证，后者只在隔离数据库执行。

## 4. 前端权限与路由

### 请求入口

业务页面通过 `src/api/` 调用后端，不直接创建 axios 客户端。`src/api/request.ts` 默认使用 `/api`（可由 `VITE_API_BASE` 覆盖），注入 Bearer 令牌并处理统一响应信封。HTTP 401 与信封 `code=401` 都会清理令牌并返回登录页。

### 动态菜单、静态路由

- `GET /api/system/auth/routes` 提供侧栏菜单树。
- 页面组件与可访问路径在 `src/router/index.ts` **静态注册**；后端菜单不会自动生成或下载新页面组件。
- 菜单 `path` 需与静态路由实际路径一致；新增页面必须同时注册路由并配置后端菜单。
- 角色来自 `GET /api/system/auth/profile`，部分页面用 `meta.roles` 约束进入。
- 权限码来自 `GET /api/system/auth/perms`，写按钮使用 `v-perms` 与用户 store 判定显示。刷新后的权限加载由路由守卫协调。
- 菜单可见性、前端路由守卫和按钮隐藏只改善交互；后端必须独立校验每个受保护操作。

### 新增页面

1. 在 `src/api/<域>.ts` 增加调用，核对后端 URL、请求字段和返回类型。
2. 在 `src/views/` 实现页面，复用既有请求封装、错误反馈和权限指令。
3. 在静态路由表注册路径，核对与菜单一致，并按需声明角色限制。
4. 通过新增迁移补充后端菜单与按钮权限及授权关系，不能改写既有 seed。
5. 验证管理员和受限账号的菜单、按钮与直接 API 请求，防止仅 UI 层限制。

## 5. 验证与源码发行

### 后端与前端

```bash
mvn -f openwater-server/pom.xml -B clean verify
npm --prefix openwater-web ci
npm --prefix openwater-web run test
npm --prefix openwater-web run build
```

`build` 包含 `vue-tsc --noEmit` 与 Vite 生产构建。现有后端测试主要使用 Mockito 隔离依赖；以具体测试实现为准，不能据此宣称真实数据库、Redis 和部署链路都已验证。

前端 `npm run test` 用 Vitest 跑单元测试（当前覆盖用户 store 的角色/权限判定与登录登出状态流转）。它只验证纯逻辑，不替代后端接口契约测试或浏览器端页面验证；新增 store 或可提取的纯逻辑时，优先补单元测试。

请在贡献说明中记录实际命令、退出状态和验证范围。测试数量以当前提交的 Surefire 报告和 CI 结果为准；不把历史记录当作当前版本通过证明。新改动有失败、跳过或未执行项时如实注明。

### 运行中实例冒烟

```bash
node scripts/smoke.mjs --base-url http://127.0.0.1:8088
```

默认检查健康、登录、权限及模块探针。宿主机开发可把地址改为 `http://127.0.0.1:8080`。密码使用 `SMOKE_ADMIN_PASSWORD` 与 `SMOKE_OPERATOR_PASSWORD` 环境变量传入；PowerShell 无回显输入与清理方式见[部署指南](deploy.md#冒烟检查nodejs-22)。

`--allow-writes` 显式启用写链路，只在可丢弃的隔离部署运行，不能指向真实业务库。成功或失败都会保留测试记录，脚本不会自动清理。登录仍可能写入审计记录。不要为让冒烟通过而恢复演示账号的弱密码。

### 生成源码包

```bash
node scripts/release.mjs
```

脚本无需额外 npm 依赖，产物为 `artifacts/openwater-source.tar.gz`。它按白名单打包新版源码、根部署、用户文档、LICENSE、协作文件、脚本和 CI，不含旧系统、`.env` 等环境值、依赖目录、编译产物与历史内部计划。

维护者发布前应检查实际归档条目、依赖锁文件、文档入口和敏感信息排除结果，并保存对应提交的真实验证结果。脚本生成归档不等于完成发布、测试或生产验收。

## 6. 协作边界

- 控制修改范围，不顺手改旧系统、迁移历史或无关页面。
- 使用明确文件路径暂存；共享工作区不使用根目录 `git add .` 或 `git add -A`。
- 不提交 `.env`、访问令牌、数据库导出、客户资料、依赖目录和构建产物。
- 提交前检查变更差异，说明目的、验证结果与兼容性；详细流程见[贡献指南](../CONTRIBUTING.md)。
- 安全漏洞通过[安全策略](../SECURITY.md)中的私密渠道报告，不公开可直接利用的细节。
