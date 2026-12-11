# Release Notes（OpenWater）

## v0.4.0（开源发行交付 · tag 2026-12-11 · verify 后端 335 全绿 + 前端 build/Vitest 30 全绿 + compose 四服务冒烟 14 项全通过）

开源发行主线收官：以 `openwater-server` + `openwater-web` 作为默认新版应用，新增四服务 Compose 部署、启动校验、备份恢复与运维脚本，并完成安全加固、性能优化、前端稳定性与文档纠正四类交付。

- **开源发行交付**：根目录四服务 Compose（MySQL/Redis/后端/前端，默认仅发布本机 `8088`，Nginx 同域代理 API）；PowerShell/Bash 启动入口首次生成随机库密码与 JWT 密钥、保留已有 `.env`，启动前拒绝缺凭据/弱 JWT/非法端口；MySQL 备份/恢复脚本（恢复须显式确认、拒绝覆盖、成功非空才发布、失败清理临时产物）；容器资源边界 + 日志轮转 + 后端重启传播；Node 22+ 冒烟与白名单发行归档脚本；冒烟补 IC 卡开卡/充值/消费/挂失链路；前端引入 Vitest 接入 CI 并修复空数组权限约束错误放行缺陷；明确源码发行排除旧系统/环境值/依赖/构建产物/历史内部计划。
- **安全加固**：旧系统移除内置弱口令兜底、强制环境注入密钥，缺失或命中泄露黑名单即启动失败；资金链路（账单/支付/数据中心）补齐状态机校验与并发防护，重复回调、并发扣减、越状态流转被拒绝。
- **性能与交付优化**：四个导出接口统一上限 50,000 行防大库导出撑爆堆；账单批量生成预加载阶梯水价按公司编码一次加载批量复用；后端逐条查询下推为批量 SQL 消除列表/详情冗余往返；Dashboard 统计接口加 2 分钟 Redis 短缓存；前端 Nginx 启用 gzip + 带 hash 静态资源一年不可变缓存 + `index.html` 不缓存；前端 Docker 构建启用 BuildKit 依赖缓存挂载。
- **前端稳定性**：列表请求加竞态防护（快速翻页/切筛选不再旧响应覆盖新结果）；路由切换补加载态。
- **文档纠正**：迁移链统一记为 V1–V15；明确"后端动态菜单 + 前端静态路由注册"实际机制；分离默认四服务部署与旧基础设施编排；移除删迁移历史规避 Flyway 校验的错误建议，补完整备份与人工恢复注意事项。
- **测试**：verify 后端 **335 全绿**（0 失败 0 错误）；前端 build（vue-tsc + vite）通过、Vitest **30 全通过**；compose 四服务冒烟 **14 项全通过**（health/双登录/匿名 401/operator 403/七个业务域只读）。**tag 后补记**：发行工具回归 `scripts/tests/*.test.mjs` **79 全通过**（Shell/PowerShell 启动校验、backup Bash/PS5.1/PS7、smoke CLI fail-closed、compose/nginx/docker-build/release 静态契约），对 v0.4.0 代码成立。

## v0.3.1（D-A2 第二波 · 360 抽屉补段 · 2026-10-22 · 无 tag 备案）

360 抽屉跨域段全量交付：SPI 解耦方案 A（接口在 module-asset、实现在 server 启动器回装），bills/payments/icCards/icTrans 四段补齐；零迁移零新端点（V1~V15 冻结）。**备案**：纯增量零 schema 变更，按 D-A2 Gate 决策不打 tag，版本历程由本段与 PROGRESS 段承载（tag 留 v0.4.0）。

