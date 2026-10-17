# OpenWater Phase ① 执行进度（subagent-driven）

执行模式：每任务 → 实现 subagent → spec 评审 subagent → 质量评审 subagent（三段式）。
分支：master 直改。每任务独立 commit，按路径定点 `git add`（工作区存在与本任务线无关的脏改动，严禁 `git add -A`）。
计划原文：`2026-10-17-openwater-phase1a-skeleton-framework.md`（Task 1~9）、`2026-10-17-openwater-phase1b-module-system.md`（Task 10~17）。

| Task | 内容 | 状态 | Commit |
|------|------|------|--------|
| 1 | 骨架 + 根 POM | ✅ 完成（spec✅ / quality✅ Ready） | `91bc453` |
| 2 | openwater-common 内核 port（Result/PageResult/BusinessException/枚举/Jackson雪花ID字符串 等） | ⏳ 未开始 | — |
| 3 | starter-web（web 骨架配置） | ⏳ 未开始 | — |
| 4 | starter-security（SS6+JWT） | ⏳ 未开始 | — |
| 5 | starter-cache | ⏳ 未开始 | — |
| 6 | starter-data | ⏳ 未开始 | — |
| 7 | starter-mq / starter-job | ⏳ 未开始 | — |
| 8 | server 启动模块（env 必填 yml + spring-boot-maven-plugin 带版本——plan 已修正） | ⏳ 未开始 | — |
| 9 | docker-compose 极简化（MySQL+Redis）+ 冒烟 health UP（MYSQL_ROOT_PASSWORD 必填） | ⏳ 未开始 | — |
| 10~17 | module-system（Flyway V1/V2、实体、Mapper、登录+auth、@ss.hasPermi+CRUD、收口矩阵） | ⏳ 未开始 | — |

## 评审收尾修正记录（Task 1 follow-up）

- plan 文件：Task 8 `spring-boot-maven-plugin` 补 `<version>${spring-boot.version}</version>`（BOM import 不携带 pluginManagement，无版本会解析失败或漂移到最新 4.x 与 SB3 错配）。
- 根 POM：`java.version` 死属性 → `maven.compiler.release`；补 `hutool-json` BOM 条目；xxl-job provided 加注释（Phase ④ 启用时改 compile）。
- `.gitignore`：补 `Thumbs.db`、`.flattened-pom.xml`。
- 后续任务须保留：7 个 framework 模块 pom 的 `<relativePath>../../pom.xml</relativePath>`；根 POM description 的 `&amp;` 转义。
- 待后续阶段吸收：插件版本钉死（pluginManagement，可与 Phase ④/开源化批处理合并）、目录名↔artifactId 映射写入根 README、依赖方向 enforcer 校验、POM 开源元数据（licenses/developers/scm）随开源卫生文件批次一起补。
