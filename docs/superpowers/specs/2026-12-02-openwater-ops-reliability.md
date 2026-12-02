# OpenWater 部署与运维可靠性优化规格

## 目标

在不改变四服务架构、业务接口和 Flyway V1–V15 的前提下，提升配置校验、容器运行、备份恢复和故障诊断能力。

## 范围

- 启动入口在执行 Compose 前校验依赖、必需变量、JWT 密钥长度和端口格式。
- Compose 增加可控的重启传播、资源边界和日志轮转配置，同时保留 Docker DNS 动态代理。
- 新增显式确认的 MySQL 备份与恢复工具；默认不覆盖、不删除、不读取 Git 外的凭据文件。
- 更新部署文档，覆盖首次启动、升级、备份、恢复、停机和常见故障。
- 为新增脚本和配置增加测试，并复用现有只读业务冒烟验证恢复后的数据。

## 非目标

- 不修改 `water-supply-platform/`、`water-web/`。
- 不修改 Flyway V1–V15，不新增数据库迁移。
- 不引入真实支付、短信、硬件或多租户能力。
- 不自动删除数据、不自动执行恢复、不打印密钥或备份内容。

## 设计

### 启动校验

`start.sh` 与 `start.ps1` 使用同一组规则：Docker/Compose 可用；配置文件存在时只读取变量名和值的元数据，不回显值；`MYSQL_USER`、`MYSQL_PASSWORD`、`MYSQL_ROOT_PASSWORD`、`WATER_JWT_SECRET` 非空；JWT 密钥至少 32 字符；WEB_PORT 为 1–65535；WEB_BIND_ADDRESS 为合法非空地址。校验失败在 Compose 启动前退出非零。

### Compose 运行边界

后端和前端保留现有健康依赖及 Nginx DNS 动态上游。前端依赖后端启用 Compose 重启传播。backend/frontend 增加 CPU、内存和日志轮转限制，数值通过 Compose 默认值可覆盖，不改变应用端口和卷结构。

### 备份与恢复

新增 `scripts/backup.sh`、`scripts/backup.ps1` 和对应 Node 测试。备份默认输出到调用方指定路径；恢复必须同时提供 `--confirm-restore`，且目标文件存在、非空、扩展名受支持时才执行。脚本通过 Compose 服务执行 `mysqldump`/`mysql`，不读取或打印密码，失败返回非零。文档明确恢复前停止应用写入、备份现有库、恢复后启动并运行只读冒烟。

### 验收

- 工具测试全绿，包含拒绝弱配置、拒绝无确认恢复、幂等初始化和不泄密断言。
- `docker compose config --quiet` 通过。
- 现有后端 298 项测试、前端构建和路由测试不回归。
- 备份/恢复环境中，恢复后的只读业务冒烟通过。
- 文档命令与脚本实际参数一致。
