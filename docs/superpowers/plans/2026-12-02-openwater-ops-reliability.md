# OpenWater 部署与运维可靠性优化实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 为四服务 OpenWater 部署增加启动校验、运行边界、备份恢复和可验证的运维流程。

**Architecture:** 保持现有 Shell/PowerShell 启动入口和根 Compose。把配置校验抽为脚本入口内的纯规则，备份恢复通过 Compose 的 MySQL 服务执行；所有写操作都显式确认，业务验证继续使用现有只读冒烟。

**Tech Stack:** Bash、PowerShell、Node.js 24 内置测试、Docker Compose、MySQL 8、Redis 7、Spring Boot 3、Vue 3。

---

### Task 1: 启动配置校验

**Files:**
- Modify: `scripts/start.sh`
- Modify: `scripts/start.ps1`
- Test: `scripts/tests/start.test.mjs`
- Test: `scripts/tests/fixtures/`（仅测试临时目录，不提交凭据）

- [x] **Step 1: Write failing tests**：为两种启动入口增加空密码、JWT 小于 32 字符、端口为 0/65536、合法配置通过且不覆盖已有文件的断言。
- [x] **Step 2: Run tests to verify failure**：`node --test scripts/tests/start.test.mjs`，预期新增断言失败。
- [x] **Step 3: Implement minimal validation**：在生成或读取 `.env` 后、执行 Compose 前调用同一语义的校验；错误只输出变量名和规则，不输出值。
- [x] **Step 4: Run tests to verify pass**：`node --test scripts/tests/start.test.mjs`，4/4 通过。
- [x] **Step 5: Commit**：`e5d86d6 feat(ops): 增强启动配置校验`。

### Task 2: Compose 资源和重启边界

**Files:**
- Modify: `docker-compose.yml`
- Test: `scripts/tests/compose.test.mjs`
- Modify: `.github/workflows/ci.yml`（仅在测试入口需要时）

- [x] **Step 1: Write failing tests**：解析 `docker compose config` 输出，断言 backend/frontend 有日志轮转、资源边界，frontend 的 backend 依赖启用重启传播，且 MySQL/Redis 端口仍未暴露到宿主机。
- [x] **Step 2: Run tests to verify failure**：`node --test scripts/tests/compose.test.mjs`，预期资源和重启断言失败。
- [x] **Step 3: Implement minimal Compose changes**：为 backend/frontend 增加可通过 `${...}` 覆盖的 CPU/内存限制和 json-file 日志轮转；在 frontend 的 `depends_on.backend` 增加 `restart: true`，保留 `condition: service_healthy`。
- [x] **Step 4: Run tests to verify pass**：`docker compose config --quiet && node --test scripts/tests/compose.test.mjs`，1/1 通过。
- [x] **Step 5: Commit**：`4519539 feat(ops): 增加容器资源与重启边界`。

### Task 3: MySQL 备份和恢复入口

**Files:**
- Create: `scripts/backup.sh`
- Create: `scripts/backup.ps1`
- Create: `scripts/tests/backup.test.mjs`
- Modify: `.gitignore`

- [x] **Step 1: Write failing tests**：测试帮助信息、缺少输出路径失败、恢复缺少 `--confirm-restore` 失败、空备份文件失败、正常模式不打印密码。
- [x] **Step 2: Run tests to verify failure**：`node --test scripts/tests/backup.test.mjs`。
- [x] **Step 3: Implement backup mode**：调用 `docker compose ... exec -T mysql mysqldump`，输出到指定文件并设置安全权限；禁止输出命令行密码和文件内容。
- [x] **Step 4: Implement restore mode**：要求 `--restore FILE --confirm-restore`，先验证文件存在且非空，再通过 `mysql` 导入；默认拒绝恢复，不执行删除卷或停服务。
- [x] **Step 5: Run tests to verify pass**：`node --test scripts/tests/backup.test.mjs`，3/3 通过；隔离项目 `openwater-ops-gate` 已完成真实 dump、显式确认恢复及恢复后只读冒烟，全部通过。
- [x] **Step 6: Commit**：`4efa44b feat(ops): 增加数据库备份恢复入口`。

### Task 4: 运维文档和 CI 接线

**Files:**
- Modify: `docs/deploy.md`
- Modify: `README.md`
- Modify: `docs/dev.md`
- Modify: `.github/workflows/ci.yml`
- Modify: `scripts/tests/release.test.mjs`

- [x] **Step 1: Add documentation examples**：已补充启动校验、备份、恢复、升级前备份、恢复后只读冒烟、停止服务和常见故障。
- [x] **Step 2: Add release allowlist tests**：发行测试覆盖备份文件排除，40 项工具测试全部通过。
- [x] **Step 3: Run documentation/tool tests**：`node --test scripts/tests/*.test.mjs`，40/40 通过。
- [x] **Step 4: Run CI-equivalent checks**：Compose 校验、后端 clean verify、前端 npm ci/build/路由测试均退出 0。
- [x] **Step 5: Commit**：文档变更已包含在 `4efa44b`；规格和计划由 `cef28b4` 提交。

### Task 5: Gate 验收

**Files:**
- Modify: `docs/superpowers/plans/2026-12-02-openwater-ops-reliability.md`
- Modify: `CHANGELOG.md`

- [x] **Step 1: Run complete verification**：40 项工具测试、Compose 校验、后端 clean verify、前端 clean install/build/路由测试全部退出 0；本轮未重建隔离部署，历史隔离冒烟证据仍来自前一轮提交。
- [x] **Step 2: Verify safety**：旧目录改动未暂存，脚本测试确认不输出凭据，未修改 Flyway V1–V15。
- [x] **Step 3: Update Gate records**：已勾选计划并在 CHANGELOG 记录新增能力；真实备份恢复探针未执行，已明确记录。
- [x] **Step 4: Commit**：本 Gate 记录待与 CHANGELOG 一起提交。
