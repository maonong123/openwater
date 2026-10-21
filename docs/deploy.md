# 部署指南（OpenWater）

面向单机/小规模部署的开源交付形态：一个 Spring Boot 单体（8080）+ MySQL 8 + Redis 7 + 静态前端。

## 环境要求

| 组件 | 版本 | 说明 |
|---|---|---|
| JDK | 17+ | 后端编译与运行（Temurin 均可） |
| MySQL | 8.0 | 建库 `openwater`；Flyway 自动执行 V1~V14 |
| Redis | 7.x | 驾驶舱短缓存（120s）与登录态辅助；不可用时缓存自动降级直查 |
| Node.js | 20+ | 仅前端构建需要 |
| Maven | 3.8+ | 后端打包 |

## 一、启动基础设施（docker compose）

编排文件：`openwater-server/deploy/docker-compose.yml`（MySQL 8.0 绑定 `127.0.0.1:3306`；Redis 7 绑定 `127.0.0.1:${REDIS_PORT:-6379}:6379`）。

```bash
cd openwater-server/deploy
docker compose up -d
```

### deploy/.env 四键说明（本文件不入库，凭据一律占位）

| 键 | 用途 | 示例（占位，禁真实值） |
|---|---|---|
| `MYSQL_USER` | 业务账号（compose 注入 MySQL 初始化） | `water_app` |
| `MYSQL_PASSWORD` | 业务账号密码 | `<随机 32 hex，现场生成>` |
| `MYSQL_ROOT_PASSWORD` | MySQL root 密码（仅容器健康检查用） | `<随机 32 hex，现场生成>` |
| `REDIS_PORT` | Redis 宿主机端口（6379 被占时改绑） | `6379`（本机冲突环境示例：`16379`） |

> 凭据生成建议：`openssl rand -hex 32`；`.env` 已被 `openwater-server/.gitignore` 覆盖，严禁提交或截图外发。

## 二、建库与账号授权

容器首启已由 MySQL 镜像按 `MYSQL_DATABASE=openwater` 建库。若使用外部实例，请手工建库并授权 `MYSQL_USER`：

```sql
CREATE DATABASE IF NOT EXISTS openwater DEFAULT CHARSET utf8mb4;
```

## 三、后端打包与启动

```bash
cd openwater-server
mvn -pl server -am package -DskipTests
java -jar server/target/openwater-server-0.1.0-SNAPSHOT.jar
```

### 启动环境变量注入表

| 环境变量 | 必填 | 默认 | 说明 |
|---|---|---|---|
| `MYSQL_HOST` | 是 | — | MySQL 地址（如 `127.0.0.1`） |
| `MYSQL_PORT` | 否 | `3306` | MySQL 端口 |
| `MYSQL_DB` | 否 | `openwater` | 库名 |
| `MYSQL_USER` | 是 | — | 业务账号（与 deploy/.env 一致） |
| `MYSQL_PASSWORD` | 是 | — | 业务账号密码 |
| `REDIS_HOST` | 否 | `localhost` | Redis 地址 |
| `REDIS_PORT` | 否 | `6379` | Redis 端口（本地冲突环境与 deploy/.env 对齐，如 `16379`） |
| `REDIS_PASSWORD` | 否 | 空 | Redis 密码（无认证留空） |
| `WATER_JWT_SECRET` | 是 | — | JWT 签名密钥，**必须 ≥32 字符**；现场随机生成（如 64 位 hex），严禁入库/入日志 |
| `OPENWATER_MODULES_OPS_ENABLED` | 否 | `true` | 运营域（报警/工单/巡检/公告）开关 |
| `OPENWATER_MODULES_REPORT_ENABLED` | 否 | `true` | 报表域（月报/驾驶舱）开关 |
| `SPRINGDOC_ENABLED` / `KNIFE4J_ENABLE` | 否 | `false` | API 文档暴露开关（默认全关） |

pwsh 注入示例（值现场生成，勿提交）：

```powershell
$env:MYSQL_HOST='127.0.0.1'; $env:MYSQL_DB='openwater'
$env:MYSQL_USER='<deploy/.env 的 MYSQL_USER>'; $env:MYSQL_PASSWORD='<同上，不回显>'
$env:REDIS_PORT='<deploy/.env 的 REDIS_PORT>'
$env:WATER_JWT_SECRET='<openssl rand -hex 32 现场生成>'
java -jar server/target/openwater-server-0.1.0-SNAPSHOT.jar
```

## 四、Flyway 说明

- 应用启动自动执行 `db/migration/V1~V14`：系统域建库与种子 → 业务六域 DDL+菜单种子 → **V14 演示种子（11 表 142 行，800 段显式 id + uk 防重）**。
- Flyway 启动即 validate：已应用脚本与 classpath 校验和比对，**V1~V13 已应用迁移文件冻结，禁止手工修改**（改动会导致 validate 失败）。
- 排查命令（连库后执行）：`SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;` —— 正常应有 14 行且 `success=1`。

## 五、前端构建与 Nginx 反代

```bash
cd openwater-web
npm ci        # 或 npm install
npm run build # 产物 dist/
```

Nginx 示例（`/api` 反代后端 8080，其余走前端路由 history 模式）：

```nginx
server {
    listen 80;
    root /opt/openwater-web/dist;
    location /api {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
    }
    location / {
        try_files $uri $uri/ /index.html;
    }
}
```

开发态无需 Nginx：`npm run dev`（5173）已内置 `/api → 127.0.0.1:8080` 代理。

## 六、账号与首次登录

| 账号 | 密码 | 角色 | 用途 |
|---|---|---|---|
| admin | admin123 | 超级管理员 | 全量功能 |
| operator | 123456 | 业务操作员 | 受限演示（无删除/支付写端权限，用于 403 遮罩演示） |

> 首次部署后请立即在「用户管理」修改默认密码，并轮换 `WATER_JWT_SECRET`。

## 七、按需启停验证

杀掉 java 进程 → 以 `OPENWATER_MODULES_REPORT_ENABLED=false` 重启 → `/api/report/*` 不可达（404/错误信封）而 `/api/ops/alarm/page` 存活 → 杀进程 → 还原默认重启 → 两域恢复 200。

## 常见问题

| 现象 | 原因与处置 |
|---|---|
| 启动报 Flyway validate 失败 | 已应用迁移文件被改动：恢复文件原样，或清理 `flyway_schema_history` 后重建库 |
| 3306 端口冲突 | MySQL 宿主映射固定 `3306`（compose 内 `127.0.0.1:3306:3306`）；如本机已有 MySQL，请先停用或自行改 compose 映射 |
| 6379 端口冲突 | 在 `deploy/.env` 设 `REDIS_PORT`（如 `16379`）并同步启动环境变量 `REDIS_PORT` |
| 驾驶舱数据为 0 | 首次启动后 V14 演示种子已落库；若手动清库重建，需等 Flyway 全量重放完成 |
| 登录 401 | `WATER_JWT_SECRET` 与签发时不一致（重启换密钥会导致旧 token 全失效，属预期） |
| 8080 被占用 | 释放端口，或以 `--server.port=8081` 改配并同步前端代理目标 |
