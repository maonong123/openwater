# 开发指南（OpenWater）

## 仓库结构

```
shuiwu（仓库根）
├── openwater-server/            # 后端：Maven 多模块单体（Java 17 + Spring Boot 3）
│   ├── framework/               # 基建：openwater-common + starter-{web,security,data,cache,job,mq}
│   ├── modules/                 # 业务：module-{system,asset,metering,billing,payment,ops,report}
│   ├── server/                  # 单体启动器 + Flyway 迁移（db/migration/V1~V14）
│   └── deploy/                  # 本地编排：docker-compose.yml + .env（凭据，不入库）
├── openwater-web/               # 前端：Vue3 + TS + Element Plus + Vite5
└── docs/                        # deploy.md / dev.md / superpowers(specs/plans/verification)
```

## 后端开发

### 分层约定

- 每个业务模块 `module-*` 内自持 `controller / service(+impl) / mapper / entity / excel / util` 包，业务代码根包 `org.openwater.<域>`（如 org.openwater.ops / org.openwater.report；各模块实际包结构不一，如 module-report 无 service/mapper/entity，以模块实落为准）；`org.openwater.module.<域>` 仅是持有 `@ComponentScan` 的 ModuleConfiguration 配置锚点，非业务根包，**勿在其下落业务类**（ops/report 即如此接线，配合按需启停的独立扫描，见下）。
- 启动扫描：`OpenWaterApplication` 的 `scanBasePackages` 逐一枚举常驻根包；**ops/report 不在基扫内**，由各自 `ModuleConfiguration` 挂 `@ConditionalOnProperty(name = "openwater.modules.{ops,report}.enabled", havingValue = "true", matchIfMissing = true)` 条件扫描——新增可选域照此款接入。
- Mapper 注册：framework/starter-data 的 `MybatisPlusConfig` 统一 `@MapperScan("org.openwater.**.mapper")`，新 mapper 落在对应模块 `mapper` 包即可，无需各处再扫。
- 实体：业务实体继承 `org.openwater.data.entity.MpBaseEntity`（基列五件套 = id/create_time/update_time/deleted/version；`@TableId(type = ASSIGN_ID)` 雪花由调用方显式携 id，DDL 声明 AUTO_INCREMENT 处于休眠语义）；子实体须显式 `@EqualsAndHashCode(callSuper = true)`。
- 统一响应：controller 返回 `Result<T>` 信封（code/message/data/timestamp），错误码走 `ResultCode`，业务失败抛 `BusinessException`；分页用 MyBatis-Plus `Page` / `PageResult` 收敛（以 controller 层定稿形态为准）。
- 写端惯例：写操作端点挂 `@OperLog`（操作日志切面）+ `@PreAuthorize("@ss.hasPermi('域:对象:动作')")`；权限码唯一事实源 = 各 `V*__*_seed.sql` 的 BUTTON 行 perm（支付域码事实源 = `V11__payment_seed.sql`）。
- 跨域调用：禁止新增 Feign/HTTP 内调，服务层直调目标模块 Service（先例：`PaymentServiceImpl → BillingService.settleBill/rollbackBill`）；模块间仅允许单向依赖，禁止成环。

### 迁移纪律

- `V1~V13` 冻结（已应用，禁改）；新迁移一律 `V15+` 纯加法，文件头注释写明语义/幂等策略/出处备案（`V14__demo_showcase.sql` 为样例）。
- 种子 id 显式雪花段（避免与既有段冲突：1xxx / 1001~1103 / 2001~2003 / 3xxx~5xxx / 4001~4005 / 5001~5002 / 700000000000003xx / 900000000000002001 / 800001001~800011006 演示段）；业务 uk（如 `uk_customer_no` / `uk_meter_natural` / `uk_bill_natural` / `uk_type_biz`）承担防重，迁移重放须快速失败。
- 禁止在迁移中修改其他迁移已写入的行；DDL 变更与种子分离成独立迁移。

### 新模块接入五件套

以新增 `module-xxx` 为例（全部为加法，禁改既有模块）：

