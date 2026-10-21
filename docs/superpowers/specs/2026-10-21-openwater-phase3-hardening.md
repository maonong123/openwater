# OpenWater Phase ③：hardening+债务清偿+发布工程 spec（2026-10-21）

## 1. 范围与授权

- **方案 A（已批）**：四批全做——B1 后端 hardening / B2 前端补齐 / B3 资金链 outbox / B4 发布工程；一 spec 一 plan 连续执行；终点 **tag v0.2.0**（pom 保持 0.2.0-SNAPSHOT 不改）。
- **后端改动边界**：允许 hardening 小改（util/校验/配置/开关形态/单测/outbox）；**零新业务端点**（自助改密、360 抽屉跨域段继续备案延后 Phase ④）。
- **迁移**：V1~V14 冻结；B3 落 **V15__payment_outbox.sql**（唯一新迁移）。
- 旧仓 water-supply-platform/ 与 water-web/ 只读零触碰；openwater-web src 允许改（B2）。

## 2. B1 后端 hardening（逐项定稿）

| # | 项 | 现状（备案出处） | 改法定稿 |
|---|---|---|---|
| B1-1 | SecurityContext 取值抽 util | principal=Long userId / credentials=username 取值逻辑三处复制（asset apply/meter operator、ops currentOperator）；credentials 可为 "null" 字符串边缘 | 新建 `starter-web` `org.openwater.web.context.CurrentUser`（静态 util）：`userId()`（Long|null）、`usernameOr(default)`（blank/"null" 字面量→default）；三处消费点收敛+全测试回归；ops currentOperator 改调 util |
| B1-2 | oper_log record() 降级 | OperLogAspect 内 mapper.insert 异常会上抛污染主流程（I-2 备案） | insert 包 try-catch：失败 log.warn + 静默（best-effort 口径成文）；aspect 单测 2 例（成功写/异常吞） |
| B1-3 | 单测缺口四件 | workorder trend/refund 抢占失败（claimed==0）回查双路径/DOI 第二路径 rows==0/Dashboard cached 真降级（Redis 读写失败→直查 DB） | 四个单测补齐（mock 形态，先例 a714508/c2ba426 纪律） |
| B1-4 | Notice title 校验 | NoticeService.save 未校验 title | @NotBlank 语义：service 内 hasText 校验→400「公告标题不能为空」（对齐登录空白守卫口径）+单测 1 |
| B1-5 | job 调度周期可配 | 三 job @Scheduled fixedDelay 硬编码 | 改 @Value 配置注入（application.yml 默认值=现值，键 `openwater.jobs.*`） |
| B1-6 | 模块关停形态 | 关停模块端点产 HTTP 500 信封（D-O8 备案） | 改 404 NOT_FOUND（ResultCode 无 DATA_NOT_FOUND，用 NOT_FOUND 枚举；守卫过滤器/拦截器实码取证后最小改）+开关测试更新 |
| B1-7 | Mapper javadoc sweep | CustomerApplyMapper 等备案注释散漏（uk 提示/idx 前缀/id 策略语义） | 一次性 sweep：各 Mapper 接口 javadoc 补齐迁移规约段 |

回归锚：verify 249 → 完成后 ≥255（新增 6+ 测）。

## 3. B2 前端补齐（纯前端，后端零改动）

| # | 项 | 定稿 |
|---|---|---|
| B2-1 | **系统管理四子页** | /system/role /menu /dept /dict 四页全新建（views/system/{role,menu,dept,dict}/index.vue）+router 四行+api/role.ts/menu.ts/dict.ts 三新件（dept.ts 已有）；后端端点取证：RoleAdminController/MenuAdminController/DictAdminController/DeptAdminController 实码（tree/CRUD/权限码 V2 3211~36xx 段）；菜单树同步在 MainLayout 动态渲染自然出现（V2 种子已有四菜单项）。页面形态对齐 user 页既有款（el-table+搜索+弹窗表单+v-perms） |
| B2-2 | 表务台账页 | /asset/meter/changes 路由换装独立组件 views/meterinfo/changes.vue（读 GET /asset/meter/changes 台账数据，列表+筛选）+meterinfo 页入口「台账」按钮；router path 不变（V5 4530 冻结） |
| B2-3 | log 筛选文本框 | log 页补 module/username 两个文本筛选（systemLog.ts 参数已同名） |
| B2-4 | 用户管理入口补齐 | user 页补编辑（PUT update）+删除（DELETE /{id}）+启停（PUT status 字段）入口（后端端点实有取证；v-perms 对齐 V2 码） |
| B2-5 | price 停用档再启用 | **甄别点**：PriceTierController.save 实码 DTO 若含 status 字段→编辑弹窗加启用/停用开关（纯前端）；不含→延后 Phase ④（成文备案） |
| B2-6 | 风格批 | meter 页 readTime 列 fmtTime+companyCode 空串 omit；customer applyTotal Number() 兜底；exportMonthlyReport 收敛 downloadGet；paidCount 口径备案行；RecentPayment 局部接口保留（后端 DTO 未定型不上移）；login 页品牌行+VITE_APP_TITLE 残留清理 |

