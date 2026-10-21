# OpenWater Phase ② Step 6：openwater-web（前端收编+交付）实施规格（设计确认稿）

- 日期：2026-10-20
- 状态：设计已获用户确认（@316@「A」=方案 A+D-W1~D-W8 全推荐案）；本文为实施唯一口径
- 上游真相：`specs/2026-10-17-openwater-open-source-design.md`（§5/§7/§9/§10）+ `specs/2026-10-17-openwater-phase2-decomposition.md`（Step 6 行）+ **D-S6-1（前端栈 Vue3+Element Plus——旧前端 water-web 实测已是该栈，方案 A 平移收编）**
- 执行方式：三段式 subagent（实现→spec 评审→quality 评审），每任务定点 commit，禁 `git add -A`；连续执行，三类分歧例外请示

## 1. 方案与范围

**方案 A（已批）：water-web 平移收编→openwater-web。**
- 新目录 `D:\shuiwu\openwater-web\`（独立于 openwater-server 的前端工程）；旧 `water-web\` 保留只读参照，不迁移不删除。
- 页面/交互/码表/组件全同构复用；改动集中在**对接适配层**（api/login/store/directives/布局/路由）。

**收编**：water-web 全仓 copy 为基底（src/styles/types/layouts/utils + vite.config.ts + tsconfig* + .eslintrc? + index.html + public/ 按实存）+ 20 页 views + 18 api 文件。

**砍除（页面级）**：dataAccess / fieldMapping / lineage（后端数据接入域已砍）/ company（多级公司已砍，部门树替代）/ bigscreen（与 dashboard 重叠，砍）/ operators.ts（旧微服务操作员接口，无 OpenWater 对应）。
- **views 23→20**：保留 login/dashboard/workbench/alarm/customer/meter/meterinfo/price/billing/urge/payment/iccard/reconcile/workorder/inspection/report/log/user/system/profile（砍 bigscreen/company/dataAccess；以 router 最终清单为准）。
- **api 23→18**：保留 login/dashboard/customer/meter/meterinfo/price/billing/urge/payment/iccard/reconcile/alarm/workorder/inspection/report/user/request/**notice**（notice.ts 保留——workbench/index.vue 实证引用公告列表）；operators/dataAccess/fieldMapping/lineage/company 删；**旧 api 实存无 system.ts/log.ts**（log/system 两页数据源甄别归 plan T2）。

**适配层（全码改动清单）**：
| # | 文件 | 改动 |
|---|---|---|
| A1 | api/request.ts | 保留 Bearer 注入+HTTP 401/body code=401 双口径+code!==200 ElMessage（OpenWater 分型契合）；**砍 X-User-Id/X-User-Name header 注入**（OpenWater OperLogAspect 走 SecurityContext，旧 header 死码） |
| A2 | api/login.ts | login url `/user/user/login`→`/system/auth/login`（baseURL '/api' 不变）；LoginResponse 形态对齐 OpenWater：code/message/data{accessToken,...}——token 取 `data.accessToken`；getCurrentUser `/user/user/me`→`/system/auth/profile`；logout→`/system/auth/logout` |
| A3 | store/user.ts | roleKey 单值→`roles: string[]`（profile 返回 roles[]）；hasRole=includes；**新增 fetchPerms()：GET /api/system/auth/perms 存 Set<string>**；login 流程=login→setToken→fetchUserInfo→fetchPerms |
| A4 | directives/permission.ts | v-permission（角色级，hasRole）保留；**新增 v-perms 指令**（按钮级：值=权限码或码数组，任一命中即显示，无权限 removeChild；读 store perms） |
| A5 | layouts/MainLayout.vue | 侧栏菜单**静态→动态**：登录后 GET `/api/system/auth/routes`（Result<List<MenuTreeVO>>）渲染树（DIR/MENU/BUTTON——BUTTON 不进侧栏，按 menuType 过滤 1/2）；activeMenu 用 full path；面包屑/折叠逻辑保留 |
| A6 | router/index.ts | **静态路由 path 全路径化**对齐 V2~V13 菜单 path 真值：/user→/system/user、/log→/system/log、/system→/system/*（系统监控页甄别：OpenWater 无独立 system 监控页——/system 页若为用户/角色/菜单管理聚合页则改造或砍；以菜单种子 path 为准）、/customer→/asset/customer、/meterinfo→/asset/meter、/meter→/metering/meter、/price→/metering/price-tier、/billing→/billing、/urge→/billing/urge、/payment→/payment、/iccard→/payment/iccard、/reconcile→/payment/reconcile、/alarm→/ops/alarm、/workorder→/ops/workorder、/inspection→/ops/inspection、/report→/report、/dashboard→/report/dashboard；meta.roles 页面级→改用 perms 码守卫（hasPerm 不足跳 dashboard）或删（动态菜单已控制可见性）；路由守卫保留 token 检查 |
| A7 | vite.config.ts | **零改**（proxy '/api'→127.0.0.1:8080 已对/manualChunks/alias 复用）；port 5173 |
| A8 | package.json | name→openwater-web；version 0.1.0；scripts 保留（build=vue-tsc --noEmit && vite build）；依赖零改动 |
| A9 | main.ts | 复用（icons 全局注册/zhCn/ElementPlus/setupPermissionDirective）+ 注册 setupPermsDirective |
| A10 | api 层 URL 扫描 | 17 api 文件内 url 逐一对齐 OpenWater 路由全集（/system/user/page→'/system/user/page' 等——OpenWater 后端 17 controllers 路由全集为唯一事实源；旧 api 文件路径 '/user/user/...' 款全改） |

**views 改动**：22 个 view 文件全走 @/api/* 层——URL 改动集中在 api 层，views 预计零改；plan 阶段逐文件甄别例外（页内 meta.roles/hasRole/内联 URL/被砍页面引用），例外逐条差异表列明。

## 2. OpenWater 后端对接面（唯一事实源）

| 端点 | 用途 | 响应要点 |
|---|---|---|
| POST /api/system/auth/login | 登录 | data{accessToken,...}（LoginResponse） |
| GET /api/system/auth/profile | 用户信息 | data{userId,username,roles[]} |
| GET /api/system/auth/routes | 动态菜单树 | data List<MenuTreeVO>（按 V2~V13 种子树） |
| GET /api/system/auth/perms | 权限码集合 | data List<String>（35+ 码） |
| POST /api/system/auth/logout | 登出 | —— |

后端路由全集（17 controllers）：/api/system/{auth,dict,user,dept,role,menu,log} + /api/asset/{customer,meter} + /api/metering/{meter,price-tier} + /api/billing + /api/billing/urge + /api/payment + /api/payment/iccard + /api/payment/reconcile + /api/ops/{alarm,inspection,notice,workorder} + /api/report + /api/report/dashboard。

## 3. 演示种子 V14__demo_showcase.sql（~200 行）

跨域演示链（Step 1~5 各域留库演示数据已备案在库；V14 补齐展示链）：
- 资产域：客户（6~8 户，CUST-2026 系列）+ 水表（对应表号，状态覆盖 0/3）+ 客户变更申请 1~2 行
- 计量域：抄表记录（每表 3~5 期历史，usage 递增合理）+ 水价档 3 档已在 V7
- 计费域：账单（覆盖 0 未缴/1 已缴/2 逾期三态）+ 催缴演示已留库
- 支付域：支付单（payStatus=2 成功 1~2 笔，联动账单 paid）+ IC 卡 2 张（余额充裕/低余额各一）+ 流水
- 运营域：报警 1~2 条（已处理态）+ 工单（三态各 1）+ 巡检（两态各 1）+ 公告（V13 已有 2 条）
- 幂等/约束注意：uk_customer_no/uk_meter_no/uk_bill_natural/uk_payment_no/uk_card_no/uk_type_biz 均用显式雪花段 id（800001001~800011006 演示段），INSERT 风格照 V13/V14 先例（含 version=0 基列补齐）
- 数据量目标 ≈200 行内；**不改 V1~V13**

## 4. 交付物（开源发布五件套）

| # | 文件 | 内容 |
|---|---|---|
| P1 | README.md（仓库根） | 项目简介/特性列表/技术栈/模块结构（14 后端模块+前端）/快速开始（docker compose 起 MySQL/Redis→mvn spring-boot:run 或 jar→npm dev）/默认账号（admin/admin123、operator/123456）/演示数据说明/License |
| P2 | LICENSE | MIT（org.openwater 版权行 2026） |
| P3 | docs/deploy.md + docs/dev.md | 部署指南（环境要求/配置项 .env 键名表/启动顺序）/开发指南（模块接线规范/迁移纪律/测试规范） |
| P4 | .github/workflows/ci.yml | mvn verify + 前端 npm ci && npm run build 双 job |
| P5 | .gitignore 修订 | 前端 node_modules/dist 覆盖确认 |

**版本**：git tag **v0.1.0**（Release 备注列 Step 0~6 亮点）；pom 保持 0.1.0-SNAPSHOT（不切 release 版）。

## 5. 红线（R-W1~R-W8）

- **R-W1** 后端零改动：Step 6 不触 openwater-server 任何文件（verify 249 基线零回归）；迁移冻结 V1~V13，新增仅 V14。
- **R-W2** 对接面唯一事实源：前端所有 URL 以 OpenWater 实码路由全集为准（/api 前缀内嵌于 baseURL）。
- **R-W3** 动态菜单：侧栏=GET /auth/routes 渲染（V2~V13 菜单树）；路由表 path 与菜单 path 全路径一致（菜单点击即路由命中）。
- **R-W4** 按钮权限：写端按钮挂 v-perms（码=V13/V9/V7/V5 BUTTON perm 逐字）。（支付域码事实源=V11__payment_seed.sql）
- **R-W5** token：Authorization Bearer；401 双口径（HTTP 401/body code=401）→清 token 回登录。
- **R-W6** 砍除对齐：前端砍除页面与后端砍除域一致（dataAccess/fieldMapping/lineage/company/bigscreen）。
- **R-W7** 中文文案保真：页面标题/字段名/提示语逐字沿用旧前端（品牌行 OpenWater 除外）。
- **R-W8** 交付完备：README/LICENSE/docs/CI/tag v0.1.0 五件齐才算 Gate 过。

## 6. 测试与 Gate

**前端验证**（无单测框架引入——YAGNI）：
- `npm run build`（vue-tsc --noEmit && vite build）零 TS 错误零构建错误 = 编译门
- `npm run dev` + 浏览器走查（tabbit/browser preview 可选）：登录页→admin 登录→动态菜单六组渲染→dashboard/workbench→六域代表页（customer/meter/billing/payment/alarm/report）数据可见→按钮权限遮罩（admin 可见/operator 不可见）→403 场景（operator 登录→user 页跳转）
- **Gate 冒烟行（14）**：①npm run build ②vite dev 起 5173 ③登录 admin ④动态菜单渲染（六 DIR）⑤~⑩ 六域页面各一走查+数据非空 ⑪operator 登录→菜单收缩（2001 vs 2002 授权差）+按钮遮罩+403 页面 ⑫401 场景（token 过期→回登录）⑬README 快速开始复演可行性核对 ⑭交付五件齐（README/LICENSE/docs×2/CI/gitignore）+tag v0.1.0
- 后端回归：mvn clean verify 249 全绿零改动（R-W1）

## 7. plan 编排（预估）

- T1 平移+对接层（copy water-web→openwater-web 全仓+A1~A10 适配层全码+砍页面目录+build 绿）——大任务（~1 commit 多文件或拆两笔）
- T2 系统域页面差异表甄别（user/log/system/profile 页与后端 /system/** 对齐）
- T3 资产+计量页（customer/meter/meterinfo/price）
- T4 计费+支付页（billing/urge/payment/iccard/reconcile）
- T5 运营+报表页（alarm/workorder/inspection/report/dashboard）
- T6 V14 种子+交付物五件套+tag
- T7 Gate（前端 build+dev 走查 14 行+后端 verify 249+PROGRESS/plan 收口）
- 页面任务=「copy 源+差异表」模式（pom 差异表先例）；plan 分段写入（Step 5 教训：write 头部+T1~T2，edit 追加 T3~T7）

## 8. 参考文件

- 旧前端：water-web/**（只读基底+api 路径核对源）
- OpenWater 后端：openwater-server/modules/**（路由全集）、server/src/main/resources/db/migration/V2~V13（菜单 path/perm 真值）
- 模板：specs/2026-10-19-openwater-phase2-step5-ops-report.md（文体）+ plans/2026-10-19-...step5（编排/分段写入先例）
- 台账：plans/2026-10-17-openwater-phase1-PROGRESS.md（Step 5 段后追加 Step 6 段+Phase ② 收官段）
