# OpenWater Phase ② 分解与执行授权（设计确认稿）

- 日期：2026-10-17
- 状态：已获用户确认（分解粒度=逐步骤；执行授权=连续执行、三类分歧例外请示）
- 上游真相：`specs/2026-10-17-openwater-open-source-design.md`（项目级设计，已逐节确认）+ `plans/2026-10-17-openwater-phase1-PROGRESS.md`（三层债务回收清单）

## 1. 分解粒度（用户已确认）

Phase ②（迁移步骤 2~7）**逐步骤**规划执行：每个步骤独立 spec + plan + 三段式 subagent 执行 + 独立收口 gate（`mvn verify` 全绿 + 应用可启动 + 种子数据冒烟一条业务链，设计 §9）。

## 2. 步骤序列与关键点

| 步骤 | 内容 | 关键点 / gate 增补 |
|---|---|---|
| Step 0 | Phase ① 债务清理（小步） | V3__adjust_system（idx_sys_user_dept、menu 列注释）；HTTP 状态/body 分型统一（401/403/429/405 JSON 出口，starter-web/security 局部重开）；排 UserDetailsServiceAutoConfiguration 横幅；update_time 强制覆填裁定与落地；PROGRESS 债务逐条"修/转Roadmap"清账 |
| Step 1 | module-asset（客户+水表+表务） | 旧 DDL/实体溯源（water-common、water-supply-platform/sql；data-center 砍除甄别）；业务 V 迁移系列；本模块菜单/权限码增量种子；端点+@OperLog+hasPermi；冒烟链：建客户→建表→台账 |
| Step 2 | module-metering（水价+抄表） | 抄表幂等唯一索引红线带入 |
| Step 3 | module-billing（账单+阶梯+催缴） | 旧单测带入；账单生成/违约金 SQL 保真 |
| Step 4 | module-payment（收费/退款/IC卡/对账） | **资金链红线四断言必测**：核销原子/回调幂等+重放/退款核销回滚/IC 卡流水余额一致性 |
| Step 5 | module-ops + module-report | 新写为主；按需启停能力验证 |
| Step 6 | openwater-web + 种子打磨 + 文档集 + 开源文件 + v0.1.0 | 前端切换/动态菜单/v-hasPermi；~200 演示种子；README/LICENSE/CI；仓库清理清单 |

## 3. 执行授权（用户已确认）

- 确认分解即连续开工；每步 spec→plan 留痕后按 Phase ① 评审裁定规则自主推进。
- **仅三类分歧请示**：① 资金链语义/口径；② 砍除范围扩大（设计 §2.5 之外新增砍）；③ starter/framework 级结构性改动（局部 bugfix 除外）。
- 每步完成：PROGRESS 追加决策留痕 + gate 记录，commit 链独立可审计。

## 4. Step 0 范围基线（供 plan 细化）

- **V3__adjust_system.sql**（不改 V1/V2）：`ALTER TABLE t_sys_user ADD INDEX idx_sys_user_dept(dept_id)`；menu visible/status 列注释成文。
- **HTTP 分型统一**：无 token→401 JSON（AuthenticationEntryPoint）；无权限→403 JSON（AccessDeniedHandler）；TOO_MANY_REQUESTS→HTTP 429；METHOD_NOT_ALLOWED→HTTP 405；全部 JSON body。
- **update_time 语义**：MyMetaObjectHandler update 强制覆填（strictFill 仅填 null 的正统语义在 load-entity 工作流下令 DDL ON UPDATE 不触发——Task 17 实证缺陷）。
- **module-system 小修**：login M-1(username null 统一文案)/M-2(parseInt 容错)/M-5(测试盲区补 case)；dict update 空串口径；ROLE_ 前缀常量化；SysUserMapper/SysMenuMapper 契约 javadoc；TreeBuilder 单测补面。
- **server yml**：排 `UserDetailsServiceAutoConfiguration`。
- **债务清账记录**：phase1 三层清单逐条"修/延(Roadmap/后续步骤)"成文，禁止悬空。