- **SPI 解耦落地**：module-asset 定义只读接口 `CustomerCrossDomainReader`（四键 LinkedHashMap 契约：bills/payments/icCards/icTrans，各 LIMIT 10，空数据=空列表不缺键，返回 null 防御）；server 新增 `crossdomain` 包实现（注入 billing/payment 四 mapper），`scanBasePackages` 补 `org.openwater.server` 根（装配面收口，启动回环 1 次修复实录）；三业务 pom dependency 面零改动（依赖方向红线守住）。
- **四段口径**：bills=eq customerNo 按 billMonth 倒序；payments=按 createTime 倒序（PaymentController 实码同款）；icCards=按 createTime 倒序；icTrans 两步查（无 customerNo 列——先查该客户全部卡，icCards 段一次查询两用，再 in(cardNo) 按 createTime 倒序，无卡短路不发起 in 查询）。
- **前端四 tab**：360 抽屉补「账单记录/支付记录/IC卡档案/交易流水」（词源实码 V9 4710/V11 4810/4820/流水语境，修正 HANDOVER 的 V8/V10/V14 记述）；列按实体真值、枚举文案复用 billing/payment/iccard 三页口径；四 tab 不挂 v-perms（removeChild 实现有破坏 tabs 结构风险，数据面 asset:customer:profile 已门）。
- **测试**：verify **294 全绿**（289→294；asset +1 SPI null 防御测、server 0→4 测试基建首挂。**勘误 2026-10-23**：原记 302 系求和笔误）；冒烟五项实证（profile 九键全在/四段有数据且键面与实体逐字对齐/空数据客户零异常/operator 403/种子链闭合 205.0→86.5）。
- **发布**：merge 远端 README PR !1；本双轨文档收口。

## v0.3.0（Phase ④ 收官 · tag 2026-10-22 · 36daf91）

端点扩展 + hardening 收尾：四处新端点（打破「零新端点」唯一一批）+ outbox 增强，全批零迁移（无 V16，V1~V15 冻结）。

- **P4-A1 自助改密**：新增 `PUT /api/system/auth/password`——旧密码 bcrypt 校验错 400「旧密码不正确」、新密码最短 6 位；任何认证用户可改自身（不挂权限码）；前端 MainLayout 恢复改密入口 + profile 页文案恢复自助口径。
- **P4-A2 价档读扩展**：`GET /metering/price-tier/list` 扩可选 `status` 参数（null/缺省=仅启用兼容现行为；0/1 按值过滤）——停用价档 UI 可见、再启用走既有编辑弹窗，B2-5 读路径盲区收口。
- **P4-A3 表务台账分页**：`/asset/meter/changes` 由硬编码 `LIMIT 20` 改为 `current/size` 分页（默认 1/20，size clamp 1..100），返回改 `PageResult<MeterChange>`（R-P4-2 唯一授权例外，唯一消费方前端已同步）；前端真分页（el-pagination）。
- **P4-A4 角色授权回显**：新增 `GET /api/system/role/{id}/menus` → `Result<List<Long>>`（与写端同码 system:role:update）；role 页授权弹窗打开时 setCheckedKeys 回显勾选。
- **P4-B1 360 抽屉跨域段第一波**：客户 profile 扩 `meterReads` 只读段（LIMIT 10，readTime 倒序）；前端 360 抽屉恢复「抄表记录」tab。**备案**：bills 段受阻于 billing→asset 反向依赖（Maven reactor 环实录），留 D-A2 第二波；payments/icCards/icTrans 留后续。
- **P4-B2 outbox 增强**：payload 显式携 paymentNo + 重放成功后核验支付单状态（pay_status≠2 仅告警不越权改状态机）；退避终态 retry≥10→COMPENSATING 驻留 + last_error 前缀 `MAX_RETRY:`；confirm 双键化（event_type+business_no 对齐 markFailed，守卫 in(0,2) 不动）。
- **P4-B3 sweep**：InspectionController.trend 单测补齐（T2 遗留）；getPrincipal 收敛五处（AuthController×4/UserAdminController/PermissionService；DashboardController currentUserId 匿名→null 语义不等价保留备案）；陈旧注释两处；README 打包步一行；RELEASE-NOTES 索引名实名化。
- **测试**：verify **289 全绿**（273→289，新增 16）；冒烟七项（改密闭环/价档停用档/分页/回显/meterReads/outbox 终态 DB 级/权限面）达成。
- **发布**：tag v0.3.0；Gitee issue 六件备案（P4-A2~B3 逐条）。

