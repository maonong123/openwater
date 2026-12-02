# 部署指南

本文以仓库根目录的 Docker Compose 为默认部署入口。OpenWater 当前是面向单供水单位的演示与二次开发基线：一个 Spring Boot 模块化单体、一个 Nginx 前端、MySQL 8 和 Redis 7。

> **数据边界**：首次启动会执行 Flyway V1–V15，其中 V14 自动导入演示业务数据，V2 包含默认账号。当前没有独立的纯生产初始化模式；请勿把本流程当作已完成生产验收的安装过程。真实支付、读卡硬件与短信通道尚未接入，详见[README](../README.md#能力边界)与[路线图](../ROADMAP.md)。

## 1. 环境要求

| 场景 | 要求 |
|---|---|
| 容器演示部署 | Docker Engine 或 Docker Desktop 已启动；Docker Compose v2 支持 `up --wait` |
| 启动脚本 | Windows PowerShell，或 Linux/macOS/Git Bash 的 Bash；Bash 首次生成配置需 `openssl` |
| 冒烟与源码打包 | Node.js 22+；脚本无需额外 npm 依赖 |
| 宿主机开发 | Java 17、Maven 3.8+、Node.js 22+；见[开发指南](dev.md) |

先检查 `docker version` 与 `docker compose version`。首次启动需联网下载镜像和构建依赖。所有未特别注明的命令均从仓库根目录执行。

## 2. 首次启动

Windows PowerShell：

```powershell
./scripts/start.ps1
```

Bash：

```bash
bash scripts/start.sh
```

启动脚本会：

1. 在根目录没有 `.env` 时，按 `.env.example` 生成本地配置，并生成随机数据库密码和 JWT 签名密钥。
2. 保留已有 `.env`；重跑脚本不会覆盖已有配置，也不会替换现有数据库密码。
3. 执行 `docker compose up --build -d --wait`，等待 Compose 健康检查。

`.env.example` 是配置模板，`.env` 才是本地实际配置。不要将 `.env`、数据库导出或带令牌的调试日志提交到仓库、上传工单或截图外发。不要对 `.env` 执行 `source` 或点加载，把它作为配置文件而非脚本。

### 先配置后启动

仅生成 `.env`：

```powershell
./scripts/start.ps1 -InitOnly
```

```bash
bash scripts/start.sh --init-only
```

编辑根 `.env` 中的 `WEB_PORT` 可更改宿主机前端端口，默认 `8088`。随后运行启动脚本。已有部署修改端口后，可执行 `docker compose up -d --wait` 重新创建受影响容器。

其余配置项请以 `.env.example` 与 `docker-compose.yml` 为准。**已有 MySQL 数据卷的初始化账号密码不会因为修改环境变量而自动更新**；更改数据库凭据需安排停机，先备份，在数据库中更新账号，再同步应用配置，不能靠重新生成 `.env` 完成轮换。JWT 密钥变更会使已签发令牌失效。

### 默认拓扑

| 服务名 | 用途 | 宿主机访问 |
|---|---|---|
| `mysql` | MySQL 8，持久化业务数据 | 根 Compose 不发布数据库端口 |
| `redis` | Redis 7 | 根 Compose 不发布 Redis 端口 |
| `backend` | Spring Boot，容器内端口 `8080` | 根 Compose 不发布后端端口 |
| `frontend` | Nginx 静态前端与反向代理 | `127.0.0.1:${WEB_PORT:-8088}` |

默认 Compose 项目名为 `openwater`。应用请求通过前端同域 `/api` 转发到 `backend:8080`，保留 `/api` 前缀；`/actuator/health` 也经前端访问。不要把容器服务名 `backend` 写入浏览器访问地址。

如需远程访问，应由部署方另行配置受控入口、HTTPS、访问控制与备份，先修改所有演示密码并评估演示数据处理方案；不要直接把当前演示绑定改为公网暴露。

## 3. 访问与验证

```bash
docker compose ps
```

默认页面为 <http://127.0.0.1:8088>。健康检查地址为 <http://127.0.0.1:8088/actuator/health>，应返回 `status: UP`。端口已修改时同步调整以下命令。

PowerShell：

```powershell
Invoke-RestMethod -Uri 'http://127.0.0.1:8088/actuator/health'
```

Bash：

```bash
curl --fail --silent --show-error http://127.0.0.1:8088/actuator/health
```

### 首次登录

| 账号 | 初始密码 | 用途 |
|---|---|---|
| `admin` | `admin123` | 管理员演示 |
| `operator` | `123456` | 受限业务账号，验证权限差异 |

随机数据库密码与 JWT 密钥**不会随机化上述账号密码**。首次登录后在个人信息的改密功能中修改密码；管理员应同时处理其他演示账号。前端隐藏按钮不能代替后端授权。

登录接口为 `POST /api/system/auth/login`，正常业务响应的 `code` 为 `200`，`data.accessToken` 非空。健康检查成功只说明健康端点就绪，不代表业务链路、权限与外部集成已全部验收。

### 冒烟检查（Node.js 22+）

```bash
node scripts/smoke.mjs --base-url http://127.0.0.1:8088
```

默认检查健康、登录、权限及模块探针，不运行业务写链路；登录本身仍可能产生认证与审计记录。修改演示密码后，用 `SMOKE_ADMIN_PASSWORD` 与 `SMOKE_OPERATOR_PASSWORD` 环境变量注入，不把密码放入命令行参数。

PowerShell 无回显输入示例：

```powershell
$adminCredential = Get-Credential -UserName 'admin' -Message '输入管理员密码'
$operatorCredential = Get-Credential -UserName 'operator' -Message '输入受限演示账号密码'
try {
    $env:SMOKE_ADMIN_PASSWORD = $adminCredential.GetNetworkCredential().Password
    $env:SMOKE_OPERATOR_PASSWORD = $operatorCredential.GetNetworkCredential().Password
    node scripts/smoke.mjs --base-url http://127.0.0.1:8088
} finally {
    Remove-Item Env:SMOKE_ADMIN_PASSWORD -ErrorAction SilentlyContinue
    Remove-Item Env:SMOKE_OPERATOR_PASSWORD -ErrorAction SilentlyContinue
    $adminCredential = $null
    $operatorCredential = $null
}
```

Bash 无回显输入示例：

```bash
read -r -s -p '管理员密码: ' SMOKE_ADMIN_PASSWORD
printf '\n'
read -r -s -p '受限演示账号密码: ' SMOKE_OPERATOR_PASSWORD
printf '\n'
export SMOKE_ADMIN_PASSWORD SMOKE_OPERATOR_PASSWORD
node scripts/smoke.mjs --base-url http://127.0.0.1:8088
unset SMOKE_ADMIN_PASSWORD SMOKE_OPERATOR_PASSWORD
```

只有明确传入 `--allow-writes` 才启用写链路：

```bash
node scripts/smoke.mjs --base-url http://127.0.0.1:8088 --allow-writes
```

**写链路会修改业务数据，仅在可丢弃的隔离测试部署执行。** 不应对真实业务库或他人共享的演示实例执行。测试记录使用独立业务前缀，成功或失败后都会保留，脚本不会自动清理；验收后由运维确认隔离环境的目标再人工清理。退出码与脚本输出是当次结果，本文不预先声明本次测试通过。

## 4. 日常停止、重启与日志

```bash
# 停止服务，保留容器和数据卷
docker compose stop

# 按当前配置启动或重建需要更新的容器
docker compose up -d --wait

# 检查服务状态与近期日志
docker compose ps
docker compose logs --tail=100 backend frontend
```

`stop` 适用于日常停机。**不要将带数据卷删除选项的 `down` 命令作为停止方式**，否则可能删除数据库。分享日志前检查是否包含账号、令牌、客户信息或连接配置。

升级前先备份数据库及必要配置，阅读目标版本变更记录，在隔离环境验证后，再运行启动脚本重建镜像。Flyway 升级可能改变数据库结构；应用镜像回退不等于数据库可安全降级，回退需与对应备份和代码版本配套。

## 5. 数据库与 Flyway

后端启动时自动执行 `server/src/main/resources/db/migration` 下迁移，当前为 V1–V15。V14 是演示数据，V15 是支付 Outbox 迁移。V1–V15 已有迁移均应保持原样，后续修改使用新版本迁移，不得通过修改旧 SQL 绕过已有库的校验。

排查时在数据库管理会话中执行：

```sql
SELECT version, description, success
FROM flyway_schema_history
ORDER BY installed_rank;
```

核对目标应用版本所需的迁移是否完整、执行是否成功、校验是否一致。不要删除或手改 `flyway_schema_history`，不要为绕过错误随意执行 repair 或启用自动 baseline。非空库缺失迁移历史时应停止升级，先确认数据库来源及结构兼容性。

### 备份

先创建仅运维人员可访问的本地 `backups` 目录，确保下面目标文件不存在。备份包含业务信息与账号哈希，应加密保管、限制访问，且不要提交仓库。以下命令在 **Bash 或 PowerShell** 中执行，单引号让变量在容器内展开，密码不经过宿主机命令行插值：

```bash
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysqldump -uroot --single-transaction --routines --triggers --events --no-tablespaces --set-gtid-purged=OFF --databases "$MYSQL_DATABASE" --result-file=/tmp/openwater-backup.sql'
docker compose cp mysql:/tmp/openwater-backup.sql ./backups/openwater-backup.sql
```

每一步都应检查退出状态，前一步失败时不要继续复制或覆盖已有备份。用数据库完整导出保留 `flyway_schema_history`；不要只备份业务表。`--result-file` 在容器内生成文件，可避免 Windows PowerShell 重定向时改变 SQL 文件编码。这里的 `MYSQL_ROOT_PASSWORD` 与 `MYSQL_DATABASE` 来自 **MySQL 容器环境**，不需要在终端显示 `.env`。

该方式适用于默认部署中的事务表备份；备份期间避免迁移、DDL 或其他结构变更，并安排隔离恢复演练验证备份可用性。核对文件后，将它转存到受保护位置，再手动清理容器中的临时备份。源码发行包不包含数据库或 `.env`，两者均需独立保护。

### 恢复（人工操作）

恢复具有覆盖数据的风险，本文不提供一键覆盖命令。由具备数据库管理权限的人员执行以下步骤：

1. 确认备份来源、备份时的应用版本、MySQL 版本、数据库名及完整性；保留当前实例的独立备份。
2. 在隔离实例或维护窗口停下 `frontend` 和 `backend`，避免应用及后台任务在导入期间写库；优先使用全新隔离数据库验证恢复。
3. 使用 MySQL 客户端人工导入已核验的完整 SQL 备份，确认包含相匹配的 `flyway_schema_history`。不要把旧系统数据库直接作为新版数据库接入。
4. 使用与备份迁移历史相符的应用版本启动，检查 Flyway 校验、关键业务数据与权限。若计划升级，再按目标版本的新增迁移执行验证；不要删历史表强行重跑 V1–V15。
5. 验证通过后再开放入口。需要回退时，按事先确认的应用版本与数据库备份成套恢复。

## 6. 常见问题

| 现象 | 排查方式 |
|---|---|
| Docker 命令不可用或无法连接守护进程 | 确认 Docker 已安装且启动，再检查 `docker version` |
| Compose 不识别 `--wait` | 使用支持该选项的 Docker Compose v2，而非旧 `docker-compose` v1 |
| 前端端口被占用 | 修改根 `.env` 的 `WEB_PORT`，执行 `docker compose up -d --wait` |
| 首次等待超时 | 检查网络、镜像拉取、`docker compose ps` 与对应服务日志；不要以删除数据卷作为通用修复 |
| MySQL 拒绝认证 | 核对本地配置与已初始化数据卷的账号；修改 `.env` 不会更改数据库里已有密码 |
| Flyway validate 失败 | 核对应用版本、迁移原文件与备份来源；恢复正确文件或制定新的迁移，不要删历史表 |
| 非空库没有迁移历史 | 停止应用接管，人工确认来源和迁移方案，保持 `baseline-on-migrate=false` |
| 401 / 登录失效 | 核对账号、密码及 JWT 配置；轮换 JWT 密钥后需重新登录 |
| 403 / 按钮不可见 | 检查当前用户的角色与权限码，不要用关闭后端授权解决 |
| 同域健康正常，但业务接口失败 | 检查业务响应信封、权限、数据库迁移及模块开关，再执行默认冒烟检查 |

## 7. 宿主机开发与源码发行

`openwater-server/deploy/docker-compose.yml` 仅保留给宿主机开发使用，只运行 MySQL/Redis，并有宿主机端口映射。它与根目录四服务部署不同；默认演示不要再启动这套基础设施。详细手工启动方式见[开发指南](dev.md)。

生成源码发行包：

```bash
node scripts/release.mjs
```

产物为 `artifacts/openwater-source.tar.gz`，按白名单收录新版源码、根部署、用户文档、LICENSE、协作文件、脚本和 CI，排除旧系统、环境值、`node_modules`、`target` 与历史内部计划。发布前由维护者核对实际归档内容，并保留对应提交的构建、测试和冒烟结果。有关贡献、安全报告与未完成能力分别见[贡献指南](../CONTRIBUTING.md)、[安全策略](../SECURITY.md)和[路线图](../ROADMAP.md)。