## 4. B3 资金链 outbox（唯一后端新件）

- **问题**：PaymentServiceImpl L112——远端（第三方渠道）核销成功后，本地事务提交失败 → 远端已扣款/本地无支付记录（资金分叉）。
- **方案（本地 outbox+补偿 job）**：
  - **V15__payment_outbox.sql**：`t_payment_outbox`（id BIGINT PK、event_type VARCHAR(32)、business_no VARCHAR(64) uk（payment_no+event_type）、payload TEXT、status TINYINT（0 PENDING/1 CONFIRMED/2 COMPENSATING）、retry_count INT、next_retry_time DATETIME、last_error VARCHAR(512)、基列五件套；idx_pob_status+idx_pob_next_retry）
  - 流程：调远端**前**同事务写 outbox(PENDING) → 远端核销成功 → 本地落账 → CONFIRMED；远端成功但本地落账失败 → PENDING 残留 → **OutboxScanJob**（@Scheduled 可配）扫 PENDING+超 next_retry_time → 重放落账 → 成功 CONFIRMED / 失败 retry_count+1+next_retry_time 退避（×2^n 上限 30min）
  - 单测：双路径（落账成功 CONFIRMED/落账失败重试退避）+job 扫描 3 例；uk_business_no 防重放
- **红线**：不动 payment 现有四端点契约；单测全 Mockito；V15 唯一 DDL 源。

## 5. B4 发布工程

- baseline-on-migrate：读 application.yml 现值重判（dump-恢复语义=老库接管场景；本仓建库即 V1 起步→关闭合理；定为 `false` 显式+注释）。
- runbook：docs/deploy.md 补「启动验证」段（HTTP 探针口径：login 探针+8080 LISTEN，替代日志轮询——Tomcat started 行 stdout 缓冲不可靠，Step5/6 Gate 备案）。
- README 补「一键起链路」段（docker compose up + .env 模板 + jar 启动命令三行）。
- release note：docs/RELEASE-NOTES.md（v0.1.0→v0.2.0 段：Phase ② 全功能+Phase ③ 清单）。
- git remote+push：**需用户提供 remote URL**；未提供→仅本地 tag v0.2.0+备案（push 命令写进 runbook 供后续）。

## 6. 红线

R-P3-1 V1~V14 冻结，V15 唯一新迁移；R-P3-2 后端零新业务端点（outbox 内部+job 不算）；R-P3-3 verify 回归锚递增全绿；R-P3-4 前端 build 零错+URL 唯一事实源（api 层）；R-P3-5 定点 add（禁根级 -A/.）；R-P3-6 旧仓零触碰；R-P3-7 中文保真+站点标题 OpenWater；R-P3-8 凭据零打印；R-P3-9 资金链断言：outbox 幂等（uk_business_no）+补偿重放不重复落账（幂等键复验）。

## 7. 测试与 Gate

- 模块单测全 Mockito 不接真库；outbox job 测试 mock mapper+clock。
- Gate：①`mvn clean verify` 全绿（新基线计数）②前端 build 零错③jar 启动+Flyway 恰 15 行 success=1（V15 首次 apply）④冒烟：四管理页 GET 200+台账页数据+operator 403 矩阵复查+outbox 补偿路径 DB 级验证（手工 UPDATE 一行 PENDING→触发 job→CONFIRMED）⑤启停验证一轮⑥回收+PROGRESS Step 段+plan 全勾+tag v0.2.0。

## 8. plan 编排预估

T1=B1-1/2（util+降级+aspect 测）/T2=B1-3~7（四单测+校验+配置+404+sweep）/T3=B2-1 四子页/T4=B2-2~4（台账页+log 筛选+用户入口）/T5=B2-5/6 甄别+风格批/T6=B3 outbox（V15+job+单测）/T7=B4 发布工程/T8=Gate+v0.2.0。三段式（实现→spec 评审→quality 评审）逐任务；分段写 plan（write 头部+T1~T3，edit 追加）。