## v0.1.0（Phase ② 收官 · tag 2026-10-21 · a0b12c8）

首个开源交付版本：旧系统（water-supply-platform）平移重构为模块化单体 + 独立前端，功能全覆盖。

- **模块化单体（后端）**：Maven 多模块 15 件——framework 基建 7（openwater-common + web/security/data/cache/job/mq 六 starter）+ 业务模块 7（system/asset/metering/billing/payment/ops/report）+ server 启动器；覆盖客户档案/表务台账/阶梯水价/抄表/账单核销/支付与退款/IC 卡/对账/报警中心/工单巡检/统计报表/驾驶舱 12 能力域。
- **openwater-web 前端**：Vue3 + TypeScript + Element Plus + Vite；动态菜单（/auth/routes）+ v-perms 按钮权限；URL 唯一事实源=前端 api 层。
- **V1~V14 全量迁移 + 演示种子**：V1~V13 系统域建库与种子 → 业务六域 DDL+菜单种子；V14 演示种子=2026-07~09 三账期端到端演示链，11 表 142 行（6 客户/10 水表/50 抄表/18 账单/12 支付/6 IC 卡/12 流水/6 对账/8 报警/8 工单/6 巡检），显式 800 段 id + 业务 uk 防重。
- **开源五件套**：README / LICENSE（MIT）/ docs（deploy.md + dev.md）/ GitHub Actions CI（mvn verify + 前端 build）/ .gitignore 修订。
- **测试**：后端 `mvn verify` 249 全绿（0 Failures / 0 Errors）。

## v0.2.0（Phase ③ · hardening + 债务清偿 + 发布工程；tag 于 Phase ③ 收官 Gate 落定）

- **B1 后端 hardening**：CurrentUser 单源收敛（starter-web util，三消费点收敛 + "null" 字面量修正）；oper_log 写失败降级 best-effort（log.warn + 静默，不污染主流程）；模块关停 500→404；job 调度周期外化可配（`openwater.jobs.*`）；单测缺口补齐（工单 trend/refund 抢占失败/DOI 第二路径/Dashboard 缓存真降级）；Notice title 校验；Mapper javadoc sweep。
- **B2 前端补齐**：系统管理四子页（role/menu/dept/dict 全新建）；表务台账独立页（/asset/meter/changes）；log 页 module/username 筛选；notice 页；用户管理编辑/删除/启停入口；price 停用/再启用写路径开关；风格批（fmtTime/空串 omit/Number() 兜底/导出收敛/品牌行 OpenWater）。
- **B3 资金链 outbox**：新增 `V15__payment_outbox.sql` 本地消息表；调远端前同事务写 PENDING（`REQUIRES_NEW` 独立事务——本地主事务回滚时记录幸存，堵资金分叉）；落账成功 CONFIRMED；失败残留由补偿 job 幂等收口（uk_pob_event_biz（event_type+business_no）防重放、指数退避上限 30min）。
- **B4 发布工程**：baseline-on-migrate 显式化（false + 注释）；deploy.md「启动验证」段（HTTP 探针口径替代日志轮询）；README「一键链路」段；本 RELEASE-NOTES；远端 push 命令备案。

## 已知限制（Phase ④ 备案）

- **停用价档 UI 不可达再启用** → **已收口（v0.3.0 P4-A2 价档读扩展）**。
- **表务台账 LIMIT 20 无分页** → **已收口（v0.3.0 P4-A3 台账分页）**。
- **自助改密无端点** → **已收口（v0.3.0 P4-A1 改密端点）**。
- **360 抽屉跨域段受阻 billing→asset 反向依赖** → **已收口（v0.3.1 D-A2 第二波 SPI 方案 A）**——meterReads（v0.3.0）+ bills/payments/icCards/icTrans（v0.3.1）四段全量，profile 达 customer+八数据段。
- **远端 push 需配 remote**：命令模板见 [docs/deploy.md](deploy.md)「远端发布」段（v0.3.1 起已配 gitee remote 并同步）。
