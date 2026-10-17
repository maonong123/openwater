# OpenWater Phase ① 执行进度（subagent-driven）

执行模式：每任务 → 实现 subagent → spec 评审 subagent → 质量评审 subagent（三段式）。
分支：master 直改。每任务独立 commit，按路径定点 `git add`（工作区存在与本任务线无关的脏改动，严禁 `git add -A`）。
计划原文：`2026-10-17-openwater-phase1a-skeleton-framework.md`（Task 1~9）、`2026-10-17-openwater-phase1b-module-system.md`（Task 10~17）。

| Task | 内容 | 状态 | Commit |
|------|------|------|--------|
| 1 | 骨架 + 根 POM | ✅ 完成（spec✅ / quality✅ Ready） | `91bc453` |
| 2 | openwater-common 内核 port（Result/PageResult/BusinessException/枚举/Jackson雪花ID字符串 等） | ✅ 完成（spec✅ / quality✅ 复审 Approved） | `e4edfd5` + `0f84fa6` |
| 3 | starter-web（web 骨架配置） | ⏳ 未开始 | — |
| 4 | starter-security（SS6+JWT） | ⏳ 未开始 | — |
| 5 | starter-cache | ⏳ 未开始 | — |
| 6 | starter-data | ⏳ 未开始 | — |
| 7 | starter-mq / starter-job | ⏳ 未开始 | — |
| 8 | server 启动模块（env 必填 yml + spring-boot-maven-plugin 带版本——plan 已修正） | ⏳ 未开始 | — |
| 9 | docker-compose 极简化（MySQL+Redis）+ 冒烟 health UP（MYSQL_ROOT_PASSWORD 必填） | ⏳ 未开始 | — |
| 10~17 | module-system（Flyway V1/V2、实体、Mapper、登录+auth、@ss.hasPermi+CRUD、收口矩阵） | ⏳ 未开始 | — |

## Task 2 决策留痕（后续任务遵守）

- BaseEntity 最终 5 字段 = 1b DDL 基准列（id/create_time/update_time/deleted/version）；旧审计字段 createBy/updateBy 已删除并在 javadoc 留痕。
- hutool-core 为计划规定依赖但当前零引用——待首个实际使用者出现再决定去留。
- ResultCode 的 1001/1002/1003 旧业务码保留为固定词汇表（避免破坏 1b 引用面）。
- Redis key 字面量保留 `water:` 前缀（运行时语义不变），Phase 2 前统一做 `openwater:` 重命名决策。
- 评审确认：ResultJson 静态 ObjectMapper 只读线程安全；与 Task 3 的 JacksonConfig Long→String 无冲突冗余。

## 评审收尾修正记录（Task 1 follow-up）

- plan 文件：Task 8 `spring-boot-maven-plugin` 补 `<version>${spring-boot.version}</version>`（BOM import 不携带 pluginManagement，无版本会解析失败或漂移到最新 4.x 与 SB3 错配）。
- 根 POM：`java.version` 死属性 → `maven.compiler.release`；补 `hutool-json` BOM 条目；xxl-job provided 加注释（Phase ④ 启用时改 compile）。
- `.gitignore`：补 `Thumbs.db`、`.flattened-pom.xml`。
- 后续任务须保留：7 个 framework 模块 pom 的 `<relativePath>../../pom.xml</relativePath>`；根 POM description 的 `&amp;` 转义。
- 待后续阶段吸收：插件版本钉死（pluginManagement，可与 Phase ④/开源化批处理合并）、目录名↔artifactId 映射写入根 README、依赖方向 enforcer 校验、POM 开源元数据（licenses/developers/scm）随开源卫生文件批次一起补。