1. **pom**：`framework/` 下新建 `openwater-module-xxx`，依赖所需 starter（至少 starter-data）；在根 `pom.xml` `<modules>` 注册，并在 `server/pom.xml` 增加依赖。
2. **entity**：实体继承 `MpBaseEntity`，`@TableName("t_xxx")`。
3. **mapper**：`interface XxxMapper extends BaseMapper<Xxx>`（放 `mapper` 包，自动被 `@MapperScan` 收编）。
4. **V migration**：`server/src/main/resources/db/migration/V<下一号>__xxx.sql`（DDL / 种子）。
5. **service + test**：`impl` 继承 `ServiceImpl<XxxMapper, Xxx>`；单测 Mockito 全桩、不连库。
6. **controller + test**：`@RequestMapping` + 读端/写端按 `@PreAuthorize` 授权；controller 单测同款 Mockito。

## 测试纪律

- **Mockito 不连库**：`mvn -B clean verify` 全绿基线 249 例（module-ops 39 / module-report 11 / 其余见各模块）；本地与 CI 均无需 MySQL/Redis 服务容器。
- **MyBatis-Plus 陷阱预防**（现场选用+预防注释，先例 commit a714508/c2ba426/61a77ff/aed89dd/446d8ce）：
  - `lambdaQuery()/lambdaUpdate()` 需在 Service 实例上调用（`ServiceImpl` 内自持），纯 mapper 场景用 `LambdaQueryWrapper`；
  - `UpdateWrapper.setSql` 的占位用 `{0}` 并随参传入，防注入与错位；
  - 逻辑删除自动过滤：`deleted=1` 行在 MP 查询中不可见，断言"删除后查无"属预期；`selectCount(null)` 同样受逻辑删除过滤；
  - 乐观锁：`@Version` 字段由拦截器维护，updateById 携带旧 version 才生效；
  - 雪花 id：实体落库后回填 id，断言需用落库返回值而非插入前引用。
- 前端编译门：`npm --prefix openwater-web run build`（= vue-tsc --noEmit + vite build）零错。

## 前端开发（openwater-web）

### 目录结构

```
src/
├── api/          # 20 个文件，唯一事实源：全部后端 URL 只出现在这里
├── views/        # 19 个页面目录（与菜单 component 一一对应）
├── layouts/      # MainLayout：侧栏动态菜单（GET /system/auth/routes）
├── router/       # 静态路由 path 全路径化（与菜单 path 真值一致）
├── store/        # Pinia：user（token/profile/roles/perms）
├── directives/   # v-permission（角色）+ v-perms（权限码）
└── auth.ts       # token/user 本地存取
```

### request 封装

`src/api/request.ts` 统一出口：`/api` baseURL（Vite 代理到 8080）、Bearer token 注入、`Result` 信封拆解（`code !== 200` 走 ElMessage 错误）、401 双口径（HTTP 401 与 body `code=401`）清 token 回登录。页面**禁止**直接 import axios。

### 动态菜单与路由

- 侧栏 = `GET /api/system/auth/routes`（返回菜单树，BUTTON/`menuType=3` 已由后端过滤），`el-menu router` 模式点击即 `router.push(menu.path)`。
- 静态路由表 path 必须与菜单 path 逐字一致（全路径化）；页面级角色控制走 `meta.roles` + `profile` 返回的 `roles[]`。

### 按钮权限码（v-perms）

写端按钮统一挂 `v-perms="'域:对象:动作'"`；码值取各 seed 迁移 BUTTON 行 perm 逐字（支付域码事实源 = `V11__payment_seed.sql`）。集合来自 `GET /api/system/auth/perms`，由 `useUserStore.hasPerms` 判定。

### 新增页面步骤

1. `src/api/<域>.ts` 增加调用（URL 对齐后端 controller 实码，文件头 javadoc 备案一行一端点）；
2. `src/views/<域>/index.vue` 编写页面（业务中文文案沿用旧前端用语）；
3. `src/router/index.ts` 注册全路径静态路由；
4. 菜单/权限码由后端 seed 迁移补 BUTTON 行（勿在前端硬编码菜单）。

## 提交纪律

- **禁 `git add -A` / `git add .`**（根级）——仓库含旧仓存量路径；一律定点 add 具体路径清单。
- commit 前 `git status --short` 复核暂存集合；提交后对相关目录 `git status --porcelain` 复核零残留。
- commit message 用 `feat(<step>): <task 摘要>` 中文款式（见 git log 先例）。
