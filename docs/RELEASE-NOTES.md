# Release Notes（OpenWater）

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

- **停用价档 UI 不可达再启用**：写路径可表达（save DTO 含 status，编辑弹窗已有开关），但 list 端仅返回启用档，停用档列表不可见——Phase ④ 需 list 读扩展（status/includeDisabled 查询参数）。
- **表务台账 LIMIT 20**：/asset/meter/changes 沿旧系统语义硬编码 `LIMIT 20`，未做分页——Phase ④ 再议。
- **自助改密无端点**：Phase ③ 零新业务端点红线，改密仍走管理员重置路径——Phase ④ 备案。
- **远端 push 需配 remote**：仓库无默认 remote，命令模板见 [docs/deploy.md](deploy.md)「远端发布」段。
