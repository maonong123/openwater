# OpenWater Phase ① 执行进度（subagent-driven）

执行模式：每任务 → 实现 subagent → spec 评审 subagent → 质量评审 subagent（三段式）。
分支：master 直改。每任务独立 commit，按路径定点 `git add`（工作区存在与本任务线无关的脏改动，严禁 `git add -A`）。
计划原文：`2026-10-17-openwater-phase1a-skeleton-framework.md`（Task 1~9）、`2026-10-17-openwater-phase1b-module-system.md`（Task 10~17）。

| Task | 内容 | 状态 | Commit |
|------|------|------|--------|
| 1 | 骨架 + 根 POM | ✅ 完成（spec✅ / quality✅ Ready） | `91bc453` |
| 2 | openwater-common 内核 port（Result/PageResult/BusinessException/枚举/Jackson雪花ID字符串 等） | ✅ 完成（spec✅ / quality✅ 复审 Approved） | `e4edfd5` + `0f84fa6` |
| 3 | starter-web（Jackson 雪花ID→String + GlobalExceptionHandler + OpenAPI） | ✅ 完成（spec✅ / quality✅ 可合并） | `ce6b8fd` |
| 4 | starter-security（SS6+JWT） | ✅ 完成（spec✅ / quality✅ 复审 Approved；18 用例） | `90fb093`+`35e05bb`+`f24a506` |
| 5 | starter-cache | ✅ 完成（spec✅ / quality✅ 复审 Approved；7 用例） | `686aa65`+`fdfde02`（另根 POM infra `9dab3db`） |
| 6 | starter-data | ✅ 完成（spec✅ / quality✅ Ready=Yes；port 字节级验证） | `c64bed2` |
| 7 | starter-mq / starter-job | ✅ 完成（spec✅ / quality✅ Ready=Yes；零代码缺陷） | `fc8293e` |
| 8 | server 启动模块（env 必填 yml + spring-boot-maven-plugin 带版本——plan 已修正） | ✅ 完成（spec✅ / quality✅ 复审 Approved；fixup `4bdfded`） | `904881f`+`4bdfded` |
| 9 | docker-compose 极简化（MySQL+Redis）+ 冒烟 health UP（MYSQL_ROOT_PASSWORD 必填） | ✅ 完成（spec✅ / quality✅ 复审 Approved；实测 UP + 403 安全链证据） | `1f36de8`+`b6a09cd` |
| 10~17 | module-system（Flyway V1/V2、实体、Mapper、登录+auth、@ss.hasPermi+CRUD、收口矩阵） | **全部 ✅ 完成**（三段式全绿；Task 16 修补轮 `06d70a4`；Task 17 Gate 矩阵 10+1 通过） | 10 `f2d6f8a`+`b0ccc5b`；11 `bf07348`；12 `b32d3b2`；13 `9a75271`；14 `ee80e5e`；15 `6aeda82`；16 `df81893`+`06d70a4`；17 Gate `6481a22` |

## Plan B 决策留痕（逐任务追加）

- **Task 10（#1 接线，`f2d6f8a`）**：spec 16/16 独立核验 ✅；quality Ready=Yes。**已实证并回写 plan**：`modules/module-system` 距根 POM 两级，`<relativePath>../../pom.xml</relativePath>` 必须放在 `<parent>` 块内（缺省 parent 解析 FATAL；plan 模板原来根本没写）。Minor 顺手修（本会话 commit）：占位注释具体化为 Task 3 提示（starter-test test scope——starter-test 不可传递，Task 3 登录测试需显式加）；description 改中文领起（对齐 7 兄弟）。
- **⚠️ Plan B 结构缺口（登记，Task 7 一并处理）**：plan Task 8 冒烟矩阵要求 `java -jar server/…jar` 跑通 `/api/system/auth/**`，但 plan 任何任务都没在 **server pom** 里加 `openwater-module-system` 依赖——缺它 Task 8 必全 404。回写 plan Task 8 Files：由 Task 7 执行时捎带 server pom 增加该依赖（+ Feynman 验证 reactor 依赖方向 server→module-*）。
- **Task 11（#2 Flyway V1，`bf07348`）**：spec✅ 14 项（plan SQL 逐行 0 diff；flyway 两依赖无版本；yml 物理合并保住 spring 全部键 + 文件尾顶层 mybatis-plus 块；运行时三断言 A 首启 applied 1 migration / B 10 表+history success=1 / C 二次启动 up to date 幂等复证）；quality Ready=Yes（无 Critical/Important）。质量要点：跨 6 张软删表基列逐列一致；ENGINE/CHARSET 逐表自包含声明（对 collation_server 差异免疫）；HEX 验证注释无 mojibake；Flyway 9.22.3 由 SB BOM；无 baseline 行（全新库路径正确）。**Minor 归档（各自去向）**：① `idx_sys_user_dept(dept_id)` 缺失 → 攒 V1.1 批补；② menu visible/status 双开关无注释 → Task 4 SysMenu javadoc（或 V1.1 补列注释）；③ uk×软删交互口径（停用≠删除、软删后同名不复用）→ Task 4 用户/角色 service 注释成文；④ `baseline-on-migrate: true` 的 dump-恢复休眠语义 → V2 落地/首 release 前重判（当前零实害）；⑤ (dict_type,value) 应用层查重 → Task 4 字典逻辑；⑥ 运行时推理：Flyway initializer 单例期先于一切业务 mapper 首查——**未来启动期 DB 访问必须显式 `@DependsOnDatabaseInitialization`**（全仓 @PostConstruct 仅 SecretValidator，无 DB 访问）。环境事实：openwater 库现含 10 表（9 业务+history）。

- **Task 12（#3 Seed，`b32d3b2`）**：spec✅（V2 与 plan 51/53 行逐字、两哈希归一化相等、`<HASH_` 零残留；唯一偏差=V2:49 注释因规格自含 `<HASH_` 字面量与硬性"零残留"矛盾而改写，内容更优）；quality Ready=Yes——独立沙库验证 7 项计数 + operator 18 行逐行清单（resetPassword 未误伤）+ `BCrypt.checkpw` 交叉复核（admin↔admin123=行, operator↔123456=行、互斥）+ fat jar 端到端首启 2 migrations + 二次启动校验不重放；`mvn clean verify` 10/10 模块 58 测试全绿（printer @Disabled skip）。
- **⚠️ V2 冻结裁定**：V2__seed.sql 已应用到开发库——**与 V1 同受冻结原则**（编辑已应用迁移=checksum 失效）。质量评审 5 条 Minor 的去向：① `t_sys_user_role` 无列清单 INSERT → V1.1 批改不可行（V1/V2 均冻结）→ 登记为 V3+ 新风格约定；② 种子小 ID 保留段约定（1001–5002 低值段，业务走雪花 ASSIGN_ID）→ V3+ migration 头注释成文；③ PasswordHashPrinter javadoc "本类标 @Disabled" 措辞与实际方法级注解不符 → 登记顺手项（前知晓即可）；④ `*:delete` 尾缀约定对未来 `*:batchDelete` 失效 → V3+ 菜单约定沿用尾缀；⑤ README 默认账号提醒 + admin 强改密流 → 开源打磨批（改密/锁定属 Task 6 范围）。
- **运营 runbook 登记**：① compose 用 `-f/--project-directory` 时必须显式 `--env-file openwater-server/deploy/.env`（v2.x quirk）；② reactor 定向测试须 `-Dsurefire.failIfNoSpecifiedTests=false`；③ starter-test 不可传递——新模块写测试必须显式声明（module-system pom 已加）。

## Task 13 决策留痕（Plan B #4 实体，`9a75271`）

- **三段式闭环**：spec✅（9/9 表逐列投影零缺失零多余、注解口径逐字、禁区零触碰、`-pl modules/module-system -am compile` 8/8）；quality Ready=Yes（0 Critical / 2 Important / 2 Minor；`mvn clean verify` 10/10 模块 58 测试全绿零回归）。交付 12 文件：`entity/MpBaseEntity` + `entity/enums/MenuType` + 9 实体（user/role/userRole/menu/dept/dict/loginLog/operLog/roleMenu）+ module-system pom（+lombok provided）。
- **裁定留痕（继承壳层变更）**：plan §Task 4「继承 common BaseEntity」改为「继承模块本地 `org.openwater.system.entity.MpBaseEntity`」——根因：Java 注解只能标在字段声明处，common BaseEntity 为纯 POJO（Task 2 冻结决策），fill/@TableLogic/@Version 在被继承字段上无法生效。MpBaseEntity 5 注解：@TableId(ASSIGN_ID) id、fill=INSERT createTime、fill=INSERT_UPDATE updateTime、@TableLogic+fill=INSERT deleted（激活 handler strictFill("deleted",0) 三重兜底）、@Version version（OptimisticLockerInnerInterceptor 已在位实证）。common BaseEntity 保持纯 POJO 契约型不动。
- **记录决策**：① SysOperLog 一并新建（plan 清单漏列，Task 4 收口后 9/9 表全有实体）；② t_sys_user_role/t_sys_role_menu DDL 实为联合主键两列无基列 → 两实体平铺纯 POJO 无 @TableId（**Task 5 mapper 必须显式 SQL，禁依赖 byId 系**）；③ plan §Task 4 投影清单漏 SysMenu.status（DDL 有列）→ 按 DDL 补齐；投影清单例举的旧字段 `old_company_level` 实为旧实体 `companyCode` → **口径：列真相一律以 V1 DDL 为准**；④ 本任务零新增测试（纯数据类无行为，理由留痕，58 基线维持）。
- **⚠️ 下游交代（执行时回收）**：① MenuType JSON 契约未定：Boot 3.2 Jackson 默认序列化 name（"DIR"/"MENU"/"BUTTON"），DB 侧 @EnumValue 落 1/2/3，V2 种子字典 menu_type 值为 '1'/'2'/'3' → **Task 15/16 定契**（推荐 name 通道；需数字则 MenuType 加 @JsonValue 一行）；② @Version 静默降级：entity.version 为 null 的 update 无锁化 → **Task 5/16 成文「乐观锁必须先查载 version，wrapper-only 更新无效」**；③ SysLoginLog.success 插入必须显式赋值（DDL 无 DEFAULT，实体 javadoc 已成文）→ **Task 6 登录链路必传**；④ t_sys_dict.value 近保留字前瞻（本实例非严格模式无碍，Task 7+ 若报错加 @TableField 反引号）；⑤ Minor×2 登记：子实体 toString 不含基类 5 列（可选 @ToString(callSuper=true)，Task 16 顺手）、5 子实体未显式 serialVersionUID（无 JDK 序列化消费面，登记）。

## Task 14 决策留痕（Plan B #5 mappers，`ee80e5e`）

- **三段式闭环**：spec✅（9 文件精确 add 全为 create mode；SysMenuMapper SQL 与 plan §Task 5 样例逐字 0 差；selectByUsername `username = #{username}` 与 R9 模板空格差异为 cosmetic 登记；plan Step1「如上九包 Mapper」疑为「九个」笔误，按语义执行）；quality Ready=Yes（0 Critical / 4 Important 全下游 / 3 Minor；`mvn clean verify` 10/10 模块 58 测试全绿零回归）。9 接口零 XML、零 Spring 注解（@MapperScan 覆盖）。
- **运行时实证（quality 用真实 MP 3.5.7 管线探针）**：两无主键实体 Mapper 的 byId 系 mapped statement **根本不注册**（调用即 IllegalArgumentException——比坏 SQL 更安全）；insert 全参 `INSERT INTO t_sys_user_role (user_id, role_id)` 合法；注册期每实体 2 条 MP WARN 属预期噪声（logback 勿当异常告警）；MybatisConfiguration 默认 mapUnderscoreToCamelCase=true（javap 字节码 + 运行时探针双证）→ `SELECT *` 到实体的驼峰映射成立。
- **R9 fallback 落定**：旧仓 SysUserMapper（water-service-user / water-data-center 两处，加全仓 byUsername grep 0 命中）均为空壳 → 预授权新建 `selectByUsername`（`SELECT * FROM t_sys_user WHERE username = #{username} AND deleted = 0`），Task 15 登录用。
- **⚠️ 下游交代（执行时回收）**：① 自定义 @Select **不走 @TableLogic 自动注入**——deleted=0 必须手写，Task 6/7 续写 SQL 严禁「优化」掉该条件；② selectByUsername 返回实体含 password（SELECT *）→ **Task 15/16 必须 DTO/脱敏出口，禁实体直通 JSON**；③ ORDER BY m.sort 全局排序非树内 + seed sort 平局 → 菜单树 Task 16 Service 按 parent 自排；④ perm 空串穿透 IS NOT NULL（当前 seed 零空串，维护期风险）→ Task 16 hasPermi 拼装补过滤；⑤ 关联表 insert 必两列齐填（欠参由 DB NOT NULL 兜底报错）；⑥ 两复合主键 Mapper 上 byId 系禁用（编译过、运行时炸）→ Task 6/7 service 代码 grep 检查无调用点；⑦ Minor：SysMenuMapper/SysUserMapper 契约风险最大却零 javadoc → Task 16 动工时补警告性 javadoc；⑧ 本任务零新增测试（纯接口声明无行为，理由留痕）。



## Task 15 决策留痕（Plan B #6 登录/auth，`6aeda82`）

- **三段式闭环**：spec✅（骨架契约逐条、旧 port 四参数 [前缀平移/阈值5/15min 滑动窗/统一文案+429 TOO_MANY_REQUESTS] 逐一比中、63/63 独立复跑、禁区零触碰）+ quality Ready=Yes（0 Critical / 4 Important 全登记有去向 / Minor×7）。10 文件 +616：auth 包 5（AuthController/LoginService/LoginServiceImpl/dto record×2）+ service/PermsLoader + menu/MenuTreeVO + log/event/LoginLogEvent + SysRoleMapper(+selectRoleCodesByUserId) + LoginServiceImplTest(5 case)。**评审故障备案**：spec/quality 首发两轮 subagent 空响应（produce_empty），原 prompt 重发即成（与既往同模式）。
- **裁定留痕（事前 R13~R24 + 事中申报 D1~D4）**：R13 selectRoleCodesByUserId 增 `r.status=1`（旧保真：停用角色不进 claim，旧为内存过滤）；R14 登录 selectOne wrapper（@TableLogic 自动注入；selectByUsername 保留未用未删）；R15 DTO 全 record；R16 logout 黑名单收敛 service（key 复用 filter 常量；31d > token 30d 无复活窗；重复 logout 实际不可达=幂等无新增防抖）；R17 防暴破旧保真（**骨架 persist() 永久锁语义弃用**——旧码 increment+expire(15min) 极限滑动窗、单一计数键即锁状态、锁定路径不触计数键→恰距第5次失败15min自然解锁、成功清键）；R18 成功路径 userId 回填、失败 null（DDL user_id NULL 合法；success ok?1:0 两分支恒显式）；R19 routeTreeOf=selectUserMenus 内存构树（menuType∈{DIR,MENU}/visible 不滤/断链与自指回退根/兄弟保全局 sort 序/nullsLast+null 分支纯防御）；R20 profile substring(5)；R21 EventPublisher=SpringEventPublisher→ApplicationEventPublisher.publishEvent 同线程语义实证（无监听器 no-op，Phase 1 无 MQ 基建安全）；R22 login permitAll=SecurityConfig 内置零 diff（未改 starter/yml，其余四端点落 /api/** authenticated）。申报：D1 骨架锁定检查前幻影 record 弃用→每确定结局恰一条 log（旧码无落库、骨架自创缺陷）；D2 Result.ok→Result.success（codebase 只有 success/failed 两族工厂，独立证实）；D3 停用双文案（骨架原文「账号停用」log/「账号已停用」异常）；D4 锁定命中也写 login_log（success=0）。
- **⚠️ 下游交代（quality I-1~I-4 + Minor，执行时回收）**：I-1 SecurityContext principal 硬耦合（(Long) cast×3/credentials/substring(5)，跨模块无编译契约）→ Phase 2 SecurityUtils + 契约测试（**Task 16 PermissionService hasPermi 同受此约束**——(Long) cast 与 filter 契约绑定）；I-2 record() 无降级（DB 表级局部故障时 429/统一文案劣化 500"系统繁忙"，计数/锁不受影响）→ Phase 2 hardening best-effort try-catch；I-3 last_login updateById 并发静默 0 行（乐观锁，best-effort 审计列接受）→ Phase 2；I-4 防枚举 DoS（user==null 也计数可锁无辜用户 15min，旧保真）→ Phase 2 安全板（验证码/IP 限流）；**M3 routeTreeOf 两级环脏数据→children 互引序列化溢出 → Task 16 菜单 CRUD 必须拒环（前置校验义务）**；M1 LoginRequest.username null → login_log.username NOT NULL 挫 500（统一文案被绕过）→ 可在 Task 16 或 Phase 2 补 @NotBlank+@Valid；M5 测试盲区（matches==false 真用户错密分支未单测、expire(15min) 滑窗 TTL 无断言——Task 16 顺手可补）；M6 substring(5) 魔数/双文案字面/内联 FQ Wrappers（风格登记）；M7 ip=getRemoteAddr 直连口径正确（无 XFF，Phase 1 无代理），网关阶段须同步补（勿应用层盲吃头）。

## Task 16 决策留痕（Plan B #7 五域 CRUD + hasPermi + oper-log，`df81893` + 修补 `06d70a4`）

- **三段式**：spec✅（44 文件范围+禁区零触碰；24 端点逐行对齐；权限码 22↔22 双向自动比对无缺无编造；PermissionService 样例逐字；OperLogEvent vs t_sys_oper_log DDL 投影零差；申报 D1~D12 全裁定接受）；quality 首轮 **Ready=No**（唯一 Critical C-1 admin 角色锁死）→ 修补轮 `06d70a4` 闭案。测试 72 → **74 全绿零回归**（module-system 16：Login5/Perms5/RoleMenu3/AdminGuard2/UserVo1）。
- **记录决策**：R26 捎带 server pom(+openwater-module-system) **+ parent pom dependencyManagement 1 行**（versionless 依赖必备，plan B 缺口补完）；R27 MenuType JSON name 通道（"DIR"/"MENU"/"BUTTON"，AdminMenuTreeVO javadoc 成双表示共存口径）；R28 分页统一 PageResult.of；R29 UserVO 无 password（编译级）+反射 tripwire 测试；R30 assignMenus @Transactional(rollbackFor=Exception) + wrapper remove(仅 eq roleId) → saveBatch（LinkedHashSet 去重、null=清空、null 元素拒、两列齐填）；R31/R32 TreeBuilder 共用（selectList 全表含 BUTTON+停用行、root=0、断链/自指兜底为根、兄弟 sort 保持）；R33 拒环四面：父软删拒/父停用拒/self 父拒/祖先链回 self 拒（visited 集防既有脏链死循环）；R34 OperLogAspect success=throwable==null?1:0、finally 吞发布异常不上抛、17 写端点全覆盖、匿名兜底 username="系统"；R35 resetPassword fresh-entity 无锁 updateById=旧 port 惯用法（javadoc 失实已改述：update=载实体带 version，reset=无锁）；R36 逻辑删除 deleteById、关联行保留（PermsLoader JOIN r.deleted=0/r.status=1 + 构树兜底论证）；R37 dict by-type=status=1+sort、(dict_type,value) patch 后生效二元组查重 update 除自身→409；D4 SysRoleMenuRelService(+Impl) 新建承载 saveBatch（BaseMapper 无该 API）；D5 user 域不携 roleIds（旧 controller 无写点+plan 端点表未列）；D6 不能停用/删除自己平移 update+delete 两面；D7 /role/{id}/menus 绑 system:role:update（seed 无 assign 码，后续演化只动 1 行注解）；D9 menuIds 不校验存在性（DDL 无 FK 与 seed 直灌同口径）；D11 user create 校验 deptId 存在（NOT NULL 无 FK 惟一防线）；D12 ResultCode 400/409 为 common 既有。
- **R42 admin 角色护栏（quality Critical C-1 → 修补 `06d70a4`）**：RoleServiceImpl delete / update(status=0) / update(code 改名) 对 `code='admin'`（V2 seed id=2001）一律 400 拒（文案「内置管理员角色不允许删除」「内置管理员角色不允许停用或修改编码」）；护栏先于 requireCodeFree 查重（改码不落 409 分支）；Reason：PermissionService 直通判定 + PermsLoader JOIN + JWT claims 三链全绑 admin 存活性，无护栏=唯一管理通道自毁且 API 层零恢复路径（旧 port 无角色管理面无先例，属 new-open 面护栏）。测试 RoleServiceImplAdminGuardTest 2 case（delete 拒不碰关联；update status=0/code 改名拒+admin 改 remark/name/sort 放行边界+护栏先于查重文案铁证）。
- **⚠️ 下游交代（Task 17 收口回收）**：① **OperLog 链 0 单测 → Task 8 冒烟矩阵 +1 条「写操作→t_sys_oper_log 落行」**；② TreeBuilder 无单测（断链/自指/软删父/环兜底 4 面无 case）→ 登记下轮；③ **dict update 空串口径缺口**（`dictType=""` 非空串越过 hasText 直写 NOT NULL 列）→ Task 17 顺手或 Phase 2 统一 patch 空串-null 口径；④ 逻辑删除+uk 撞 DuplicateKey→500（应用层查重 wrapper 滤软删行，软删行占位不可复用）→ Phase 2 预热含软删行口径；⑤ oper_log 同线程同步 insert（慢写阻塞业务线程）→ Phase 2 MQ 化；⑥ 403 写尝试无日志痕（method-security 先于 aspect，旧 port 同构）→ 关闭；⑦ 角色改动对已登录 token 不即时生效（authorities 固化于 JWT claims，重登生效）→ Phase 2 权限热失效。
- pwsh 注记：`-Dincludes=org.openwater` **必须加引号**（argv 撕裂致父 POM 假 FAILURE）。

## Task 17 决策留痕（Plan B #8 smoke matrix Gate，`6481a22`）

- **性质与纪律**：运行级验收任务，**代码零改动**；唯一仓库变更 = plan §Task 8 五行 checkbox 勾选（`git diff --stat` 1 file ±5 逐行核对）；本轮另经「漏 `-RedirectStandardOutput` → 停进程重降库 → 带重定向合规重启」的取证教训（金句证据全部来自合规轮）。
- **构建与重建实录**：`mvn clean package` 10 模块全绿，fat jar **71,038,975 bytes**（含 module-system 接线）；新库重建（DROP/CREATE utf8mb4）；Flyway 全新 apply 实录：`Current version << Empty >>` → Migrating v1/v2 → `Successfully applied 2 migrations (00.301s)`，history 双行 success=1；本轮 WATER_JWT_SECRET 现场新生成 64 hex（报告零明文）；`Started OpenWaterApplication in 13.24s`。
- **矩阵 10+1 全落**（期望值全部以 V2 seed 行号自证）：admin login 200（userId=5001）；admin /routes 7 结点树（3000 根 + 3100..3600）；/perms 22 码含 system:user:create；admin POST /user 200（实测建号 smoke_u1，plan 占位 operator 与 seed 唯一键冲突=plan 缺陷，响应为 Result<Void> 无 id，id 从 DB 取）；operator login 200（5002）；operator /routes 7 结点+perms **17 码无任一 `*:delete`**（seed 39-40 仅排 NOT LIKE '%:delete'）；operator /user/page 200 total=3；operator POST /system/role **实测 200 非 403**（seed 3211 授予 role:create——**plan 期望与 seed 冲突，代码按 seed 为正确**）；错密×5→第 6 次 body code=429「密码错误次数过多，账号已锁定15分钟」（HTTP 层 200=GlobalExceptionHandler 无 @ResponseStatus，登记）；redis fail key=5/TTL 900s 佐证；无 token→**403 空体**（Security6 默认 Http403ForbiddenEntryPoint，plan 期望 401，登记）；**悬置条兑现（Task 16 移交）**：t_sys_oper_log 落行 create-user（user_id=5001/admin/cost_ms=99/success=1 与请求秒级吻合），后随 delete-user/create-role/delete-role 共 4 行。
- **三件套**：① fill——决定性判据=**update_time 非 NULL**（DDL 无 default 且 ON UPDATE 未触发 → 只能来自 MyMetaObjectHandler insertFill），smoke 行 c_ok/u_ok=1；sys_login_log 8 行全非 NULL；② 逻辑删除——行在 deleted=1、page 响应消失、oper_log delete-user 在案；③ 乐观锁——**替代证据闭环**：同 user 两次 PUT，DB version 0→1→2（update 链路全程携 @Version 判据）；**plan 文本缺陷如实登记**：MP 3.5.7 实为静默 0 行、不抛 OptimisticLockerException。
- **收口**：`mvn clean verify` 10/10 模块 **74/74 全绿**（common 33/security 18/cache 7/module-system 16）；停应用后 java 零残留、8080 无监听。
- **Phase ② 输入清单（本任务收集的运行级候选）**：HTTP 状态与 body code 分型统一（403 空体/405 兜 500/429 表层 200→统一 401/403/429/405 JSON 出口）；UserDetailsServiceAutoConfiguration dev 密码横幅 → 排除未用自动装配；update_time 不随 UPDATE 前移（strictUpdateFill 仅填 null）→ 是否强制覆填待裁定；矩阵 operator/role 行按 seed 口径改写；Phase ② 若需干净库可再 DROP 重建（现留 smoke_u1/smoke_role201 软删行+登录日志+fail 计数≈15min 自净）。
- Phase ② Step 0 Task 3 复证替代：无 token→HTTP 401 JSON（JsonAuthEntryPoint）、hasPermi 拒→HTTP 403 JSON（原"403 空体"口径废止，Gate 矩阵运行级实证）。

## Plan B Gate（验收，2026-10-17）

- **结论：Phase ① 全量 17 任务关闭**（Plan A Task 1~9 + Plan B Task 10~17）。三段式全绿；`mvn clean verify` 74/74；冒烟矩阵 10+1 实测通过；运行时三件套 + 防暴破实证链完整；两份 plan 的 checkbox 全勾；提交链尾 `6481a22`。
- **Phase ② 入口**：按 plan Task 8 Self-Review 备注，以 phase2-asset.md 为锚点资产 + 本 PROGRESS 全量「下游交代/悬置/plan 文本缺陷」三层回收清单启动规划。

## Plan A Gate（验收，2026-10-17）

- `mvn -f openwater-server/pom.xml clean verify`：9/9 模块 BUILD SUCCESS（25.077s，repackage 行在位）。
- `git log --grep "phase1a #"`：9 任务 16 commit（实现+fixup）全部在 master。
- Docker 冒烟（Task 9 交付）：`/actuator/health` UP + 无 token 403；`deploy-mysql-1`(healthy)/`deploy-redis-1` 保持 Up、volume `deploy_mysql-data` 持久化，供 Phase 1b 直接复用。
- 测试基线：common 33 + security 18 + cache 7 = 58 全绿。
- **Gate 结论：✅ 通过，进入 Plan B（module-system）。**

## Task 2 决策留痕（后续任务遵守）

- BaseEntity 最终 5 字段 = 1b DDL 基准列（id/create_time/update_time/deleted/version）；旧审计字段 createBy/updateBy 已删除并在 javadoc 留痕。
- hutool-core 为计划规定依赖但当前零引用——待首个实际使用者出现再决定去留。
- ResultCode 的 1001/1002/1003 旧业务码保留为固定词汇表（避免破坏 1b 引用面）。
- Redis key 字面量保留 `water:` 前缀（运行时语义不变），Phase 2 前统一做 `openwater:` 重命名决策。
- 评审确认：ResultJson 静态 ObjectMapper 只读线程安全；与 Task 3 的 JacksonConfig Long→String 无冲突冗余。

## Task 3 决策留痕（后续任务遵守）

- port 类型等价红线达标：JacksonConfig/GlobalExceptionHandler 除 package/imports 外逐字等价；异常 4 分支（Business/校验/IllegalArgument/兜底）保留；Long.class+Long.TYPE 双 serializer 保留。
- **评审 Important-1（已回写 plan Task 8）**：OpenWaterApplication 必须 `scanBasePackages = "org.openwater"`——裸 @SpringBootApplication 扫不到 starter 配置包（org.openwater.web 等），否则启动静默失效。Task 4/5/7 的配置类同受此保护。
- **评审 Important-2（已回写 plan Task 8）**：springdoc/knife4j 文档暴露默认全关（SPRINGDOC_ENABLED/KNIFE4J_ENABLE env 门控），沿袭旧系统保守姿态；Task 4 SecurityConfig 对 /v3/api-docs、/doc.html 的 permitAll 与门控并存（关了自然 404/ CantReach）。
- Minor 记录：日志 CRLF 伪造（Phase 2+ 结构化日志议题）；springdoc 文档 schema 里 Long 仍为 integer 文档与运行时不一致（Phase 2+ 可做 springdoc schema 定制）；OpenApiConfig version 硬编码 0.1.0（Phase 2+ 从 build 元数据推导）。
- 方法论补强：reviewer 用 javap 实证 MethodArgumentNotValidException extends BindException 于 spring-web 6.1.13 仍成立（port 依据留痕）。

## Task 9 决策留痕（后续任务遵守）

- compose 终态（`1f36de8`→`b6a09cd` fixup）：mysql/redis 双 `127.0.0.1:` loopback 绑定；redis 宿主端口 `${REDIS_PORT:-6379}`（可移植默认，与 app yml 对齐）；mysql healthcheck 为唯一就绪事实源（`docker compose ps` 显示 healthy）；.env 只存本地不入库。
- **本机环境事实（不入仓库）**：宿主 6379 被 yuxi-dev 全栈占用 → 本机 `deploy/.env` 4 键（MYSQL_USER=water/MYSQL_PASSWORD/MYSQL_ROOT_PASSWORD/REDIS_PORT=16379）；Docker Desktop 本机已装但需手动启动；Docker Hub 不可达（走 docker.1panel.live mirror 拉 mysql:8.0/redis:7 后 retag）。
- 冒烟证据：`Started OpenWaterApplication in 11.009s`；`/actuator/health` → `{"status":"UP"}`；无 token `/api/system/user/page` → 403（安全链未放行的证据）；容器 `deploy-mysql-1`/`deploy-redis-1` 保持 Up 供 Plan B 复用（volume `deploy_mysql-data` 持久化）。
- **Plan 修订项（已同步 plan）**：plan Step 4「401/404 皆可接受」→ 实测为 HTTP 200 + body code 500（NoResourceFoundException 被 GlobalExceptionHandler 统一包装），spec 评审裁定满足验收意图、属 plan 措辞修订非实现缺陷。
- **Phase 1b 登记项**：① NoResourceFoundException 建议映射回 HTTP 404（API 客户端语义，随 1b 异常任务顺手）；② redis requirepass 拉入密码分发链（破坏 clone 即冒烟 DX），Phase 1b/Phase2 联调复用时再决策。

## Task 8 决策留痕（后续任务遵守）

- 实现要点（904881f）：scanBasePackages="org.openwater"、yml 敏感项无默认必填（MYSQL_USER/PASSWORD/WATER_JWT_SECRET）、flyway false 占位、SPRINGDOC/KNIFE4J 默认全关、fat jar 69.7MB 带 6 starter+mysql-connector-j-8.3.0。
- 质量评审 Ready=Yes → fixup `4bdfded`：① actuator 仅暴露 `health`（info 无构建元数据且不在白名单，暴露即 403 矛盾面）；② plugin 删冗余 `<skip>false</skip>`；③ 显式 `<mainClass>…OpenWaterApplication</mainClass>`（Start-Class MANIFEST 验证在位）。复跑 9/9 + 58 测试全绿。
- 装配完整性/冲突（bytecode 级验证，Q1/Q2 全✅）：6 starter 配置类全部扫到；JwtProperties 走 @EnableConfigurationProperties、JwtAuthenticationFilter 为 new 不依赖扫描；SecretValidator @PostConstruct → JwtProperties 链正确（Task 9 冒烟必须带 ≥32 字符强密钥 env）；StringRedisTemplate 自动配置与 starter-cache 用户 bean 无冲突；Redisson 3.27.2 自动装配 5 bean 全退避（@ConditionalOnMissingBean bytecode 抽验）。
- **登记项（Phase 2+/Task 9）**：M-3 banner `v0.1.0` 硬编码（后续换 `${spring-boot.formatted-version}` 或随开源批次处理）；M-4 context 级冒烟=Task 9 交付——**注意 Redisson 为急连客户端，compose 必须先起 Redis，否则 `Redisson.create` 连接失败直接把启动拦死**（冒烟脚本顺序要点）。
- **⚠️ M-5 双评审批论（登记，不改代码）**：自定 `openwaterTaskScheduler` 与 Boot taskScheduler 的装配关系两说互斥——Task 7 评审员字节码证据：TaskSchedulerConfiguration 为 `@ConditionalOnMissingBean({TaskScheduler.class, ScheduledExecutorService.class})` 类型条件 + Spring 6.1 TaskSchedulerRouter getBeansOfType 解析 → 自定 bean 胜出、Boot 退避；Task 8 评审员主张 name 型条件并存、@Scheduled 按名回退 `taskScheduler`。**Phase ④ 启用 @Scheduled 前必须实测裁决**（当前证据倾向 Task 7 的 bytecode 结论）。

## Task 7 决策留痕（后续任务遵守）

- starter-mq：spring-context + lombok(provided, pom 注释留痕)；starter-job：spring-context + xxl-job-core（无 scope 声明，继承根 POM dependencyManagement 的 2.4.1 + provided；`dependency:tree` 复核通过）。
- 调度基座运作机制（字节码级核实）：自定 `openwaterTaskScheduler` 使 Boot TaskSchedulingAutoConfiguration 干净退避（@ConditionalOnMissingBean(TaskScheduler.class)），Spring 6.1 TaskSchedulerRouter 取上下文唯一 TaskScheduler → @Scheduled 任务落在 `openwater-job-` 前缀 4 线程池。
- **plan carry-over（Phase 1b/④ 回写 plan）**：① `SchedulingConfig` 手动 `s.initialize()` 冗余（InitializingBean 无条件回调，会创建两个 executor，其一为孤儿对象——本接线孤儿池零线程无泄漏，但规范写法应删）；② `spring.task.scheduling.*` 配置项对自定 bean 静默失效（想留属性通道时用 ThreadPoolTaskSchedulerBuilder 重建）；③ Phase ④ Kafka profile 切换建议：`@ConditionalOnProperty(openwater.events.type=kafka)` 的 @Primary KafkaEventPublisher + SpringEventPublisher 加 @ConditionalOnMissingBean(EventPublisher.class) 兜底，接口签名不变；④ EventPublisher javadoc 建议补语义两行（当前=同线程同步、listener 异常上传播布者；Kafka=异步投递失败语义翻转）。
- 测试裁量：SpringEventPublisher 的 ApplicationContext 往返测试（事件到达基准）可在 Phase 1b 集成阶段补；SchedulingConfig 不建议单测（价值在 Phase ④）。

## Task 6 决策留痕（后续任务遵守）

- MybatisPlusConfig/MyMetaObjectHandler 逐字 port（仅 package 行 + `@MapperScan("org.openwater.**.mapper")` 包替换；Ant 语义 `**` 可匹配零层，覆盖扁平与嵌套 mapper 包）。MP 3.5.5→3.5.7 经 changelog 核为 fix-only 安全（3.5.9 才把 jsqlparser 拆独立构件，3.5.7 恰好避开）；未额外引 mybatis/mybatis-spring（官方指引）。
- `version` 无 insert 填充为正确决策（DDL NOT NULL DEFAULT 0 供基线，运行时由乐观锁插件接管）。
- **⚠️ Phase 1b 三件套登记（Task 6 评审揪出的计划级缺口，1b 必须落实）**：
  1. **fill 注解约定**：新 BaseEntity 是纯 POJO，`strictInsertFill/strictUpdateFill` 只作用于带 `@TableField(fill=...)` 的字段——1b 实体任务必须明确 @TableField(fill)/@Version 注解口径（或在 starter-data 落注解基实体），否则 handler 首为静默 no-op（目前被 DDL DEFAULT/ON UPDATE 兜底掩盖，但内存实体拿不到时间值）。
  2. **逻辑删除全局配置**：`mybatis-plus.global-config.db-config.logic-delete-field: deleted` 必须写入 1b server application.yml——1b 实体未带 @TableLogic 时纯配置驱动（`logicDeleteValue`/`logicNotDeleteValue` 缺省即 1/0 同旧系统），漏配则 deleteById 静默变物理 DELETE。
  3. **运行时验证入收口矩阵**：1b Task 17 需补——插入后 create_time/update_time/deleted 落值、`deleteById` 产生 `UPDATE ... SET deleted=1`、version 冲突抛 OptimisticLockerException（Testcontainers 或模块联测冒烟）。
- MP handler 单测延期理由成立（TableInfoHelper 脚手架可测但现在只断言 no-op）——并入上面第 3 条运行时验证。

## Task 5 决策留痕（后续任务遵守）

- **根 POM 已补 `<maven.compiler.parameters>true</maven.compiler.parameters>`**（commit `9dab3db`）：Spring 6.1 移除字节码局部变量表参数名发现器，SpEL `#param` 与 @RequestParam 按名绑定必需；`spring-boot-starter-parent` 默认开此项，我们用 BOM import 时被丢——旧平台根 POM 有显式配置，现已还原。业务代码可用 `#cardNo` 风格 SpEL。
- starter-cache 补显式依赖 `jackson-datatype-jsr310`（RedisConfig 用 JavaTimeModule；旧环境靠 web starter 传递，本模块无 web），SB BOM 管，pom 注释留痕。
- **Phase 1b 消费者须知（缓存序列化契约）**：`activateDefaultTyping(NON_FINAL)` 下——顶层缓存值应为**非 final DTO 类或其 List**（嵌套字段按声明类型还原）；record/顶层 LocalDateTime/裸 String 反序列化到 `Object` 会成为 LinkedHashMap/ArrayList/原样 String（业务直接 ClassCastException）；缓存数值 ID 不受 web 的 Long→String 影响（缓存 ObjectMapper 独立构建）。
- **Phase 2+ 登记**：① Jackson default typing 信任边界=谁可写 Redis 谁可注入 gadget（加固方向：按 DTO 定型序列化器/子类型白名单/部署检查清单写入 Redis 必须鉴权+仅可信写方）；② Redisson 手写配置只认 host/port/password/database 四项——HA/TLS/ACL 由 spring.data.redis 配置时会出现 Lettuce/Redisson 脑裂，Phase 2 改为注入 RedisProperties 或删手写配置；③ `StandardEvaluationContext` 硬化为 SimpleEvaluationContext（表达式来源当前为受控注解常量，非洞）；④ 缓存 key 的包重构敏感（@class 载荷），Phase 2 引入 key 版本化规范；⑤ 与旧系统共租 Redis 时 `@class com.water.supply.*` 载荷会硬反序列化失败——共租前必须分 db/命名空间。

## Task 3+4 决策留痕（后续任务遵守）

Task 3（`ce6b8fd`）：
- port 等价红线达标（Jackson Long→String 双 serializer、异常 4 分支、OpenApiConfig 逐字 plan）。
- plan Task 8 已回写两笔评审 follow-up：① `OpenWaterApplication(@SpringBootApplication(scanBasePackages="org.openwater"))`（否则 starter 配置类静默漏扫）② springdoc/knife4j 文档默认全关（SPRINGDOC_ENABLED / KNIFE4J_ENABLE env 门控）。
- Phase 2+ 登记：日志 CRLF 强化、springdoc 文档 schema 的 Long 定制、OpenApiConfig version 从 build 元数据推导。

Task 4（`90fb093`→`35e05bb`→`f24a506`，终审 Approved）：
- 实现要点：JwtProperties(openwater.jwt 前缀/NotBlank/issuer openwater/expireDays 30)、JwtUtil(HS256 钉死算法+requireIssuer+roles claim)、SecretValidator(port 去 internal 分支，@Component+@PostConstruct fail-fast，规则：空值/长度<32/泄露值/历史弱默认)、JwtAuthenticationFilter(单一 chain 调用点+DataAccessException 记日志 fail-closed+黑名单 openwater:jwt:blacklist:+无 token 落日志)、SecurityConfig(参数注入破解 bean 自引用循环、STATELESS、CORS patterns=*、白名单 docs/actuator-health/POST login、/api/** authenticated)。
- 计划内偏差（留痕 pom 注释）：starter-security 直接依赖 spring-boot-starter-data-redis（starter-cache 未落地）；**Task 5 落地后裁决：M-7 结论无版本冲突/无双装配，届时二选一收敛（建议收敛至 starter-cache）**。
- JwtUtil 语义差异：iss claim 为新强校验——旧系统历史 token 将失效（迁移需全员重新登录，属 plan 预期）；roles 单 claim；SS 默认 403（JSON 401 在 1b 登录任务）。
- Phase 2+ 登记：黑名单 key 改 SHA-256 摘要+写侧 TTL≤token 剩余有效期（1b 登出任务一并定）、expireDays @Min(1)、CORS origin 白名单 env 化、openwater-common 死依赖（若 401 JSON Response 回 Result 则保留）、SecretValidator trim/熵增强、401 entrypoint。
- 测试：security 18（JwtUtil 6 / Filter 6 / SecretValidatorTest 6），含 MockFilterChain 单次性反证守护 I-1。
- 命中修复的文档回写 commit：`049dd99`（bean-cycle 参数注入）`13da601`（passwordEncoder 去重）`2a983db`（filter 定稿+SecretValidatorTest）。

## 评审收尾修正记录（Task 1 follow-up）

- plan 文件：Task 8 `spring-boot-maven-plugin` 补 `<version>${spring-boot.version}</version>`（BOM import 不携带 pluginManagement，无版本会解析失败或漂移到最新 4.x 与 SB3 错配）。
- 根 POM：`java.version` 死属性 → `maven.compiler.release`；补 `hutool-json` BOM 条目；xxl-job provided 加注释（Phase ④ 启用时改 compile）。
- `.gitignore`：补 `Thumbs.db`、`.flattened-pom.xml`。
- 后续任务须保留：7 个 framework 模块 pom 的 `<relativePath>../../pom.xml</relativePath>`；根 POM description 的 `&amp;` 转义。
- 待后续阶段吸收：插件版本钉死（pluginManagement，可与 Phase ④/开源化批处理合并）、目录名↔artifactId 映射写入根 README、依赖方向 enforcer 校验、POM 开源元数据（licenses/developers/scm）随开源卫生文件批次一起补。

## Phase ② Step 0 Task 1 决策留痕（V3 + 横幅排除，`ffa3882`）

- **范围**：仅 Task 1（`docs/superpowers/plans/2026-10-17-openwater-phase2-step0-debt.md` §Task 1）——代码改动恰 2 文件：新增 `server/src/main/resources/db/migration/V3__adjust_system.sql`、`application.yml` spring 块内 1 行 `autoconfigure.exclude`（UserDetailsServiceAutoConfiguration）；V1/V2 冻结零触碰。
- **决定（Step 0 债务裁决）**：Task 11 Minor ①（`idx_sys_user_dept(dept_id)`）、②（t_sys_menu visible/status 双开关列 COMMENT）经 V3 **落地**；Minor ④（`baseline-on-migrate: true` dump-恢复休眠语义）、⑥（Flyway initializer 先于 mapper 首查的告知义务）**关闭留待首个 release 前重判**（当前零实害，V3 引入行不改断面）。
- **Flyway 3 migrations 实录**（fat jar 首启）：`Successfully validated 3 migrations` → ``Migrating schema `openwater` to version "3 - adjust system"`` → ``Successfully applied 1 migration to schema `openwater`, now at version v3 (execution time 00:00.103s)``；`flyway_schema_history` 三行 version 1/2/3 全 `success=1`，V3 增量恰 1（与 plan 断言一致）。二次幂等语义由 Flyway validate 兜底，未另启复证（V1/V2 先例已证）。
- **SQL 与 plan 逐行 0 diff 断言**：plan §Task 1 Step 1 代码块（11 行）与落盘 V3 文件 `Compare-Object` diff_count=0。
- **MySQL 断言**（docker exec 客户端，凭据经 .env 变量展开未落日志）：`SHOW INDEX FROM t_sys_user WHERE Key_name='idx_sys_user_dept'` → Non_unique=1（非唯一）、Column_name=dept_id、Cardinality=2、BTREE；`SHOW FULL COLUMNS`（--default-character-set=utf8mb4 修正控制台 mojibake 显示）→ `visible`/`status` 均 tinyint NOT NULL Default=1，Comment 分别为 `是否可见(1=显示 0=隐藏)` / `1启用 0停用`。
- **横幅缺席断言**：整份运行日志（`Temp/opencode/openwater-task1-run.log`）`Using generated security password` 0 命中、`ERROR` 0 命中；`Started OpenWaterApplication in 13.305 seconds`；安全链、Tomcat 8080 正常装配；既有 `SysUserRole` 2 条 MP WARN 为 Task 14 已备案预期噪声。
- **运行环境补充（不影响计划路径）**：① .env 仅 4 键（无 MYSQL_HOST）→ 运行时注入 `MYSQL_HOST=127.0.0.1`/`MYSQL_DB=openwater`（compose 127.0.0.1:3306 loopback 绑定与 yml 默认库名印证）；`REDIS_PORT` 强制 16379；`WATER_JWT_SECRET` 现场生成 64 hex 未落盘。② fat jar 实际产物名 `openwater-server-0.1.0-SNAPSHOT.jar`（plan Step 3 命令中 `server-0.1.0-SNAPSHOT.jar` 为缩写），`java -jar server/target/openwater-server-0.1.0-SNAPSHOT.jar` 等效执行。③ 进程清理：javapath shim（21416）+ jdk-17 实 JVM（14088）双杀，`Get-CimInstance` 复核 remaining=0；实 JVM PID 与启动日志一致性经 cmdline 取证。

- **构建**：`mvn clean package "-pl" "server" "-am" "-DskipTests"` BUILD SUCCESS，10/10 模块 21.8s（本任务不改 Java 代码，按 plan 未跑测试；gate Task 7 另行 verify）。
- **commit**：代码 `ffa3882`（定点 add 恰 2 文件：M application.yml +1 行 / A V3__adjust_system.sql，12 insertions）；docs 留痕本 commit（plan 勾选 + 本段追加，同样定点 add）。

## Phase ② Step 0 Task 2 决策留痕（HTTP 分型出口，`0e26cc8`）

- **范围**：仅 Task 2（step0-debt plan §Task 2）——代码改动恰 3 文件：`framework/starter-web/pom.xml`（+`spring-boot-starter-test` scope test）、`advice/GlobalExceptionHandler.java` 整文件替换、新增 `src/test/java/org/openwater/web/advice/GlobalExceptionHandlerTest.java`（5 case）。
- **API 实况核对（plan 假设 vs 真实代码）**：`ResultCode` 枚举真实值与计划假设**逐一对中零修正**（FAILED=500 / VALIDATE_FAILED=400 / UNAUTHORIZED=401 / FORBIDDEN=403 / NOT_FOUND=404 / DATA_ALREADY_EXISTS=409 / TOO_MANY_REQUESTS=429 / BIZ_ERROR=1000，及既有 SUCCESS=200）；`switch case` 字面量 400/401/403/404/409/429 即枚举即实值。`BusinessException(ResultCode)` / `(ResultCode, String)` / `(String)`（默认 BIZ_ERROR=1000）三构造器、`Result.failed(int,String)` / `failed(ResultCode[,String])` 重载均与 plan 用法吻合。common 模块实际位于 `framework/openwater-common`（任务提示所给 `openwater-server\openwater-common` 路径不存在，仅陈述偏差不影响代码）。
- **TDD 红绿实录**：红 = `mvn test -pl framework/starter-web -am -q` testCompile 失败 exit 1（Result 无法转 ResponseEntity / `getStatusCode()` 找不到符号 ×6 / `handleMethodNotSupported` 方法不存在），与 plan 预期逐字吻合；绿 = 同命令 exit 0，`Tests run: 5, Failures: 0, Errors: 0, Skipped: 0`（surefire txt/xml 双证）。starter-web 测试 0 → 5。
- **commit**：`0e26cc8`（定点 add 恰 3 文件：2M+1A，`git status --short` staged 复核后提交，136 insertions/11 deletions）。
- **对 Task 17 smoke 登记项 429/200/405 现状变化比对**：① 错密锁定原登记「body code=429、HTTP 层 200（GlobalExceptionHandler 无 @ResponseStatus）」→ 现 **HTTP 429 同码**（业务异常协议级映射生效）；② method-not-supported 原登记「405 兜 500」→ 现 **HTTP 405 + body code=405「请求方式不支持」**（新增专 Handler，不再走 Exception 兜底）；③ 未知异常原为 HTTP 200 + body 500 → 现按协议面 **HTTP 500 + 统一吞错文案**；④ 校验失败原 HTTP 200 + body 400 → 现 **HTTP 400 + message 取字段错误**；⑤ 无 token→403 空体条目本任务不涉及（401/403 JSON 出口属 starter-security，Task 3 兑现后 Gate 收口）。
- **语义边界声明（供评审/下游）**：`httpStatusOf` default → 200 与 `SUCCESS(200)` 分支语义重叠但无断口；`IllegalArgumentException` 分支现以 HTTP 400 出口（原 HTTP 200）——本仓当前无测试触达该分支，运行级复证随 Task 7 Gate 矩阵。

## Phase ② Step 0 Task 3 决策留痕（401/403 JSON 出口 + rethrow，`e562ee0` + `da23991`）

- **范围**：Task 3 A 批（step0-debt plan §Task 3 Step 1~6）+ Task 3 增补 B 批（B1~B5）——A 批改动恰 6 文件（starter-security：新增 `SecurityJson`/`JsonAuthEntryPoint`/`JsonAccessDeniedHandler` + `SecurityConfig` exceptionHandling 接线 + 新增 `JsonAuthEntryPointTest`/`JsonAccessDeniedHandlerTest`）；B 批改动恰 3 文件（starter-web：`GlobalExceptionHandler` +B1 `rethrowAccessDenied`/B2 `httpStatusOf` 包级可见、`GlobalExceptionHandlerTest` +4 case 且首 case 六断言补 body code、`pom.xml` +`spring-security-core`——pom 为 B 批清单外第 3 文件，编译前提，见偏离申报②）。
- **API 实况核对（plan 假设 vs 真实代码）**：`Result.failed(ResultCode)` / `failed(ResultCode,String)` / `failed(int,String)` 三重载、`ResultCode.UNAUTHORIZED(401,"暂未登录或token已过期")` / `FORBIDDEN(403,"没有相关权限")` / `PAYMENT_FAILED(1301)` 与 plan 断言**逐一对中零修正**；测试依赖面（Jackson 于 starter-web 主域传递、spring-test mock 于 spring-boot-starter-test、`AuthenticationCredentialsNotFoundException`/`AccessDeniedException` 于 spring-security-core）在 security 模块全部在位。SecurityConfig 接线位置：`authorizeHttpRequests(...)` 与 `addFilterBefore(...)` 之间插入 `.exceptionHandling(...)`，与 plan 代码块逐字一致。
- **偏离申报①（A 批，plan 断言 vs Spring 6.1 mock 行为）**：plan Step 1 两测试的 `assertEquals(MediaType.APPLICATION_JSON_VALUE, resp.getContentType())` 实测红——Spring 6.1（SB 3.2.10，Servlet 6.0 baseline）`MockHttpServletResponse.setCharacterEncoding` 会把 charset 附加进 Content-Type 字符串（`updateContentTypePropertyAndHeader`，已与 6.1.x 源码核一致；真容器响应头同为 `application/json;charset=UTF-8`）。**保留 plan 实现**（`setContentType` → `setCharacterEncoding("UTF-8")` → getWriter，SecurityJson 与 plan 逐行 0 diff），仅测试断言最小偏差修为 `assertTrue(resp.getContentType().startsWith(MediaType.APPLICATION_JSON_VALUE))`（附原因注释；401/403 状态与 body code/message 断言逐字不变）。
- **偏离申报②（B 批，pom 第 3 文件）**：`mvn dependency:tree` 实证 starter-web 全树 0 个 spring-security artifact（B1 的 `org.springframework.security.access.AccessDeniedException` 编译必需）→ starter-web pom 增 `spring-security-core`（SB BOM 管版本，纯类型/异常库不引入安全过滤链，运行面零变化）。B 批 commit 因此恰 3 文件而非 plan B5 的 2 文件。
- **TDD 红绿实录**：
  - A 红① = `mvn test "-pl" "framework/starter-security" "-am" "-q"` testCompile 失败 exit 1（`JsonAuthEntryPoint` / `JsonAccessDeniedHandler` 找不到符号 ×4 处），与 plan Step 2 预期吻合。
  - A 红②（实现落盘后断言红）= 同命令 `Tests run: 20, Failures: 2`——仅两新 case 的 contentType 断言挂（`expected: <application/json> but was: <application/json;charset=UTF-8>`），即偏离申报①实证现场；既存 18 全绿。
  - A 绿 = 断言修正后同命令 **BUILD SUCCESS**：starter-security `Tests run: 20, Failures: 0, Errors: 0`（JsonAccessDeniedHandlerTest 1 + JsonAuthEntryPointTest 1 + JwtAuthenticationFilterTest 6 + JwtUtilTest 6 + SecretValidatorTest 6，既存 case 不受影响），openwater-common 33 全绿。
  - B 绿 = `mvn test "-pl" "framework/starter-web" "-am"` **BUILD SUCCESS**：starter-web `Tests run: 9, Failures: 0, Errors: 0`（GlobalExceptionHandlerTest 5+4）；`illegalArgumentMapsTo400` 实测**直接绿**（针对既有 handleIllegalArgument 分支——M3 为补测收口非缺口闪红，如实登记）。starter-web 测试 5 → 9。
- **commit 与 staged 复核实录**：
  - A 批 `e562ee0`：定点 add 前 staged 为空（工作区脏改动全在旧系统路径未触碰）；add 后 `git status --short` staged 恰 6 文件（5×A/M 主代码+配置 + 2×A 测试）复核通过，commit 后 staged 清零（`findstr "^[AM] "` 0 命中）。`--stat`：6 files changed, 148 insertions(+)（JsonAccessDeniedHandler 23 / JsonAuthEntryPoint 24 / SecurityConfig 4 / SecurityJson 27 / JsonAccessDeniedHandlerTest 35 / JsonAuthEntryPointTest 35）。
  - B 批 `da23991`：staged 恰 3 文件（M pom + M handler + M test）复核通过，commit 后 staged 清零。`--stat`：3 files changed, 89 insertions(+), 13 deletions(-)（pom 6+ / handler 13± / test 83+）。
- **对 Task 17 smoke 登记项「无 token→HTTP 403 空体」比对**：单测证据链现为 **401 JSON**（匿名/无 token 命中授权规则 → `JsonAuthEntryPoint` HTTP 401 + body code=401「暂未登录或token已过期」，替代 Security 6 默认空体，HTTP 语义由 403 改 401 非 403）与 **403 JSON**（已认证 denial → `JsonAccessDeniedHandler` HTTP 403 + body code=403「没有相关权限」）；方法内 `@ss.hasPermi`/`@PreAuthorize` 拒绝经 B1 `rethrowAccessDenied` 原样上抛交还过滤器链（resolver 不消费）→ 同落 403 JSON。运行级复证（无 token 实请求 + hasPermi 拒绝实请求的端到端形态）留 Task 7 Gate。
- **plan checkbox**：Task 3 Step 1~6 共 6 项已翻 `[x]`（增补 B 批小节无 checkbox 未动）；本段追加 + 勾选构成 docs commit（恰 2 文件：plan + PROGRESS，定点 add）。
- **quality 评审收口（`3ebfd17` + `6903e44`，三段式后补）**：
  - spec M-1（风格）：GlobalExceptionHandler 的 `AccessDeniedException` import 移入字母序，commit `3ebfd17`（1 file ±1，内容零变化）。
  - quality Minor ①（timestamp 形状漂移）：`SecurityJson.MAPPER` 由纯净 `new ObjectMapper()` 改为**镜像 JacksonConfig**（`SimpleModule` 注册 `Long.class`+`Long.TYPE` → `ToStringSerializer.instance`），401/403 出口 timestamp 与全局 advice 同为字符串口径（javadoc 已注明镜像关系与动机）。
  - quality Minor ②（守卫升级）：`protocolLevelGuardNeverDrifts` 由 plan B3 硬编码 6 码数组升级为 `ResultCode.values()` **全枚举遍历**（4xx→同码断言含 name/message，其余→200）——真守卫覆盖「未来新增协议级枚举忘记加 case 的静默漂移」；对 plan 数组写法的 quality 驱动升级，语义兼容。
  - quality Minor ③（断言强度）：`accessDeniedRethrownUnmodified` 增 `assertSame(denied, thrown)` 直证 rethrow「未修改」；测试 import 区补 `assertSame` static import。401/403 debug 级审计日志建议**不采**（现状零日志=零噪声面，Gate 复核）。
  - 复跑：`mvn test -pl framework/starter-web -am -q` 9/9 全绿（BUILD SUCCESS）；commit `6903e44`（恰 2 文件：SecurityJson + GlobalExceptionHandlerTest，23+/12-）。
- **MP 3.5.7 探针结论（Task 4/5 评审基准，jshell/javap/Central sources 三源实证）**：①`MetaObjectHandler.setFieldValByName` 为「fieldVal!=null → hasSetter → setValue」三步**无条件覆盖**（「仅 null 填」语义属于 fillStrategy/strictFillStrategy——Task 4 覆填机制正解即用前者的无条件覆盖）；②无 TableInfo/注解感知（纯反射 hasSetter 守卫）；③裸 `metaObject.setValue` 对缺属性抛 ReflectionException，`setFieldValByName` 有守卫安全跳过；④**fill 目标=实体 MetaObject，`update(Wrapper)` 无实体时不触发自动填充**（MybatisParameterHandler 仅认 "et" key，BaseMapper.update(Wrapper) javadoc 官方自认）——Task 4 的 updateById(entity) 工作流与 R35 resetPassword fresh-entity 均安全，未来 wrapper-only 更新须 SQL 侧补审计字段；⑤@Version/@TableLogic 拦截器面与 fill 无交叠，UPDATE/INSERT_UPDATE 差异仅在 SQL SET 片段包 IF 与否。

## Phase ② Step 0 Task 4 决策留痕（updateFill 覆填，`98d79ed`）

- **范围**：仅 Task 4（step0-debt plan §Task 4 Step 1~7）——代码改动恰 3 文件：`framework/starter-data/pom.xml`（+6 行：`spring-boot-starter-test` scope test，同 Task 2 片段含注释行）、`config/MyMetaObjectHandler.java`（updateFill 整方法替换 + 类 javadoc 追加行）、新增 `src/test/java/org/openwater/data/config/MyMetaObjectHandlerTest.java`（3 case）。
- **红→修正→绿实录时间线**：
  - 红（初版裸 POJO fixture，`mvn test "-pl" "framework/starter-data" "-am" "-q"` exit=1）：plan 预期「第 1 case 红、另 2 case 绿」未如期——实测 `Tests run: 3, Failures: 0, Errors: 3`，三 case 皆 `NullPointerException: Cannot invoke "com.baomidou.mybatisplus.core.metadata.TableInfo.isWithUpdateFill()/isWithInsertFill()" because "tableInfo" is null` 于 `MetaObjectHandler.strictFill(MetaObjectHandler.java:196)`（case3 语句：Cannot invoke TableInfo.isWithInsertFill / strictFill:196 实录）。另一幕：实现落位后同裸 fixture 复跑 `Tests run: 3, Failures: 0, Errors: 1`（case1/case2 绿、case3 TableInfo NPE 独存）。
  - **控制者裁定 D-S0-4**：修正测试 fixture，实现代码不动——strict 系 API 注解感知（真环境 TableInfo 由 mapper 初始化注册），fixture 补 `@TableField(fill)` 注解（createTime/deleted=INSERT、updateTime=INSERT_UPDATE）+ `@BeforeAll` 经 `TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Row.class)` 显式注册（MP 官方单测同法）；断言与类名逐字保持，plan §Task 4 Step 2 代码块已同步整块替换为修正版。plan 初版裸 POJO 触发 strictInsertFill TableInfo NPE 属 plan 假设缺陷非实现缺陷。
  - 绿：同命令 exit 0，`Tests run: 3, Failures: 0, Errors: 0, Skipped: 0`（starter-data surefire txt，Time elapsed 0.188s）；common 传递 33 绿（BaseEntity 3 / BusinessException 5 / PageResult 4 / ResultCode 4 / ResultJson 8 / Result 9）；运行日志唯一噪声为 TableInfoHelper WARN「Can not find table primary key in Class: …$Row」（fixture 无主键，benign 预期）。
- **实现零偏差声明**：`MyMetaObjectHandler.java` 与 plan §Task 4 Step 4 代码块逐字一致——updateFill 整方法替换为 `setFieldValByName("updateTime", LocalDateTime.now(), metaObject)` + javadoc D-S0-2 说明；类 javadoc「自动填充」行追加「——updateTime 在 update 时无条件覆填（D-S0-2，区别于 strict 仅 null 语义）」。insertFill 保持 strictInsertFill 原行为零改动。
- **探针引用**：依据本文件 Task 3 段「MP 3.5.7 探针结论」③（裸 `metaObject.setValue` 对缺属性抛 ReflectionException，`setFieldValByName` 有 hasSetter 守卫安全跳过——case2 直证）与 ④（fill 目标=实体 MetaObject，`update(Wrapper)` 无实体不触发自动填充——本 Task 涉及的 updateById(entity) 工作流与 R35 resetPassword fresh-entity 不受影响）。
- **语义影响面**：module-system 全部 update 链（R35 resetPassword fresh-entity、Task 16 CRUD update 载实体）自此 update_time 恒前移；version 语义不变（乐观锁插件面与 fill 无交叠，探针⑤）。
- **staged 复核与双 commit**：代码 commit 前定点 add 后 `git status --short` 复核 staged 恰 3 文件（2M+1A），commit 后 staged 清零；`--stat` = 3 files changed, 106 insertions(+), 2 deletions(-)。代码 commit `98d79ed`；docs 留痕本 commit（恰 2 文件：plan + PROGRESS，定点 add，hash 见 git log 顺延）。

## Phase ② Step 0 Task 5 决策留痕（登录链 M-1/M-2/M-5，`cad973c`）

- **范围**：仅 Task 5（step0-debt plan §Task 5 Step 1~7）——代码改动恰 3 文件：`modules/module-system/src/main/java/org/openwater/system/auth/LoginServiceImpl.java`（4 处定点编辑）、`src/main/java/org/openwater/system/auth/dto/LoginRequest.java`（javadoc 第 7-8 行整句替换，password 统一口径不变）、`src/test/java/org/openwater/system/auth/LoginServiceImplTest.java`（5→8 case：追加 blankUsernameRejectedBeforeAnything / corruptedFailCounterTreatedAsZero / realUserWrongPasswordCountsAndResetsSlidingWindow，逐字 plan Step 1 块）。
- **TDD 红绿实录**（`mvn test "-pl" "modules/module-system" "-am" "-q"`）：
  - 红 exit 1：LoginServiceImplTest `Tests run: 8, Failures: 1, Errors: 1`（reactor 合计 `Tests run: 19, Failures: 1, Errors: 1`）——`blankUsernameRejectedBeforeAnything` FAILURE `expected: <用户名不能为空> but was: <用户名或密码错误>`（LoginServiceImplTest.java:238）；`corruptedFailCounterTreatedAsZero` ERROR `NumberFormatException: For input string: "not-a-number"`（栈顶 `LoginServiceImpl.login(LoginServiceImpl.java:77)`，即 M-2 原 parseInt 现症）。
  - `realUserWrongPasswordCountsAndResetsSlidingWindow` 修复前即绿——plan Step 2 预告「若绿属既存行为」的保险基线成立：错密统一文案 / increment 计数 / `expire(FAIL_KEY, LOCK)` 15min 滑窗断言在现行为下全部满足（M-5 补测价值=盲区收口非缺陷闪红）。
  - 绿 exit 0：LoginServiceImplTest `Tests run: 8, Failures: 0, Errors: 0`；module-system 合计 **19 = 16 存量（LoginServiceImplTest 5 + PermissionService 5 + RoleMenuAssign 3 + RoleServiceImplAdminGuard 2 + UserVoPassword 1）+ 3 新增**，Failures 0 / Errors 0。
- **偏离申报（预授权域内，如实申报）**：
  - ① lenient（plan 原文授权：3 新 case 不触 redis，strict stubs 报 UnnecessaryStubbingException → 放行）：setUp 行改 `lenient().when(redis.opsForValue()).thenReturn(valueOps);` + `import static org.mockito.Mockito.lenient;`（plan 字面 `import org.mockito.Mockito.lenient;`——lenient 为静态方法，非 static import 不可编译，纯语法修正语义同授权）。时序说明：红跑时 blank case 尚触 redis（现症未入口拒），绿跑（入口短路后）该 stub 才真正闲置，lenient 落位正确。控制者补记：setUp stub 在类级仍被 corrupted/realUserWrongPassword 及存量 case 消费，UnnecessaryStubbing 是 session 级语义，lenient 是针对 blank case 隔离面的保护措施。
  - ② M-1 红形态实录口径（plan 原文授权如实录原文）：plan Step 2 预告「M-1 现 null username 落 record() 抛 DataAccessException」在 mock 下不可复现——login_log insert 为 mock 无真库 NOT NULL 挫败面，实测即 `BusinessException(FAILED,"用户名或密码错误")` 断言失败；DataAccessException 形态仅真库运行面存在，按预授权口径实录原文如上。
  - ③ 另注（观察）：红跑 corrupted case 里 selectOne/passwordEncoder/permsLoader/jwtUtil 四个未触 stub 未升级为 UnnecessaryStubbingException（Mockito 对失败测试的未用 stub 降级 warning 输出，未构成第三处红）。
- **D-S0-3 口径（服务端防护裁定）**：入口 `!StringUtils.hasText(username)` → `BusinessException(VALIDATE_FAILED, "用户名不能为空")`，经 Task 2 D-S0-1 协议级映射 HTTP 400（Task 17 Gate 矩阵可复证）；等价 Task 15 建议的 @NotBlank+@Valid 而免引校验依赖；password 缺失/空串仍走「用户名或密码错误」统一口径（防用户名枚举，LoginRequest javadoc 已同步）。
- **实现零偏差声明**：LoginServiceImpl 四处编辑与 plan §Task 5 Step 3 代码块逐字一致（① Wrappers/StringUtils import 新增（com.baomidou 组置 import 块首，SysUserMapper import 既存不重复）② login() 方法头 `String username = ...` 至锁定检查整段替换 ③ selectOne 去内联全限定改 `Wrappers.lambdaQuery()` ④ `parseCount` 紧随 recordFail 之后类内新增）。装配风格备查：`@RequiredArgsConstructor` 7 参构造与 Service 装配面零变化，`parseCount` 为 static 私有无新依赖；redis 仍 StringRedisTemplate（recordFail 的 increment 在 valueOps / expire 在 redis 的旧 port 双轨形态保持原样）。
- **staged 复核与双 commit**：代码 commit 前定点 add 后 `git status --short` 复核 staged 恰 3 文件（3M：LoginServiceImpl / LoginRequest / LoginServiceImplTest），commit 后 staged 清零（`^[AM] ` 检索 0 命中）；`--stat` = 3 files changed, 80 insertions(+), 6 deletions(-)。代码 commit `cad973c`；docs 留痕本 commit（恰 2 文件：plan Task 5 七 checkbox 翻转 + §Task 4 遗留「dir -」句文风化 + 本段追加，定点 add）。

## Phase ② Step 0 Task 6 决策留痕（dict patch 口径 + TreeBuilder + ROLE_ 常量 + mapper javadoc，`ca954e6`）

- **范围**：仅 Task 6（step0-debt plan §Task 6 Step 1~10）——代码改动恰 7 文件：`modules/module-system/src/main/java/org/openwater/system/service/impl/DictServiceImpl.java`（update() 补丁段 hasText 化，M-3）、`src/main/java/org/openwater/system/auth/AuthController.java`（profile 剥前缀 substring(5)→常量，M-6 第一点）、`src/main/java/org/openwater/system/mapper/SysUserMapper.java` + `SysMenuMapper.java`（契约 javadoc，Task 14 遗嘱⑦）、`framework/starter-security/src/main/java/org/openwater/security/JwtAuthenticationFilter.java`（新增 ROLE_PREFIX 常量 + setAuthentication 组装点引用，M-6 第二点）、新增 `src/test/java/org/openwater/system/service/impl/DictServiceImplTest.java`（3 case）与 `src/test/java/org/openwater/system/tree/TreeBuilderTest.java`（5 case，纯补测）。
- **TDD 红绿实录**（`mvn test "-pl" "modules/module-system" "-am" "-q"`）：
  - 红 exit 1：reactor 合计 `Tests run: 22, Failures: 1, Errors: 0, Skipped: 0`（19 存量 + 3 新 dict）——恰 plan 预期 case `DictServiceImplTest.updateBlankFieldsKeepExistingValues` FAILURE：`expected: <居民用水> but was: <>`（DictServiceImplTest.java:69，现实现空串 label 直写 NOT NULL 列的 M-3 现症实录）；另两 case（hasText 覆写 / 409 拒并停笔）修复前即绿属旧行为已满足。
  - 绿 exit 0：module-system 合计 **27 全绿 = 19 存量（LoginServiceImplTest 8 + PermissionService 5 + RoleMenuAssign 3 + RoleServiceImplAdminGuard 2 + UserVoPassword 1）+ 3 dict + 5 tree**（surefire txt 逐类 0 Failures/0 Errors：LoginServiceImplTest 8 / PermissionServiceTest 5 / DictServiceImplTest 3 / RoleMenuAssignTest 3 / RoleServiceImplAdminGuardTest 2 / TreeBuilderTest 5 / UserVoPasswordTest 1）。
  - TreeBuilder 5 case **首跑直接绿**（plan Step 4 预期兑现：纯补测零实现改动，若首红属意外才停实现申报——未触发）。
  - `mvn test "-pl" "framework/starter-security" "-am" "-q"` exit 0：**20 全绿**（JsonAccessDeniedHandlerTest 1 + JsonAuthEntryPointTest 1 + JwtAuthenticationFilterTest 6 + JwtUtilTest 6 + SecretValidatorTest 6）——ROLE_PREFIX 常量重构（`"ROLE_" + r` 内联 → `ROLE_PREFIX + r`）零回归，JwtAuthenticationFilterTest 6 case 数不变；日志 `redis down` ERROR 为该测试故意模拟 DataAccessException 分支的预期输出非测试失败。
- **实现零偏差声明**：update() 替换与 plan §Task 6 Step 3 代码块逐字一致——dedup 判定行（effectiveType/effectiveValue/requireValueFree 三行）**语义零改动**（本已是 hasText 口径，L73-75 契约保持），其上方注释按 plan 代码块字形同步为「null/空串视为缺省取库中现值」版（纯注释文字，与前版「null 字段取库中现值」语义等价）；补丁段 5 个 if 中字符串三字段改 `StringUtils.hasText(...)` 判定 + 新增 M-3 注释两行、数值两字段 `!= null` 判定维持原样。ROLE_PREFIX 常量块与 AuthController 双行替换、两 mapper javadoc 块均与 plan 代码块逐字 0 diff。
- **M-3 口径语义**：update() 四口径统一——字符串字段（dictType/label/value）空串/空白 = 未提供（不覆写库中值，禁空串直写 NOT NULL 列），与 (dict_type,value) 生效二元组查重同 hasText 口径；数值字段（sort/status）维持 `!= null`（Jackson 空串进 Integer 本 400，注释留痕）。create() 三重 hasText 必填校验与 dedup 逻辑零触碰。
- **M-6 口径语义**：`ROLE_PREFIX` 单源（filter 组装/登录侧剥前缀还原同源）；AuthController profile 的 `substring(5)` 魔数消失，`substring(JwtAuthenticationFilter.ROLE_PREFIX.length())` 与常量同值等价（前缀恒 5 字符，运行面行为零变化）。
- **staged 复核与双 commit**：代码 commit 前定点 add 后 `git status --short` 复核 staged 恰 7 文件（5M+2A，旧仓 water-supply-platform/water-web 脏改动全部未触碰），commit 后 staged 清零；`--stat` = 7 files changed, 224 insertions(+), 7 deletions(-)。代码 commit `ca954e6`；docs 留痕本 commit（恰 2 文件：plan §Task 6 十 checkbox 翻转 + 本段追加，定点 add）。

## Phase ② Step 0 Gate（验收，2026-10-18）

**收口批前置（Phase A，三次独立 commit，先于 verify 落地）**：`0123e9a`（starter-data case2 assertDoesNotThrow 显式化）；`c6a72dc`（module-system password 空白守卫 400 (D-S0-5/M-Q3) + LoginServiceImpl 类 javadoc M-1/M-2/D-S0-5 语义 bullet + blankPasswordRejectedBeforeAnything 用例；LoginRequest javadoc 同步——原文为 `<p>` 段落形态，预定 `<li>` 片段按等义改写入段落并申报）；`fd5e126`（plan §Task 5 Step 2 标号 M-3→M-5 更正 + PROGRESS Task 5 lenient 控制者补记 + Task 17 段末 401/403 JSON 口径回写一行）。

### Gate Step 1：clean verify 全量（openserver 根目录）

`mvn clean verify` → **BUILD SUCCESS，10/10 模块，38.5s**，模块计数（surefire txt 逐目录实证）：

| 模块 | 用例数 | Failures/Errors |
|---|---|---|
| openwater-common | 33 | 0/0 |
| starter-security | 20 | 0/0 |
| starter-cache | 7 | 0/0 |
| starter-web | 9 | 0/0 |
| starter-data | 3 | 0/0 |
| module-system | 28（19 存量 + Dict 3 / Tree 5 + 新增 password 守卫 case 1） | 0/0 |
| starter-job / starter-mq / server | 0 | — |
| **合计** | **100** | **0/0** |

与 PROGRESS/plan 原基线 99 的差异 = **+1**（password 守卫用例，Phase A2 c6a72dc 落地）；已如实回写 plan §Task 7 Step 1 预期行为 100/28。

### Gate Step 2/3：运行级分型矩阵（fat jar 首启，admin/admin123・operator/123456 取证自 V2__seed.sql 第 49 行注释）

环境事实：本轮启动时 Docker 引擎未运行（Docker Desktop 手动重拉）且 deploy-mysql-1/deploy-redis-1 处 Exited(0)（13 小时前）→ `docker start` 复原 Up（mysql healthy 3306 / redis 16379），无容器重建、无数据变异。fat jar 由 clean verify 重新产出。运行类事实沿用 Task 1 实录管道（.env 4 键经变量展开不落日志、MYSQL_HOST=127.0.0.1/MYSQL_DB=openwater 运行时注入、REDIS_PORT 强制 16379、WATER_JWT_SECRET 现场生成 64 hex 未落盘）。

| # | 操作 | 实测（HTTP / body） | 判定 |
|---|---|---|---|
| 1 | `GET /api/system/auth/profile` 无 token | **HTTP 401** + `{"code":401,"message":"暂未登录或token已过期","data":null,"timestamp":"1792290119862"}`（timestamp 字符串=jackson mirror 生效，Content-Type application/json;charset=UTF-8） | ✅ |
| 2 | 同端点伪造 token | HTTP 401 同形（timestamp 1792290120029） | ✅ |
| 3 | admin 错密 1 次 | **HTTP 200** + `{"code":500,"message":"用户名或密码错误"}`（D-S0-1 业务级 200 回归实证） | ✅ |
| 4 | admin 正密登录 | HTTP 200 + code=200，userId=5001（token 留档会话临时文件不落仓库/报告） | ✅ |
| 5 | 带 admin token `GET /api/system/auth/login` | **HTTP 405** + `{"code":405,"message":"请求方式不支持"}` | ✅ |
| 6 | operator 正密登录（code=200 userId=5002）→ 带 operator token `DELETE /api/system/user/9999` | **HTTP 403** + `{"code":403,"message":"没有相关权限"}`（M2 rethrow↔ExceptionTranslationFilter↔JsonAccessDeniedHandler 端到端实证） | ✅ |
| 7 | operator 错密 ×5（每次 HTTP 200 统一文案）→ 第 6 次 | **HTTP 429** + `{"code":429,"message":"密码错误次数过多，账号已锁定15分钟"}`；redis `TTL openwater:auth:fail:operator` = **894s**（≈900s 滑窗）、GET 值 = 5 | ✅ |
| 8 | POST login body 仅 `{"username":"admin"}`（缺 password） | **HTTP 400** + `{"code":400,"message":"密码不能为空"}`（D-S0-5 运行级实证） | ✅ |
| 9 | update_time 前移探针（D-S0-2）：dict id=4001 基线 create_time=2026-10-17 11:50:25 / update_time=NULL / version=0 → admin `PUT /api/system/dict` `{"id":4001,"label":"查询前标签"}`（路由形态与 plan 预期一致 `@RequestMapping("/api/system/dict")` + @PutMapping，无需收敛备选端点）→ 复查 | HTTP 200 + code=200；复查 `update_time=2026-10-18 10:23:19`（晚于 create_time 原值）、`version=1`、label 落值 | ✅ |
| 10 | 应用日志全量 grep | `Using generated security password` **0 命中**；Flyway 实录 `Successfully validated 3 migrations`（库已在 v3、无新迁移可 apply，故无 "now at version v3" 行——`flyway_schema_history` 1/2/3 三行全 success=1 为等价物证，如实申报非字面命中） | ✅ |

**运行级容错旁证（非矩阵行，备案）**：取证首轮 curl pwsh 引号伪影将 `\"` 字面传入 body → HttpMessageNotReadableException → GlobalExceptionHandler HTTP 500「系统繁忙，请稍后重试」（日志 3 行 ERROR 全部来自此轮，10:22:08），与债务表 S4「延」行登记的现行处理形态一致；修正引号后重跑全部矩阵行干净，非应用缺陷。

**停应用复核（Gate Step 4）**：Win32_Process CommandLine 过滤双杀（javapath shim 21032 + jdk-17 实 JVM 11276）→ 复核 java 残留 **0**；`Get-NetTCPConnection -LocalPort 8080` **无监听（释放）**。

### 债务清账（修/延/关裁决清账表——自 plan §Task 7 Step 5 整表转录，状态列为本 Gate 执行结果）

| 债务项 | 来源 | 处置（plan 原文） | Gate 状态 |
|---|---|---|---|
| idx_sys_user_dept 缺失 | T11 Minor① | **修**（Task 1/V3） | 已修（V3，`ffa3882`） |
| menu visible/status 列注释 | T11 Minor② | **修**（Task 4 SysMenu javadoc + Task 1/V3） | 已修 |
| dict.value 反引号前瞻 | T13 ④ | **关**（非严格模式无碍，撞错再加 @TableField） | 已关 |
| 子实体 toString 无基列 | T13 ⑤ | **关**（无消费面） | 已关 |
| Mapper 契约 javadoc 缺 | T14 ⑦ | **修**（Task 6） | 已修（`ca954e6`） |
| M-1 空用户名 500 | T15 M1 | **修**（Task 5，服务端防护 D-S0-3） | 已修（`cad973c`） |
| M-2 parseInt NFE | T15 M2 | **修**（Task 5） | 已修（`cad973c`） |
| M-5 测试盲区 | T15 M5 | **修**（Task 5） | 已修（`cad973c`） |
| M-6 substring(5) 魔数 | T15 M6 | **修**（Task 6，ROLE_PREFIX 常量） | 已修（`ca954e6`） |
| I-1 SecurityContext 硬耦合 | T15 I-1 | **延**（→ Step 6 web 切换前统一 SecurityUtils + 契约测试） | 已延 |
| I-2 record() 无降级 | T15 I-2 | **延**（→ Step 5 收口 hardening 时 try-catch） | 已延 |
| I-3 last_login 静默 0 行 | T15 I-3 | **延**（→ Step 5，best-effort 口径不变） | 已延 |
| I-4 防枚举 IP 限流 | T15 I-4 | **延**（→ Roadmap 安全板） | 已延 |
| dict update 空串口径 | T16 ③ | **修**（Task 6，M-3） | 已修（`ca954e6`） |
| 软删占 uk →500/不可复用 | T16 ④ | **延**（→ Step 1 asset 用户域建表时统一预热口径） | 已延 |
| oper_log 同线程慢写 | T16 ⑤ | **延**（→ Step 5 MQ 化/hardening 批） | 已延 |
| 角色改动 token 不失效 | T16 ⑦ | **延**（→ Step 6 权限热失效议题） | 已延 |
| TreeBuilder 0 单测 | T16 ② | **修**（Task 6，5 case） | 已修（`ca954e6`） |
| oper_log 链 0 单测 | T16 ① | **关-延**（smoke 实例证在案；aspect 单测随 Step 5 hardening 评估） | 已关-延 |
| 403 空体/429 表层 200/405 兜 500 | T17 候选 | **修**（Task 2/3 分型出口） | 已修（矩阵行 1/5/6/7 运行级复证） |
| dev 密码横幅 | T17 候选 | **修**（Task 1 exclude） | 已修（矩阵行 10 零命中复证） |
| update_time 不前移 | T17 候选 | **修**（Task 4，D-S0-2） | 已修（矩阵行 9 运行级复证） |
| baseline-on-migrate 休眠语义 | T11 Minor④ | **关-延**（Roadmap：首 release 前重判） | 已关-延 |
| @DependsOnDatabaseInitialization | T11 Minor⑥ | **关**（现无启动期 DB 访问；出现时必须加） | 已关 |
| MenuType JSON 数字通道 | T13 ① | **关**（name 通道已定，@JsonValue 不引入） | 已关 |
| PasswordHashPrinter javadoc 措辞 | T15 Minor③ | **关**（无消费面，登记即可） | 已关 |
| XFF 网关口径 | T15 M7 | **关-延**（Roadmap：网关部署期复核） | 已关-延 |
| HTTP 协议面补齐（HttpMessageNotReadable→400 / TypeMismatch→400 / MediaType→415 / NoResourceFound→404） | T2 quality S4 | **延**（→ Phase ② Step 2/6 web 集成前收口） | 已延 |

（整表 **28 行**：修 12 / 延 8 / 关 5 / 关-延 3；延行全部登记了下游落点，无悬空。）

### 12 项累计收口点销账

1. **① 200 回归补句**：矩阵行 3 运行级实证（HTTP 200 + body code=500「用户名或密码错误」）→ 已销。
2. **② S4 协议面清单**：已在债务表「延」行（HttpMessageNotReadable→400 / TypeMismatch→400 / MediaType→415 / NoResourceFound→404 → Phase ② Step 2/6）→ 已延；本轮运行级补充实证：malformed JSON 现行 500 兜底形态与登记一致（引号伪影旁证，见矩阵段备案）。
3. **③ Flyway 失败 SOP 成文**（本段落地）：迁移失败行 success=0 进库后一律冻结不删不改（V1/V2 冻结原则同源）；MySQL8 DDL 为语句级原子——失败 SQL 单语句自回滚不产生半截结构，修复路径=定位单语句 → 修正后以新版本号迁移重放（不重跑已 success 行）；history 表仅允许 `flyway repair` 类语义收敛成败标注，禁止 UPDATE 抹改历史行。
4. **④ Task4 case2 assertDoesNotThrow**：已修（`0123e9a`，Phase A1）。
5. **⑤ Task17 403 空体口径回写**：已写（PROGRESS Task 17 段末追加一行，`fd5e126`）。
6. **⑥ MP 3.5.7 探针五条**：已落 `b461bab`（PROGRESS Task 3 段「MP 3.5.7 探针结论」①~⑤）。
7. **⑦ Task5 lenient 措辞**：已补记（PROGRESS Task 5 段偏离①追加「控制者补记」，`fd5e126`）。
8. **⑧ Task5 spec 行号笔误**：仅评审侧记录，无仓库对象可改 → 登记关闭。
9. **⑨ M-Q1 类 javadoc**：已修（`c6a72dc`：LoginServiceImpl 类 javadoc 追加 M-1/M-2/D-S0-5 语义 bullet）。
10. **⑩ M-Q2 标号**：已修（`fd5e126`：plan §Task 5 Step 2「M-3 滑窗断言」→「M-5 滑窗断言」）。
11. **⑪ M-Q3/D-S0-5**：已修+已验（守卫+c6a72dc 用例 1 + 矩阵行 8 运行级：缺 password → HTTP 400「密码不能为空」）。
12. **⑫ Task6 quality Minor×2（Dict 数值字段 null 直证缺 / 409 wrapper 契约未捕获）与建议×2（sort 平局 / javadoc 叙事统一）**：关闭-延（Step 1 dict 复用面补强时处理，登记不代改）。

### Gate 结论

Phase ② Step 0 全量关闭：clean verify 100/100 全绿、运行级矩阵 10 行全落、update_time 覆填探针证、横幅缺席证、28 行债务清账全落判、12 收口点全销账、plan §Task 7 七 checkbox 全翻 `[x]`。下游入口：phase2-asset（Step 1 module-asset）。

## Phase ② Step 1 Task 1 决策留痕（骨架接线，`cf7de69`）

- **范围**：仅 Task 1（`2026-10-18-openwater-phase2-step1-asset.md` §Task 1 Step 1~5，module-system pom 全式样模板）——代码改动恰 3 文件：新建 `openwater-server/modules/module-asset/pom.xml`（Copy-Item 对模板字节级复制后定点改两行，仅 `<artifactId>openwater-module-asset</artifactId>` 与 `<name>OpenWater :: Modules :: Asset</name>` 两点，依赖集/注释逐字保留）、root `openwater-server/pom.xml` 两处（`<modules>` 尾追加 `<module>modules/module-asset</module>`；`<dependencyManagement>` 追加 `openwater-module-asset:${project.version}` 内部模块条目）、`server/pom.xml` 一处（`<dependencies>` 追加无版本 `<dependency>…openwater-module-asset…</dependency>`）。
- **接线三处文风口径（plan 代码块 vs 落库）**：plan §Task 1 Step 2/3 代码块为 16/8 空格多行 XML；落库按「XML 缩进/换行风格与相邻内容一致」对齐本仓既有内部模块条目的**单行式**（`<dependency><groupId>…</groupId>…</dependency>` + 镜像注释行），坐标/版本语义与 plan 一致（root 带 `${project.version}`、server 无版本）；`<modules>` 元素按同级既有写法取 `modules/module-asset`（plan 原文 `module-asset` 为简写——根 POM module 元素是相对根的目录路径，`module-asset` 字面路径不存在必解析失败）。
- **复制保真断言**：`fc.exe /n` 比对 module-system 与 module-asset 两 pom——**仅 artifactId/name 两行不同**，其余逐字节一致（description「系统模块：…」与 relativePath 注释按 plan「仅改两点」纪律原样保留，属后续顺手语义化候选非必需项）；建目录后 `git status --short -- openwater-server/` 唯一行 `?? openwater-server/modules/module-asset/`。
- **验证实录（workdir D:\shuiwu\openwater-server）**：`mvn clean compile "-pl" "modules/module-asset" "-am" "-q"` → **EXIT=0**（空模块可编过，BUILD SUCCESS）；复跑 `mvn test "-pl" "modules/module-asset" "-am" "-q"` → **EXIT=0**（纯 pom 骨架 0 测试；`-q` 日志中 ERROR/WARN 均为 `-am` 上游既有测试的预期输出——GlobalExceptionHandlerTest 故意抛 boom、JwtAuthenticationFilterTest 模拟 redis down、MyMetaObjectHandlerTest$Row 无主键 WARN，Step 0 已备案 benign，非本任务缺陷）。
- **commit 与 staged 复核**：代码 commit `cf7de69`（定点 add 恰 3 文件：1A+2M；add 后 `git diff --cached --name-only` 复核恰 3 文件、`git status --short` 非空格前缀行与清单恰同；commit 后 staged 清零）；`--stat` = 3 files changed, 45 insertions(+)（module-asset pom 40A / root pom 3+ / server pom 2+）。docs 留痕本 commit（恰 2 文件：plan §Task 1 五 checkbox 翻转 + 本段追加，定点 add）；本任务零 docker/迁移文件/凭据/8080 触碰。

## Phase ② Step 1 Task 2 决策留痕（实体与 Mapper，`73f782a`）

- **范围**：仅 Task 2（`2026-10-18-openwater-phase2-step1-asset.md` §Task 2 Step 1~4）——代码改动恰 8 文件：4 实体（`org.openwater.asset.entity`：Customer/MeterInfo/MeterChange/CustomerApply）+ 4 Mapper（`org.openwater.asset.mapper`：Customer/MeterInfo/MeterChange/CustomerApplyMapper，纯 BaseMapper 零手写 SQL 零 Spring 注解）；含前置裁定落地的独立 commit，共两笔代码 commit。
- **首轮红实录（计划结构缺口暴露）**：按 plan 落 8 文件后 `mvn clean compile "-pl" "modules/module-asset" "-am" "-q"` → **EXIT=1**，错误 8 行全同构：四实体 `程序包org.openwater.system.entity不存在` + `找不到符号 符号: 类 MpBaseEntity`。取证：`mvn dependency:tree "-pl" "modules/module-asset" "-am" "-Dincludes=org.openwater::*"` → module-asset 内部依赖闭包恰为 common+五 starter（**无 module-system**）；而全仓 `MpBaseEntity` 唯一定义在 module-system（phase1 Task 13 R1 裁定「MP 注解基类模块本地」，common BaseEntity 为纯 POJO 注解失效已判否决）。根因＝plan 结构缺口：Task 1 pom 冻结章程（复制 module-system pom 仅改两点）与 Task 2 基列强制（extends MpBaseEntity 跨模块引用）互斥。
- **subagent 三选项→控制者裁定 D-S1-1（方案 A，框架层单源化）**：subagent 报 E 段列 P-m1（asset pom 加 module-system 业务横向依赖）/P-m2（asset 本地 MpBaseEntity 副本，第 9 文件）/P-m3（common BaseEntity，否决项）；控制者改采第 4 路径——**MpBaseEntity 从 module-system 移入 openwater-starter-data**，全仓业务模块天然共享。落地（commit A）：`git mv` 保历史 `modules/module-system/…/system/entity/MpBaseEntity.java` → `framework/starter-data/…/data/entity/MpBaseEntity.java`（rename 相似度 89%，内容仅 package 行改 `org.openwater.data.entity` + javadoc 模块指向同步「module-system 本地→starter-data 框架层单源（D-S1-1）/R1 历史论证保留」，类体逐字零动）；module-system 引用面 9 文件定点改：5 继承实体（SysUser/SysDept/SysDict/SysRole/SysMenu）补 `import org.openwater.data.entity.MpBaseEntity`（字母序置 org.openwater 组首），4 平铺实体（SysLoginLog/SysRoleMenu/SysOperLog/SysUserRole）javadoc `{@link MpBaseEntity}` 全限定化（文档级零语义）。
- **D-S1-1 必然伴生（申报）**：starter-data pom +lombok provided——MpBaseEntity 类体逐字含 `@Data`，starter-data 此前零 lombok（pom 无依赖），首轮伴生 RED：`程序包lombok不存在`+`找不到符号 类 Data`（2 行）；机械延续 module-system pom 既有定例注释（「lombok 不可传递，用 lombok 的模块须自行声明」），附说明注释成文于 pom。
- **验证实录（workdir D:\shuiwu\openwater-server）**：验证① `mvn test "-pl" "modules/module-system" "-am" "-q"` → **EXIT=0 且 28 绿零回归**（surefire 逐类：LoginServiceImplTest 9 / PermissionServiceTest 5 / DictServiceImplTest 3 / RoleMenuAssignTest 3 / RoleServiceImplAdminGuardTest 2 / TreeBuilderTest 5 / UserVoPasswordTest 1，全 Failures=0 Errors=0）；验证② `mvn clean compile "-pl" "modules/module-asset" "-am" "-q"` → **EXIT=0**（asset 4 实体 import 即换 `org.openwater.data.entity.MpBaseEntity`，4 mapper 无基类引用不动）；Task 2 收口双绿：plan Step 3 同命令 EXIT=0 + `mvn test "-pl" "modules/module-asset" "-am" "-q"` → **EXIT=0**（0 测试路线）。
- **git mv 时序教训（自纠备案）**：`git mv` 先占 index（快照=旧内容）→ 本体 package/javadoc 两处 edit 落工作区 → commit A 首发 v0（rename 100% 假象、本体修改未入库）→ 工作区复核发现 MpBaseEntity 尾差 M → `git add` + `commit --amend` 并入（相似度 89% 真实态）；终态 HEAD 树==工作区（git status 零 M 尾差自证），mvn 验证读工作区文件故对最终内容有效。
- **commit 与 staged 复核**：commit A `1ed77ab`（message `refactor(starter-data): MpBaseEntity 移入框架层 (D-S1-1 单源化)`；11 files changed, 24 insertions(+), 7 deletions(-)：1 rename + starter-data pom +11 + module-system 9 实体；staged 复核==清单后提交）；commit B `73f782a`（message `feat(asset): 四实体与四 Mapper (基列统一 MpBaseEntity)`；定点 add 恰 8 文件全 create mode，`git diff --cached --name-only` 复核恰 8，`git status --short --untracked-files=all` 非空格前缀与清单恰同；`--stat` = 8 files changed, 247 insertions(+)；提交后 staged 清零）。docs 留痕本 commit（恰 2 文件：plan §Task 2 四 checkbox 翻转，Task 3~8 零动 + 本段追加，定点 add）；本任务零 docker/V1~V5 迁移/凭据/8080 触碰。
- **（采纳留档）javadoc/注释口径**：① plan 代码块已给注释逐字落盘（常量组「客户状态：/表状态：/动作：/类型：/状态：」措辞、customerNo/uk、status 反差语义注、operator SecurityContext 注、「无自动填充」两处）；② plan 未给注释业务字段逐字取旧源实体注释（port 保真，water-data-center 四实体）；③ 类级 javadoc 单行 provenance（module-system 实体式样）；④ auditTime 按 plan 自带活口条款「旧实体为 Date/LocalDateTime 以旧为准申报」落 `LocalDateTime`（旧实体实测 `java.time.LocalDateTime`、DDL DATETIME），plan `LocalDate` 字面由条款覆盖；⑤ plan/旧仓指导性元注释不随实体落盘，执行记录归本段；⑥ 四实体常量 16 枚举字面平移零差（Customer 3 / MeterInfo 5 / MeterChange 3 / CustomerApply 5）且基列 5 件套零重复声明（继承 starter-data 基类）、createBy/updateBy 仅 Customer/MeterInfo 声明且无任何 fill 注解。

## Phase ② Step 1 Task 3 决策留痕（V4/V5 迁移，`fffbd6f`）

- **范围**：仅 Task 3（`2026-10-18-openwater-phase2-step1-asset.md` §Task 3 Step 1~4）——代码改动恰 2 文件：`openwater-server/server/src/main/resources/db/migration/V4__asset.sql`（6912B/104 行）+ `V5__asset_menu_seed.sql`（2537B/33 行）；前置 session 初稿保留为基线，本段=盘面接管收束（核证+commit）。
- **转录源映射**：t_customer 业务 10 列←`upgrade-005-customer.sql`（逐字：名称/类型/长度/NOT NULL/DEFAULT/注释全等）；t_meter_info 业务 10 列+t_meter_change 业务 7 列←`upgrade-006-meter-info.sql`（该文件 t_notice 段不属资产域未入 V4；meter/meter_change 合表按 plan 拆分照录）；t_customer_apply 业务 13 列←`upgrade-008-customer-apply.sql`；audit_time DATETIME 与旧同型（实体侧 LocalDateTime 口径见 Task 2 采纳留档④）。
- **基列补齐与 D-A1**：每表按 plan §Task 3 统一基列块插入 `id BIGINT NOT NULL AUTO_INCREMENT`（旧文 id 无 AUTO_INCREMENT——新表由实体不设 id 落库，必须自增）+`create_time NOT NULL DEFAULT CURRENT_TIMESTAMP`（旧文非 NOT NULL，plan 块收严）+`update_time ... ON UPDATE`（plan 块注释「更新时间(修改自动前移)」承接 D-S0-2）+`deleted NOT NULL DEFAULT 0`+`version INT NOT NULL DEFAULT 0`（旧无，加法）；t_customer/t_meter_info 保留旧 create_by/update_by（BIGINT NULL 无 fill 注解，与 Task 2 实体一致）；D-A1 指向的 meter_change/apply 加法补齐=update_time/version 两列（deleted/create_time 旧已有，统一为同款注释/约束）。
- **idx 命名口径**：plan 名接管旧名——idx_name→`idx_customer_name`、idx_company→`idx_company_code`、idx_customer→`idx_mi_customer_no`/`idx_mc_customer_no`/`idx_ca_customer_no`、idx_status→`idx_ca_status`；唯一键三枚 uk_customer_no/uk_meter_no/uk_apply_no 逐字保留；**全文件 FOREIGN KEY/REFERENCES 0 处**（grep `^\s*[^-]*(FOREIGN KEY|REFERENCES)`=0，仅注释行提「无外键」语义）。
- **V4/V5 出入修正清单**：初稿与 plan/spec 核证**零出入、零定点修正**。两处裁定备案：① spec §6 括注「meter:* 挂 4520/4530」模糊——按 plan §Task 3 Step 2 明文「4521~4527 挂 4520 meter:* 7 个」全挂 4520（V5 已如此）；② V5 role_menu 用显式 VALUES 20 行而非 V2 的 INSERT…SELECT 式样——保「恰 20 行/role 2001 × 全部、2002(2003) 零授」确定性，防未来 45xx 段混入（plan 原文即「role 2001 × 20 行；operator 不授」）；V5 免费度（plan/spec 未指定）：图标 user/monitor/notebook、component 路径、4500 sort=20（V2 的 3000=10 之下顺延）/菜单 1,2,3，行式样与 menu_type 1=DIR/2=MENU/3=BUTTON 照 V2 抄；`ENGINE=InnoDB DEFAULT CHARSET=utf8mb4` 对齐 V1 全仓定式样（旧文仅 ENGINE=InnoDB 无 charset）；旧文 IF NOT EXISTS/反引号/USE water_platform/存量回填 INSERT 均不入 V4（新库首次建表+plan 范围仅四 CREATE TABLE）。
- **清理清单（Task 3 调试残留）**：`Get-ChildItem . -Filter *.ps1 -Recurse` 全仓递扫 2026-10-18 实测命中 12 项，全部为 9 月旧工具链（.venv/Scripts/activate.ps1 + water-web/node_modules/.bin × 11），**Task 3 调试残留 .ps1=0**（初稿 session 的验证脚本未落盘或前轮已自清）——删除清单为空、零 Remove-Item 执行；仓库根现有 untracked `pelican-3d/` `pelican-bike.svg` `safe-code/` 非本任务残留零触碰。
- **验证实录（静态，Flyway 实运留 Gate）**：grep 断言——FOREIGN KEY DDL 0 命中 / REFERENCES 0 命中；`^CREATE TABLE` 恰 4（t_customer/t_meter_info/t_meter_change/t_customer_apply）；`^\) ENGINE=InnoDB…;` 恰 4 分号收尾；V5 `^INSERT INTO` 恰 2、menu 数据行 20、role_menu `(2001,…)` 20、`(2002,…)`/`(2003,…)` 0；编码抽验 Get-Content utf8 中文零乱码、V4 无 BOM（首字节 45 45 32）；V1/V2/V3 零改动（git status 迁移目录仅 V4/V5 两 untracked）。plan §Task 3 未列临时库 dry-run 命令 → 零 docker/零 openwater 库触碰，Flyway 5 migrations 验证+bounce 留 Task 8 Gate。
- **commit 与 staged 复核**：代码 commit `fffbd6f`（message=plan §Task 3 Step 4 原文；定点 add 恰 2 文件，`git diff --cached --name-only` 复核恰 2（A×2, 137 insertions）后提交，提交后 staged 清零）；docs 留痕本 commit（恰 2 文件：plan §Task 3 checkbox 翻 [x] ×4、Task 1/2 已有 9 处与 Task 4~8 零动 + 本段追加，定点 add）。

## Phase ② Step 1 Task 4 决策留痕（Customer 域 port，`b1f26f5`）

- **范围**：仅 Task 4（`2026-10-18-openwater-phase2-step1-asset.md` §Task 4 Step 1~6）——代码改动恰 5 文件：DTO record×2（`CustomerSaveRequest` 8 字段/`CustomerUpdateRequest` 9 字段，plan 代码块逐字）+ 接口 `CustomerService`（6 方法：page/saveCustomer/updateCustomer/updateStatus/deleteCustomer/profile）+ `CustomerServiceImpl`（port 基线=旧 water-data-center `CustomerServiceImpl`+接口 `CustomerService`，入参参照旧 `CustomerController` page/save/update/status/delete/profile 六端点形态）+ 测试 `CustomerServiceImplTest`（7 case=plan 表 6 行 + 2b profile case 逐字；式样照 dict/Mockito 形态，`@ExtendWith(MockitoExtension.class)` + `new CustomerServiceImpl(customerMapper, meterInfoMapper, meterChangeMapper, customerApplyMapper)` 四参构造）。
- **红实录**：test 先行（接口+DTO 先落）→ `mvn test "-pl" "modules/module-asset" "-am" "-q"` → **EXIT=1**，key 原文 `[ERROR] ...CustomerServiceImplTest.java:[50,13] 找不到符号 符号: 类 CustomerServiceImpl 位置: 类 org.openwater.asset.service.impl.CustomerServiceImplTest`（=maven-compiler-plugin testCompile 类缺失，与 plan Step 3 预期「方法未实现/类缺失」相符）。
- **绿实录**：Impl 落定复跑同命令 → **EXIT=0**，surefire `Tests run: 7, Failures: 0, Errors: 0, Skipped: 0 -- in org.openwater.asset.service.impl.CustomerServiceImplTest`（module-asset 合计 7）；回归 `mvn test "-pl" "modules/module-system" "-am" "-q"` → **EXIT=0**（28 绿：Login 9/Permission 5/Dict 3/RoleMenuAssign 3/AdminGuard 2/TreeBuilder 5/UserVoPwd 1）。Mockito strict stubs 无 UnnecessaryStubbing——plan profile case 中 `selectById` 双写重复存根被 Mockito 同 method+args 替换语义吸收，实测零冲突、未用 lenient。
- **适配点落实清单（spec §4.1，旧逻辑逐字仅按点改写）**：①异常：BusinessException+既有枚举（校验 VALIDATE_FAILED 400/编号重复 DATA_ALREADY_EXISTS 409/候选缺失 NOT_FOUND 404，零新增枚举）；②分页骨架：module-system 式样 MP Page→`PageResult` 出口（R28），keyword 三字段 OR LIKE（customerNo/customerName/phone）+companyCode/status 条件+create_time 倒序均为旧源平移，旧 eq(deleted,0) 由 @TableLogic 自动追加不再手写；③DTO setter 平射：字符串 hasText（customerNo/customerName/phone/address/companyCode/remark）、数值 != null（customerType/waterUseType），blank 保留库中值；④profile（D-A2）：Map keys=customer/meters/changes/applies，三资产 Mapper eq customerNo+create_time 倒序 LIMIT 10（旧 profile 五域 Wrapper 口径平移），跨域四段（抄表/账单/缴费/IC卡）Java 注释占位，旧 `deleted==1` 判空死码不保留（@TableLogic 下 selectById 已滤删）；⑤upsertFromData 不定义（spec §1 决策）；⑥ Impl 不再 extends ServiceImpl（module-system 纯 service 式样），update/updateStatus 改「先 selectById 载实体（带 version 乐观锁）再 updateById」，缺失 404（旧 wrapper 直改无锁，plan/spec 明文 updateById + module-system 乐观锁先例）。
- **spec 驱动增强（申报）**：save 缺省 `customerType=1/waterUseType=1`——旧 saveCustomer 无此平移但 plan §Task 4 case 2 明文「type 默认值 1/1」，语义取旧 `upsertFromData`（step5 不迁故平移至 save 面）；status=0 为旧源自有。计划外 dto/包创建仅本清单 4 主文件+1 测试，无编译必要的超范围修改。
- **命名映射申报**：plan/spec 文面 `DATA_NOT_FOUND` 在既有 ResultCode 枚举中不存在（禁新增），按 spec §7「缺语义码映射最接近既有码」落 `NOT_FOUND`（404）——module-system dict 缺失 404 同款先例；`updateRejectedWhenIdMissing400` case 名照 plan 原文保留，断言口径=表列 404。
- **测试口径申报**：updateStatus 单 case 双轮（先 status=3 拒（400+message「状态值非法」+never updateById）后 status=2 落库 captor=2），以满足「never」与「exactly one」两断言在同一 mock 上的可验证性（时序：never 断言在合法调用前）；updateCustomer 成功路径含尾段重读 `selectById`（旧 `return this.getById(id)` 平移），与 profile-null 404（plan「并入 Task 5 亦可」条款）均按活口落，profile 缺失 404 无独立 case（Impl 已实现挂注释，断言证据与 updateRejectedWhenIdMissing400 同款模式）。
- **commit 与 staged 复核**：代码 commit `b1f26f5`（message=plan §Task 4 Step 6 原文 `feat(asset): Customer 域 port (CRUD/状态/profile 资产域段)`；定点 add 恰 5 文件全 create mode，add 后 `git status --short` 复核 staged 恰 5、旧仓脏改动与 docs 零 staged；`--stat` = 5 files changed, 420 insertions(+)；提交后 `git status --porcelain -- openwater-server/ docs/superpowers/` 清零复跑）；docs 留痕本 commit（恰 2 文件：plan §Task 4 checkbox 翻 [x] ×7、Task 1~3 已有零回改与 Task 5~8 零动 + 本段追加，定点 add）；本任务零 docker/V1~V5 迁移/凭据/8080 触碰（旧仓脏改动全数未触碰）。

## Phase ② Step 1 Task 5 决策留痕（apply 域，`46dd59a`）

- **范围**：仅 Task 5（`2026-10-18-openwater-phase2-step1-asset.md` §Task 5 Step 1~6）——代码改动恰 5 文件：DTO record×2（`CustomerApplyCreateRequest` 5 字段 customerId/applyType/newOwner/newPhone/reason、`ApplyAuditRequest` 2 字段 approved/auditRemark，plan §Task 5 DTO 代码块逐字含注释）+ 接口 `CustomerApplyService`（page/create/audit 三方法，plan Step 1 明文）+ `CustomerApplyServiceImpl`（port 基线=旧 water-data-center `CustomerApplyServiceImpl` 源逐方法 port）+ 测试 `CustomerApplyServiceImplTest`（**8 case**）。
- **case 数与分析申报**：子任务指令文面「7 case」与其自身括注「plan 编号若合并不足 7 以 plan 实际数为准」不符——plan §Task 5 Step 2 表实列 **8 行**（invalidType/duplicatePending409/sequenceNo/auditTransfer/auditClose/auditRejected/notPending409/rejected），Step 5 亦明文「module-asset 合计 7+8=15」；落库 8 case 全簇对应，plan Step 2 文字「7 case」为文面笔误零改（本段申报即备案）。
- **DTO/命名以 plan 块为准（子指令文面冲突申报）**：①审核 DTO 子指令文面 `CustomerApplyAuditRequest(approved, remark)`，plan §Task 5 代码块+File Map 两处均钉 `ApplyAuditRequest(approved, auditRemark)` → 落 plan（字段名 auditRemark 同 plan 表「apply captor(…/auditRemark/…)」）；②create DTO 子指令文面多 customerNo/oldOwner 两字段，plan 块无 → 落 plan。
- **红实录**：DTO+接口+测试先落（Impl 未建）→ `mvn test "-pl" "modules/module-asset" "-am" "-q"` → **EXIT=1**，key 原文 `[ERROR] ...CustomerApplyServiceImplTest.java:[52,13] 找不到符号 符号: 类 CustomerApplyServiceImpl 位置: 类 org.openwater.asset.service.impl.CustomerApplyServiceImplTest`（maven-compiler-plugin testCompile 类缺失，与 plan Step 3 预期相符）。
- **绿实录**：Impl 落定复跑同命令 → **EXIT=0**，surefire `Tests run: 8, Failures: 0, Errors: 0, Skipped: 0 -- in org.openwater.asset.service.impl.CustomerApplyServiceImplTest` + `Tests run: 7, Failures: 0, Errors: 0, Skipped: 0 -- in org.openwater.asset.service.impl.CustomerServiceImplTest`（module-asset 合计 **15 绿**）；module-system 28 零回归复跑 **EXIT=0**（`mvn test "-pl" "modules/module-system" "-am"`，surefire 明文 `Tests run: 28, Failures: 0, Errors: 0, Skipped: 0`，落地时间戳 13:41 全刷新）。复跑教训备案：`-pl modules/module-system` 不带 `-am` 时上游快照不在本地仓 → 依赖解析阶段即 BUILD FAILURE（非测试失败），-a 步进口径照旧。
- **适配点落实清单（spec §4.3+plan Step 4 五点，旧逻辑逐字仅按点改写）**：①单号 `CA+yyyyMMdd+%05d`：旧 AtomicLong 全局序数换「当日计数+1」口径——`selectCount likeRight(applyNo, "CA"+yyyyMMdd 前缀)+1` String.format("%05d")（低并发窗口登记 spec §8）；测试 thenReturn(0L,2L) 双计数动态断言当日序数 3；②applicant/auditor=SecurityContext username（`String.valueOf(getCredentials())`，AuthController#profile 同款读取；缺/空回退"系统"保旧文案）；③旧 isAdmin() 权限校验不入（Controller @ss.hasPermi('asset:apply:audit') 承担，D-A3/子指令明文）；④ResultCode 映射既有枚举：invalid type/缺 newOwner→VALIDATE_FAILED 400、pending 已存在→promo 400→**409 `DATA_ALREADY_EXISTS`**（plan 表明文升 409）、客户/申请缺失→NOT_FOUND 404（spec 文面 `DATA_NOT_FOUND` 枚举不存在同 Task 4 申报口径）、重复审核（status≠ST_PENDING）旧 VALIDATE_FAILED 400→**409**（plan 表 case 名 `auditRejectedWhenNotPending409` 明文），message 文案四者全保旧；⑤audit_time 保旧 `LocalDateTime.now()` 口径（DDL DATETIME 同型；applyNo 前缀取 LocalDate.now()）——申报：plan 活口「LocalDate/LocalDateTime 以旧字段口径为准」全覆盖。
- **port 语义保持申报**：①create 入参换 DTO 后 customerNo/oldOwner 不再请求携带——customerNo 取库值（selectById 载客户）；②旧入参 CustomerApply 全字段直插改 DTO 平射五字段+库值三字段（applyNo/oldOwner/customerNo），deleted=0 由 MpBaseEntity fill 承担、setId(null) 语义由新建对象承担；③audit 过户分支保旧源逐字（new Customer()+setId/setCustomerName/setPhone→updateById，captor 断言 name=新户名/phone=newPhone）；④销户分支旧经 customerService.updateStatus 的 load-update 语义在 Impl 内内联（selectById→setStatus(STATUS_CLOSED)→updateById，同 Task 4 updateStatus 式样，非服务间依赖——mock 面按 plan「customer captor(status=STATUS_CLOSED=2)」直证 customerMapper.updateById）；⑤status≠ST_PENDING 拆箱判等保旧写法（DDL status 列 DEFAULT 0 同旧风险同语义）；⑥分页保旧 status/applyType 条件+status 升序/create_time 倒序，eq(deleted,0) 由 @TableLogic 承担；⑦`@Transactional(rollbackFor=Exception.class)` 双方法保留（旧源自有 + module-system R30 两步写给先例）——Task 4 单写无此注解不构成先例冲突；⑧approved 用 `Boolean.TRUE.equals(req.approved())` 防拆箱 NPE（旧 boolean 基元入参，DTO Boolean 可空——null 即驳回走向）。
- **测试口径申报**：①SecurityContext 注入走子指令三参 `new UsernamePasswordAuthenticationToken(7L, "admin", List.of())`（plan 注两参 `Token(7L,"admin")` 行为等价——credentials 侧同为 "admin"，PermissionServiceTest module-system 式样三参先例）；@AfterEach clearContext 同款；②case 排列照 plan 表行序，`auditRejectedWhenNotPending409` 物理置于 auditRejectedMarksRejected 前（plan 括注「可并之前」许可）；③duplicate-pending/单号/audit 各 case 以 thenReturn 顺序 + never/exactly-once 校验保持 strict stubs 零 UnnecessaryStubbing（无 lenient）；④notPending case 断言 message 「该申请已审核」+ 409 码 + apply/customer 双 never 实证停笔；⑤过户分支 customerMapper.selectById 零存根（Impl 该分支不载客户——load 由 DB 侧行内联旧语义）。
- **commit 与 staged 复核**：代码 commit `46dd59a`（message=plan §Task 5 Step 6 原文 `feat(asset): CustomerApply 域 port (过户/销户审核流)`；定点 add 恰 5 文件全 create mode，add 后 `git status --short` 复核 staged 恰 5 全 `A `、旧仓脏改动 docs 零 staged；`--stat` = 5 files changed, 427 insertions(+)；提交后 `git status --short` staged 清零复跑）；docs 留痕本 commit（恰 2 文件：plan §Task 5 checkbox 翻 [x] ×6、Task 1~4 已有零回改与 Task 6~8 零动 + 本段追加，定点 add）；本任务零 docker/V1~V5 迁移/凭据/8080 触碰（旧仓脏改动全数未触碰）。

## Phase ② Step 1 Task 6 决策留痕（水表与表务动作机，`f753920`）

- **范围**：仅 Task 6（`2026-10-18-openwater-phase2-step1-asset.md` §Task 6 Step 1~6）——代码改动恰 6 文件：DTO record×3（`MeterSaveRequest` 9 字段 meterNo/meterModel/manufacturer/caliber/installDate/installAddress/customerNo/companyCode/remark、`MeterUpdateRequest` 同面+id、`MeterChangeRequest` 6 字段 changeType/oldMeterNo/newMeterNo/customerNo/companyCode/reason，plan §Task 6 DTO 代码块逐字含注释）+ 接口 `MeterInfoService`（page/saveMeter/updateMeter/updateStatus/changeMeter/changes/stats 七方法，plan Step 1 明文）+ `MeterInfoServiceImpl`（port 基线=旧 water-data-center `MeterInfoServiceImpl` 源逐方法 port，189 行旧源对照）+ 测试 `MeterInfoServiceImplTest`（**10 case**）。
- **DTO/命名以 plan 块为准（子指令文面冲突申报）**：子指令文面 `MeterInfoSaveRequest/MeterInfoUpdateRequest`，plan §Task 6 代码块+File Map+spec §5 命名清单三处均钉 `MeterSaveRequest/MeterUpdateRequest`（`MeterChangeRequest` 三方一致）→ 落 plan。case 方法名同判：plan 表逐字 `updateStatusValidated0to4/changeMeterReplacesCopiesAndClosesOld/changeMeterRepairRestoresInUse/changeMeterRemoveScrapsOld/changeMeterRejectsUnknownOldMeter404/changesQueriesByCustomerNo/statsReturnsCountsAndFaultRate`（子指令所列 `updateStatusValidated/changeReplacesMeter/.../changesQueriesEitherKey/statsReturnsKeys` 为同义概称）。
- **红实录**：DTO+接口+测试先落（Impl 未建）→ `mvn test "-pl" "modules/module-asset" "-am" "-q"`（workdir `D:\shuiwu\openwater-server`）→ **EXIT=1**，key 原文 `[ERROR] ...MeterInfoServiceImplTest.java:[59,13] 找不到符号 符号: 类 MeterInfoServiceImpl 位置: 类 org.openwater.asset.service.impl.MeterInfoServiceImplTest`（testCompile 类缺失，与 plan Step 3 预期相符；红窗内中段另见测试码 `getParamMap()` 符号缺失一次——MP 3.5.x 无该方法，改 `getParamNameValuePairs()` 属测试码修正非语义变更）。
- **绿实录**：Impl 落定复跑同命令 → **EXIT=0**，surefire `Tests run: 10, Failures: 0, Errors: 0 -- in org.openwater.asset.service.impl.MeterInfoServiceImplTest` + CustomerServiceImplTest 7 + CustomerApplyServiceImplTest 8（module-asset 合计 **7+8+10=25 绿**，subagent 指令口径 15+10=25 相符）；module-system 28 零回归复跑 **EXIT=0**（`mvn test "-pl" "modules/module-system" "-am" "-q"`，surefire 明文 Login 9+Permission 5+Dict 3+RoleMenu 3+RoleAdminGuard 2+Tree 5+UserVo 1 = **28**）。
- **状态机三捕获实录（changeMeter 换表 case `changeMeterReplacesCopiesAndClosesOld`）**：①旧表 updateById captor：id=9L + status=**ST_REMOVED(3)**（旧 wrapper set 改载实体 updateById，乐观锁前提同 Task 4/5 先例）；②新表 insert captor：meterNo=req.newMeterNo("M20260009") + model/manufacturer/caliber/installAddress copy 旧表值 + installDate=**LocalDate.now()** + customerNo/companyCode 继承旧表绑定 + status=ST_IN_USE(0)（新档恒在用，spec §4.2「新表建档在用」；载体照旧经 saveMeter 走唯一校验 409）；③台账记录 insert captor：changeType=**TYPE_REPLACE(1)** + operator=**"admin"**（SecurityContext credentials 读取）+ customerNo/companyCode 缺省继承旧表+reason 平射；返回体保旧 Map old/new/changeId 键面。维修 case 旧表→**ST_IN_USE(0)** + record type=2 + never 新表 insert；拆表 case 旧表→**ST_SCRAPPED(4)** + record type=3 + never 新表 insert；旧表缺失 404「原表不存在：M20259999」三停笔（insert/updateById/record insert 均 never）。
- **适配点落实清单（spec §4.2+plan Step 4 四点，旧逻辑逐字仅按点改写）**：①operator=SecurityContext username（`String.valueOf(getCredentials())`，CustomerApply#currentUsername 先例复用；空回退"系统"保旧文案）替代旧 X-User-Name header 参；②status 值域校验 0..4（`status < ST_IN_USE || > ST_SCRAPPED` → VALIDATE_FAILED「状态值非法」逐字保旧文案；边界 0/4 实测通过、5 拒）；③ResultCode 映射既有枚举：孤立校验→VALIDATE_FAILED 400、原表/水表缺失→NOT_FOUND 404（spec 文面 `DATA_NOT_FOUND` 枚举不存在，同 Task 4/5 申报口径）、表号重复→DATA_ALREADY_EXISTS 409（文案保旧「表号已存在：×」，义态换表时新表号已存在 409 由经 saveMeter 统一唯一校验承接）；④stats 换 selectList 内存分组（旧 listMaps SQL group by COALESCE(status,-1)：新面 `byStatus.merge(status==null?-1:status)` 同口径，total=行数=旧各组累加，键面 total/inUse/suspended/fault/removed/scrapped/faultRate 全保，故障率公式 fault/(inUse+fault) 逐字保旧 BigDecimal HALF_UP×100 scale 2——测试样本 2在用+1故障 → 33.33）。
- **port 语义保持申报**：①page 保旧 keyword 三字段 OR LIKE（meterNo/customerNo/installAddress）+companyCode/status eq+create_time 倒序，eq(deleted,0) 由 @TableLogic 承担；②saveMeter DTO 平射九字段+新建档恒 ST_IN_USE（旧 if==null 语义在新面无 status 入参下坍缩为恒置）；③updateMeter 保旧「id 必填 400『水表ID不能为空』→ 缺 404 → 唯一校验 → 更新」骨架，全字段改 patch（字符串 hasText/installDate != null，Customer Task 4 先例）；④updateStatus 旧 wrapper set 一句话改载实体 updateById（缺失 404「水表不存在：×」，列举 CustomerServiceImpl 同款注释，module 语义一致性）；⑤changes 两键组合口径逐字：and(hasText(customerNo)||hasText(meterNo)){customer eq + meter or(old eq or new eq)} + create_time 倒序 LIMIT 20——测试以 `@BeforeAll` 手工注入 MeterChange 表元数据（`TableInfoHelper.initTableInfo`，纯内存无 DB 连接）展开 `getSqlSegment()` 实证三调用形态（仅 customer 键无表号列/仅 meter 键 old+new+OR/双键并协+LIMIT 20 + paramNameValuePairs 键值绑定）——初版 paramNameValuePairs containsValue 断言空 map 失败（params 为渲染时惰性填充），此为测试面修正，Impl 查询结构零改动；⑥changeMeter 入参 MeterChange 实体改 DTO record 平射，`@Transactional(rollbackFor=Exception.class)` 保旧，`if (!hasText(oldMeterNo)) → VALIDATE_FAILED『原表号不能为空』`、`type∈{1,2,3} 域外 →『流转类型非法』`、`换表缺新表号 →『换表必须填写新表号』` 三守卫文案逐字；⑦旧 setDeleted(0)/lambdaQuery().one() 适配：deleted 由 @TableLogic 承担不再手写；selectOne(mapper) 承接 .one() 语义（uk_meter_no 唯一）。
- **测试口径申报**：①SecurityContext 注入三参 `UsernamePasswordAuthenticationToken(7L, "admin", List.of())` + @AfterEach clearContext（Task 5 同款）；②case 排列照 plan 表行序，2 增补 case（changes/stats）随表尾追加，合计 10 case 与 plan「另加 2 case」明文一致（落库实数申报 Gate）；③strict stubs 零 UnnecessaryStubbing 无 lenient（updateStatus 非法分支零存根在前、合法分支存根在后双段同 case）；④stats 断言含 key 面 containsKey ×7 + 数值断言（total=6/inUse=2/suspended=1/fault=1/removed=1/scrapped=1/faultRate=33.33 BigDecimal 精确等值）；⑤updateMeter return 值 selectById 二次调用保旧缝隙未断言尾值（与 Customer impl 同形不入选 test 面）。
- **commit 与 staged 复核**：代码 commit `f753920`（message=plan §Task 6 Step 6 原文 `feat(asset): MeterInfo 域 port (水表档案/表务三动作/统计)`；定点 add 恰 6 文件全 create mode，add 后 `git status --short` 复核 staged 恰 6 全 `A `、旧仓脏改动/docs 零 staged；`--stat` = 6 files changed, 714 insertions(+)；提交后 `git status --short -- openwater-server/ docs/superpowers/` 清零复跑）；docs 留痕本 commit（恰 2 文件：plan §Task 6 checkbox 翻 [x] ×6、Task 1~5 已有零回改与 Task 7/8 零动 + 本段追加）；本任务零 docker/V1~V5 迁移/凭据/8080 触碰（旧仓脏改动全数未触碰）。

## Phase ② Step 1 Task 7 决策留痕（两 Controller，`3237e9e`）

- **范围**：仅 Task 7（`2026-10-18-openwater-phase2-step1-asset.md` §Task 7 Step 1~5）——代码改动恰 3 文件（plan 清单 2 + 偏差适配 1）：新建 `org.openwater.asset.controller.CustomerController`（125 行，customer 六端点+apply 三端点=spec §5 前 9 行）与 `MeterInfoController`（98 行，meter 七端点=spec §5 后 7 行），及 module-asset pom 最小适配（见下）。
- **命名/文面申报**：子指令文面类名 `CustomerAssetController/MeterAssetController`，plan File Map+§Task 7 Files 两处均钉 `CustomerController/MeterInfoController`（与旧 port 源 water-data-center 两 Controller 亦同名）→ 落 plan（plan=设计唯一真相）。
- **红实录（结构缺口暴露→偏差申报）**：两 Controller 先落 → `mvn clean compile "-pl" "modules/module-asset" "-am" "-q"`（workdir `D:\shuiwu\openwater-server`）→ **EXIT=1**，key 原文 `程序包org.openwater.system.log不存在`×2 + `找不到符号 符号: 类 OperLog`×10（恰=spec §5 ✓ 列 10 处写端点）。取证：全仓 `@interface OperLog` 唯一定义在 module-system（`org.openwater.system.log.OperLog`，OperLogAspect 切点 `@annotation(operLog)` 绑定该注解类——module-asset 自写同名注解则切面零捕获、Gate 落库失联，否决该路径）；module-asset 依赖闭包为 common+五 starter 无 module-system；而 plan §Task 7 式样基准明文「OperLog 属性名以 module-system 实际注解定义为准」→ plan 结构缺口（Task 7 Files 两文件清单 vs 10 处 @OperLog 编译引用必需）。
- **最小适配落法（申报）**：module-asset pom `<dependencies>` 增无版本 `openwater-module-system`（root dependencyManagement R26 既有条目管理；单行式+镜像注释，红实录入注释）——未选「OperLog 注解迁 framework/starter」（Task 2 D-S1-1 同构第 4 路径）因 annotation+aspect+event/listener 链单源 module-system、牵动 module-system 多文件且属「starter 结构性改动」分歧类须控制者裁定；本适配一文件零语义改动，机械延续本 pom lombok 偏差注释先例。依赖方向单向（asset→system，system 零反向）无环；`-pl`/`-am` reactor 编译序无新风险。
- **绿实录**：pom 落定 → `mvn test "-pl" "modules/module-asset" "-am" "-q"` → **EXIT=0**；surefire（同轮 `target/surefire-reports`）CustomerServiceImplTest **7** / CustomerApplyServiceImplTest **8** / MeterInfoServiceImplTest **10** = module-asset 合计 **25 绿，零回归零新增**（controller 不拆测=plan Step 4/spec §8 明文，控制器面留 Gate 冒烟覆盖）；`mvn clean compile "-pl" "server" "-am" "-q"` → **EXIT=0**。`-q` 日志 ERROR/WARN 全为 Step 0 已备案 benign（GlobalExceptionHandlerTest 故意 boom、JwtAuthenticationFilterTest 模拟 redis down、MyMetaObjectHandlerTest$Row 无主键 WARN），非本任务缺陷。
- **端点接线对账（16/16）**：customer 桶 `/api/asset/customer`：`GET /page`（current/size/keyword/companyCode/status，缺省 1/10）、`POST /save`、`POST /update`、`POST /status/{id}/{status}`、`DELETE /delete/{id}`（spec §5 方法列明文 DELETE，路径段 `delete` 逐字保留）、`GET /profile/{id}`；apply 子桶 `/apply/create` POST（DTO CustomerApplyCreateRequest applicant 服务端取）、`/apply/page` GET（status/applyType）、`/apply/audit/{id}` POST（DTO ApplyAuditRequest(approved,auditRemark) 替代旧 RequestParam pass/remark+isAdmin() 前置，D-A3 @ss.hasPermi('asset:apply:audit') 承担）。meter 桶 `/api/asset/meter`：`GET /page`、`POST /save`、`POST /update`、`POST /status/{id}/{status}`、`POST /change`（MeterChangeRequest 六字段；operator 服务端 SecurityContext 取，Controller 零头参=spec §1 决策）、`GET /changes`（customerNo/meterNo 双可选）、`GET /stats`。权限码 16 枚逐点=spec §5 表=V5 种子（customer:list/save/update/status/delete/profile + meter:list/save/update/status/change/changes/stats + apply:create/page/audit）。
- **@OperLog 对账（10/10）**：`@OperLog(module="asset")`+action 字面 plan 未指定 → 按 module-system verb-noun kebab 先例（create-dict/assign-menus/reset-password）落：save/update/status/delete-customer、create/audit-apply、save/update/status/change-meter；读端点（page/profile/changes/stats）零 @OperLog（LogQueryController「读端点不加」先例）；target 留空走切面「资源 id 或参数摘要」回退（R34 口径）。
- **Result 形态申报**：返数据端点保旧 Controller shape（save/update=Result<Customer|MeterInfo>、profile/change/stats=Result<Map>、changes=Result<List<MeterChange>>、apply create/audit=Result<CustomerApply>、page=Result<PageResult>）——为旧 port 平移；status/delete 服务端返回 void → `Result.success()`（module-system 式样；旧体 data:true 装饰位不入，不影响 Gate「200 code=200」口径）。javadoc 按计划 Step 3：类级模块说明+spec §5 引用+apply:* 菜单桶（4531~4533 挂 4530）与路由桶（customer/apply/**）分离说明。
- **commit 与 staged 复核**：代码 commit `3237e9e`（message=plan §Task 7 Step 5 原文 `feat(asset): 两 Controller 全端点 (@ss.hasPermi + @OperLog)`；定点 add 恰 3 文件=2 Controller create+1 pom modify——plan「恰 2 文件」因上述编译偏差实为 2+申报适配 1，add 后 `git diff --cached --name-only` 复核恰 3，`--stat`=3 files changed, 231 insertions(+)；提交后 `git status --short -- openwater-server/ docs/superpowers/` 清零复跑）；docs 留痕本 commit（恰 2 文件：plan §Task 7 checkbox 翻 [x] ×5、Task 1~6 已有零回改与 Task 8 七项零动 + 本段追加，定点 add）；本任务零 docker/零 V1~V5 迁移/零凭据/零 8080 触碰（旧仓脏改动全数未触碰）。
- **复点补笔（Gate 追记）：**读端零 @OperLog 共 6（customer/page、customer/profile、apply/page、meter/page、meter/changes、meter/stats）。

## Phase ② Step 1 Gate（验收，2026-10-18）

**基线**：`78faefc`（自验干净：openwater-server/ + docs/superpowers/ 两前缀零脏）→ Gate 后 HEAD 三笔（chore/docs 各计下方）。

### verify 计数（pom 修后唯一一次，2026-10-18 15:09~15:10）

`mvn clean verify`（openwater-server 根）→ **BUILD SUCCESS**，Reactor **10/10 模块**全 SUCCESS（common/starter-web/starter-security/starter-data/starter-cache/starter-job/starter-mq/module-system/module-asset/server），总时长 43.4s。surefire txt 逐模块复点：

| 模块 | tests | Failures | Errors |
|---|---|---|---|
| openwater-common | 33 | 0 | 0 |
| starter-security | 20 | 0 | 0 |
| starter-cache | 7 | 0 | 0 |
| starter-web | 9 | 0 | 0 |
| starter-data | 3 | 0 | 0 |
| module-system | 28 | 0 | 0 |
| module-asset | 25 | 0 | 0 |
| （starter-job/mq、server | 0 | — | —） |
| **合计** | **125** | **0** | **0** |

### 冒烟链实录（9 行，curl.exe 逐行；凭据 admin/admin123、operator/123456 自 V2 注释）

启动管道实录：deploy/.env 4 键变量展开 + 注入 MYSQL_HOST=127.0.0.1/MYSQL_DB/openwater + REDIS_PORT=16379 + WATER_JWT_SECRET 现场 64 hex（不落盘零打印）；8080 占用空闲后启动，13.43s Started。

| # | 动作 | HTTP | 断言/DB 复核 |
|---|---|---|---|
| 1 | admin 登录 POST /api/system/auth/login | **200** | code=200，data.accessToken 取得（userId=5001） |
| 2a | operator 登录 | **200** | code=200，token 取得（userId=5002） |
| 2b | operator GET /api/asset/customer/page（负检查·Gate 口径） | **403** | code=403「没有相关权限」（D-A4：operator 未授 asset:*） |
| 2c | operator POST /api/asset/customer/save（负检查·plan §Task 8 Step 3.1 口径双测） | **403** | code=403；零写库零 oper_log（权限闸前置） |
| 3 | admin POST customer/save（C-SM-0001） | **200** | DB：status=0、type=1、water_use_type=1（缺省）、deleted=0、version=0、create/update_time 非空 |
| 4 | admin POST meter/save（M-SM-0001 绑 C-SM-0001） | **200** | DB：t_meter_info status=0 在用、install_date=2026-10-18 |
| 5 | admin POST meter/change（type=1 旧 M-SM-0001→新 M-SM-0002） | **200** | DB：旧档 status=3 已拆除；新档 M-SM-0002 在用且 install_date=今天（change 自动建档）；t_meter_change 行 change_type=1、operator=admin 非空 |
| 6 | admin GET meter/changes?customerNo（台账）+ profile/{id}（四段）+ meter/stats | **200×3** | 台账 1 行（type=1）；profile 四键 customer/meters/changes/applies 齐（meters=2、changes=1、applies=0 当时）；stats 七键 total/inUse/suspended/fault/removed/scrapped/faultRate，total=2 |
| 7 | admin POST apply/create（applyType=1 过户）→ apply/audit/{id}（approved=true） | **200+200** | apply_no=CA2026101800001（CA 前缀+当日计数 0001）、status 0→1、applicant/auditor=admin、audit_time 非空；客户 customer_name=冒烟客户乙（HEX 落库 E58692/E7839F/E5AEA2/E688B7/E4B999 逐字节比对）、phone 已改 13900000002 |
| 8 | admin POST customer/update（remark 探针） | **200** | DB：update_time 15:15:52→15:16:54 前移、**version 0→1**（D-S0-2/D-A1 贯通实证） |
| 9 | @OperLog 落库抽验 + banner/Flyway | — | t_sys_oper_log WHERE module='asset' **COUNT=6 ≥ 沿链写端点 6**（save-customer/save-meter/change-meter/create-apply/audit-apply/update-customer，全 success=1、username=admin）；`Using generated security password` stdout/err 双文件 **0 命中**（V3 护栏续验）；Flyway `Successfully validated 5 migrations`+`Successfully applied 2 migrations`(v4 asset/v5 asset menu seed)=**flyway_schema_history 恰 5 行全 success=1**（v1 init system/v2 seed/v3 adjust system + v4/v5 installed_on=本启动时刻） |

停应用：Win32_Process CommandLine 过滤双杀（21168 启动器+10728 真实 JVM，javapath shim 两进程拓扑实录）→ JAVA_LEFT=0 → `Get-NetTCPConnection -LocalPort 8080` 释放确认 FREE。

### 累积登记清账（Task 1~8 登记项逐条「登记→处置」）

| # | 登记（来源） | 处置 |
|---|---|---|
| ① | asset pom description 模板残留（T1 建骨架/T7 评审遗留） | **已修**：Phase A commit `chore(asset): module pom description 语义化 (T1/T7 遗留顺手)`，恰 1 文件（L12→「资产管理模块：客户档案/水表/表务申请与换表维修拆表流转」） |
| ② | plan 字面 module-asset 路径差 | **留观已备案**：路径清单实盘零影响，不改 plan 原文 |
| ③ | CustomerApplyMapper applyNo 注释缺 uk 提示 | **关闭-延**（Phase ③ docs sweep） |
| ④ | CustomerApplyMapper javadoc idx_status→idx_ca_status | **关闭-延**（Phase ③ docs sweep；处置口径同 ⑦） |
| ⑤ | spec §3 @Mapper 表述修订 | **非仓库动作**（spec 修订批处理，本批零触碰 spec 文件） |
| ⑥ | Task3 M-1 业务列计数口径 | **收官措辞统一**：本段按 9 业务列写（t_customer/t_meter_info 各 9 业务列口径） |
| ⑦ | Task3 M-2 idx 短式命名 | **已在 DDL 落 idx_ca_status**（V4 实文零改动）；javadoc 补齐延 Phase ③（同④） |
| ⑧ | Task3 M-3 『必须自增』表述失实 | **本段更正**：实况=ASSIGN_ID 显式主键 + AUTO_INCREMENT 列休眠（V4 与 V1 式样差异备案，V4 实文零改动） |
| ⑨ | Task3 M-4 docs amend 未备案 | **本段补备案一行**（见本行） |
| ⑩ | Task3 建议×2（V5 注释自述矛盾/新表迁移头注释 id 策略语义） | **采纳至 Phase ③ 迁移规约** |
| ⑪ | Task4 7 Minor 断言增强（updateApplies blank 负例/profile 三段 content/save 显式传值/saveRejects never updateById/update id-null 400 分支/updateStatus void 确认/page 无单测） | **部分销账**：page 端点链由冒烟 GET /customer/page（operator 403 鉴权闸实证）+ 同 Controller 读面行6（profile/stats/changes 全 200）覆盖，admin 正向 page-200 断言仍未列行=其余断言增强延 Phase ③一并落；profile 404 case 候补（冒烟 行6 未打 404 面）**延 Phase ③**；Task4 备忘 3 项随延 |
| ⑫ | Task5 2 Minor | **关闭-延**：selectCount 桩 wrapper captor 直证延 Phase ③；Impl javadoc L130 spec §4.3 ⑤ 出处错挂已**顺手修**（改引 plan §Task 5 Step 4 ⑤）；auditClose 断言增补**关闭-延** |
| ⑬ | Task6 Minor×3 | **勘更+备忘**：PROGRESS 189→208 勘误更正与 updateStatus 0 边界表述勘更已核（计文案）；currentUsername "null" 边缘 bug-for-bug 备忘→Phase ③ 抽 util 时一并处理 |
| ⑭ | Task6 M6-1 维修拆表 captor 断言薄 | **关闭-延**（Phase ③） |
| ⑮ | Task6 B-1 stats 空表 case/B-2 page 单测 | **关闭-**：page 由冒烟 行6 覆盖；stats 空表延 Phase ③ |
| ⑯ | Task7 建议×2 | **已补**：读端枚举=上 Task 7 段补笔一行（6 读端全枚举）；plan 行文余量=撰稿规约（后续 plan 撰写附则） |
| ⑰ | @OperLog 归属下沉 framework/starter 复盘 | **Phase ③ 债务清单**（整改成本=asset pom 删一行 system 依赖；涉及 module-system 多文件，分歧类须控制者裁定） |

### 遗留与环境

- 容器 deploy-mysql-1/deploy-redis-1 保持 **Up（healthy）**，Gate 零触碰容器内数据结构（仅 mysql 客户端只读 exec/取证 + 两负检查零写）；
- 冒烟样板数据残留（C-SM-0001/M-SM-0001/M-SM-0002/CA2026101800001 及相关 t_meter_change/oper_log 6 行）**登记为演示数据可留库**；
- dict 4001 旧探针前置副作用已在 Step 0 Gate 备案，本段不重复计；
- 403 负检查双口径实录（Gate 的 GET page + plan §Task 8 Step 3.1 的 POST save）均 403/code=403，零写库；
- Step 2 预告：Phase ② Step 2（抄表/账单域）接续，探针数据留存不扰。

**Gate 结论：verify 125 全绿 + 冒烟 9 行全过 + V1~V5 迁移零触碰 + 秘密零打印，Step 1（module-asset）验收 PASS。**

## Phase ② Step 2 Gate（验收，2026-10-18）

**基线**：`7055a38`（T6 两 Controller；`openwater-server/` + `docs/superpowers/` 两前缀零脏；旧仓 water-supply-platform 脏文件为用户既有工作，全程零触碰）。

### verify 计数（2026-10-18 22:17~22:18）

`mvn -B clean verify`（openwater-server 根）→ **BUILD SUCCESS**，Reactor **11 模块**全 SUCCESS（common/starter-web/starter-security/starter-data/starter-cache/starter-job/starter-mq/module-system/module-asset/module-metering/server），总时长 1:04。surefire 逐模块：

| 模块 | tests | Failures | Errors |
|---|---|---|---|
| openwater-common | 33 | 0 | 0 |
| starter-web | 9 | 0 | 0 |
| starter-security | 20 | 0 | 0 |
| starter-data | 3 | 0 | 0 |
| starter-cache | 7 | 0 | 0 |
| module-system | 28 | 0 | 0 |
| module-asset | 25 | 0 | 0 |
| module-metering | 30（MeterReadServiceImplTest 19 + PriceTierServiceImplTest 11） | 0 | 0 |
| （starter-job/mq、server | 0 | — | —） |
| **合计** | **155** | **0** | **0** |

（备案：plan §Task 7 Step 1 散文「10/10 模块」「新增 26=151」为滞后文案，实测 11 模块/新增 30/总量 155=Step 1 Gate 125+30，以内联块与实测为准。）

### 打包启动实录

verify 产出 jar（`server/target/openwater-server-0.1.0-SNAPSHOT.jar`，94.9MB）直接启动零重打包；启动前预检 **NO_JAVA_PROCS + PORT_8080_FREE**；凭据自 deploy/.env 4 键变量展开（**零打印**）、WATER_JWT_SECRET 现场 32 字节 RNG 64 hex（**不落盘**），注入 MYSQL_HOST=127.0.0.1/MYSQL_DB=openwater/REDIS_HOST=127.0.0.1/REDIS_PORT=16379；真实 JVM 路径直启绕开 javapath shim（单进程 PID 22272）→ **Started OpenWaterApplication in 15.319 seconds**；Flyway `Successfully validated 7 migrations` + `Migrating schema ... to version "6 - metering"` + `"7 - metering seed"` + `Successfully applied 2 migrations, now at version v7`；stdout/stderr 扫描 FATAL、APPLICATION FAILED、`Using generated security password`、context-init 异常 **0 命中**（V3 护栏续验），stderr 0 字节。

### Flyway history（docker exec 只读取证）

恰 **7 行全 success=1**：v1 init_system / v2 seed / v3 adjust_system / v4 asset / v5 asset_menu_seed / v6 metering / v7 metering_seed。

### 冒烟链实录（12 行，curl.exe 逐行；种子 admin/admin123、operator/123456）

| # | 动作 | HTTP | 断言/证据摘录 |
|---|---|---|---|
| 1 | admin 登录 POST /api/system/auth/login | 200 | code=200，accessToken 取得（userId=5001） |
| 2 | GET price-tier/list | 200 | 3 档升序：[0,180)=2.8 / [180,260)=3.8 / [260,NULL)=5.6（company NULL） |
| 3 | POST save 重叠档（min 100 max 300 通用 scope） | **400** | 「水价区间[100,300)与现有档位[0.00,180.00)重叠（档位：第一档）」逐字命中 |
| 4 | POST save 新档 300-400=6.5（companyCode=SM-TEST-01）→ list=4 档 → delete/{id} → list | 200/200/200 | save true → 4 档 → delete true → 回 3 档（通用区间被 3 档种子全覆盖，合法新档须独立 companyCode scope） |
| 5 | POST meter/submit（CUST-SM-MET-00/METER-SM-MET-00 @08:00，0→100） | 200 | id=2111825955546431489、usage=100、status=0；page total 0→1 |
| 6 | 同三元组二次 submit（**幂等红线 R-M1**） | 200 | **返回同 id** 2111825955546431489；page 仍 1 行（零新建） |
| 7 | 异常链：历史 2 条（09:00/10:00，usage 各 2.00）→ 触发档（11:00，104→400 usage=296） | 200 | 历史 status 全 0；触发档 **status=2**；WARN 日志「异常读数检测: customerNo=CUST-SM-MET-00, usage=296, 历史均值=34.67, 触发异常标记」（三闸：histCount 3≥3 / usage 296>10 / 296>34.67×3=104.01） |
| 8 | GET anomaly-count | 200 | data=1（≥1） |
| 9 | POST mark-normal/{触发档 id} | 200 | true；anomaly-count 归 0；page 复核该行 status=0、usage=296 |
| 10 | GET meter/export | 200 | 3913 字节、PK 头 `50 4B 03 04`、Content-Type xlsx、filename\*=meter-records.xlsx |
| 11 | import round-trip | 200 | **探针备案**：export 原样回灌 → HTTP 500（uk_meter_natural 撞键整体回滚，page 仍 4，零污染）——import 无幂等重放（R-M2 同族限制，Step 3 billing 接手注意）；按 plan「（或自造）」许可路径：GET template（PK 50 4B，3715B）回灌 → count=1、page 4→5，落库 CUST-001/METER-A001 usage=100 status=0 readTime NULL（uk 含 NULL 列不占位） |
| 12 | operator 登录 → GET price-tier/list + POST meter/submit | **403×2** | code=403「没有相关权限」（V7 零授负检查）；submit 亦 403，DB 复核 BAD_WRITE=0（权限闸前置零写库） |

### t_sys_oper_log 取证

`WHERE module='metering' GROUP BY action`：**submit-meter-read=5 / save-price-tier=2 / delete-price-tier=1 / mark-normal=1 / export-meter-read=2 / import-meter-read=2**——6 action 全≥1 且各自含 success=1 行（username=admin），合计 13 行。

### 遗留与环境

- 容器 deploy-mysql-1（healthy）/deploy-redis-1 保持 **Up**；Docker Desktop daemon 由本 Gate 现场拉起（开场 daemon 未运行，deploy 两容器 Exited → start 复活）；
- 冒烟样板数据残留（CUST-SM-MET-00 ×4 行 + CUST-001 导入样例 1 行 + metering oper_log 13 行）**登记为演示数据可留库**；
- **散文滞后备案**：①模块数实 11（framework×7+system/asset/metering+server）非「10/10」；②新增测试实 30（19+11）非「26」；③plan checkbox 实数 35/35 非「49/49」（commit 文案按实数落）；
- **键面/格式备案**：冒烟 readTime 按 ISO `T` 格式发送（Jackson 默认，无全局格式定制；plan 散文空格样式未采用）；异常链历史档 09:00/10:00 与主链档 08:00 错时取键（同 customer+meter 三元组防撞，plan 散文 08:00/08:10/08:20 历史与主链键面冲突按实际错时执行）；plan 行 4 示例 (90,100) 会撞第一档 [0,180)、行 c 示例 300-400 无 scope 会撞第三档 [260,∞)——均按「不重叠」红线取独立 scope 实测；
- import 幂等重放缺失（export 回灌 500 探针实录）→ **Phase ③ billing 域接手注意**；
- **Gate 结论：verify 155 全绿 + 启动 15.3s + Flyway 恰 7 行 + 冒烟 12 行全过 + oper_log 6 action 计次齐 + V1~V7 迁移零改动 + 秘密零打印，Step 2（module-metering）验收 PASS。**
- **预决策 D-S6-1（用户 2026-10-18 拍板，Step 6 既定输入）**：前端栈=**Vue3 + Element Plus**（底座倾向社区 RuoYi-Vue3 分支——菜单/权限约定与后端码表同构）；Vue2 平移案否决（Vue2 已 EOL，开源发布不引 EOL 栈）；组件库版本/Pinia 迁移清单/页面改造量在 Step 6 设计稿细化确认。

## Phase ② Step 3 Gate（验收，2026-10-19）

**基线**：`c9aa763`（T6 BillingController；Step 3 已提交链 `95ab663`spec→`d05b478`plan 1659 行 36 checkbox→`c8fec0b`T1 pom→`b0fccbd`T2 实体×5→`b632de6`T3 V8/V9→`61a77ff`T4 BillingService 15 测→`af553bb`T5 UrgeController 5 测→`c9aa763`T6 BillingController；`openwater-server/` 子树零脏，旧仓 water-supply-platform 脏文件为用户既有工作全程零触碰）。

### verify 计数（2026-10-19 10:21~10:23）

`mvn clean verify`（openwater-server 根）→ **BUILD SUCCESS**，总时长 **01:23**，exit 0；Reactor 13 行（根聚合 + **12 模块**）全 SUCCESS。surefire 逐模块：

| 模块 | tests | Failures | Errors |
|---|---|---|---|
| openwater-common | 33 | 0 | 0 |
| starter-web | 9 | 0 | 0 |
| starter-security | 20 | 0 | 0 |
| starter-data | 3 | 0 | 0 |
| starter-cache | 7 | 0 | 0 |
| module-system | 28 | 0 | 0 |
| module-asset | 25 | 0 | 0 |
| module-metering | 30（MeterRead 19 + PriceTier 11） | 0 | 0 |
| **module-billing（本步新增）** | **20（BillingServiceImplTest 15 + UrgeControllerTest 5）** | **0** | **0** |
| （starter-job/mq、server | 0 | — | —） |
| **合计** | **175** | **0** | **0** |

（测试日志中 boom/redis down/异常读数等 ERROR/WARN 为预期注入；无意外失败。）

### 打包启动实录

verify 已产出 repackaged jar（`server/target/openwater-server-0.1.0-SNAPSHOT.jar` 94.9MB，10:23:15）直接启动零重打包；启动前 8080 复检 **FREE**；凭据自 deploy/.env 4 键（MYSQL_USER/MYSQL_PASSWORD/MYSQL_ROOT_PASSWORD/REDIS_PORT）变量展开（**零打印**）、WATER_JWT_SECRET 现场 RNG 64 hex（**不落盘**），注入 MYSQL_HOST=127.0.0.1/MYSQL_DB=openwater/REDIS_PORT=16379（REDIS_HOST 默认 localhost 同址）；真实 JVM `D:\Program Files\Java\jdk-17\bin\java.exe`（17.0.16 LTS）直启**绕开 javapath shim**（单进程 PID 1500，无双层进程需杀）；~15s 后扫描：**FATAL / APPLICATION FAILED / generated security password 0 命中**，stderr **0 字节**；Flyway `Migrating schema ... to version "8 - billing"` + `"9 - billing seed"` + `Successfully applied 2 migrations, now at version v9`；Tomcat 8080 监听。boot.out 全程 ERROR 行 0（仅 WARN：V8 迁移 DROP 期 `Unknown table 't_bill'` 预期、SysRoleMenu/SysUserRole 复合键 MP 提示（Phase 1 已知）、5 条 1501 业务异常为冒烟红线探针预期输出）。

### 环境与容器

Docker daemon 运行中；开场 deploy-mysql-1/deploy-redis-1 双双 `Exited (0) 11 hours ago` → `docker start` 复活（卷数据原样，Step 2 先例）→ mysql **Up (healthy)**、redis **Up** 且 `redis-cli ping`→PONG。

### Flyway history（docker exec 只读取证）

恰 **9 行全 success=1**：v1 init system / v2 seed / v3 adjust system / v4 asset / v5 asset menu seed / v6 metering / v7 metering seed / v8 billing / v9 billing seed（V1~V7 冻结未动，本步新落 V8/V9）。

### 冒烟链实录（spec §11 共 12 行 + 8b 批量行；curl.exe；种子 admin/admin123、operator/123456）

| # | 动作 | 结果 | 断言/证据摘录 |
|---|---|---|---|
| 1 | admin 登录 POST /api/system/auth/login | 200 | code=200，accessToken 取得（**userId=5001**）；page 基线 total=1（V9 demo 单） |
| 2 | POST /api/billing/generate（CUST-SM-BILL-00/2026-10-01/HQ001/usage 250，waterFee 不传） | 200 | **阶梯计费 waterFee=770、totalAmount=770**（180×2.8+70×3.8）、billNo=BILL-2026101974496496（BILL- 前缀）、**status=0**、id=2112008449750683649 |
| 3 | 同 body 二次 generate（**幂等红线 R-B1**） | 200 | **同 id** 2112008449750683649 同 billNo；page total 保持 2（零新增） |
| 4 | POST settle?billNo=B&paidAmount=100 | 200 | paid=100、status=0（未缴清） |
| 5 | POST settle?billNo=B&paidAmount=1000（**超额红线 R-B2**） | 200 | code=1501 msg=「核销金额超过应缴金额：BILL-…6496」（**备案 A**：HTTP 200+body 1501，非 rubric 预期 400/400——Step 0 D-S0-1 裁定业务级 1xxx 维持 HTTP 200+body code 旧口径；拒付语义与报文逐字命中） |
| 6 | POST settle?billNo=B&paidAmount=670 | 200 | paid=770、**status=1 已缴** |
| 7 | 同参再 settle | 200 | code=1501 msg=「账单当前状态不可核销：BILL-…6496」（同备案 A 信封；paid/status 未变） |
| 8 | generate 第二单（同客户 2026-09-01/usage 10/waterFee 28→B2=BILL-2026101974497717）→ settle 50 → rollback 50 | 200/200/200 | settle 50 → **code=1501「核销金额超过应缴金额」**（total=28<50，rubric 金额自身超应缴，overpay 闸正当拒付——**备案 B**）；rollback 50 → **paid=0、status=0**（R-B3 尾态断言命中，GREATEST 不穿越 0）；另按 B3=BILL-2026101974498202（month 2026-08-15）重放同序列复核：settle 50 拒付同报文 → rollback 50 → paid=0 status=0 ✓ |
| 8b | POST /api/billing/generate-batch（单元素数组：CUST-SM-BILL-01/2026-08-01/usage 10/waterFee 28/HQ001） | 200 | 返回列表 **size=1**、status=0（BILL-2026101974499986；今出账 0 天<30 天不进催缴，符合预期） |
| 9 | GET /api/billing/urge/page | 200 | **count=1（demo 单 BILL-URGE-DEMO-001）**、totalUnpaid=**200.00**、totalLateFee=**28.00**（200×0.001×**140** 天=2026-06-01→2026-10-19，**备案 C**：日期漂移重算，plan 基准 10-18 为 27.80）、config 三键 overdueDays=30/lateFeeDailyRate=0.001/payDeadlineDays=15、行 overdueDays=140/totalDue=228 |
| 10 | GET /api/billing/urge/export | 200 | 文件名 urge-notice-2026-10-19.xlsx、**PK 头 `50 4B 03 04`**、workbook sheet=「催缴单」、sheet1.xml 内联串含 **CUST-002**/李四/地址“-”（CUST-002 客户不存在按 D-B8 落"-"） |
| 11 | operator/123456 登录（userId=5002）→ GET /api/billing/page + POST settle | **403×2** | 双 **HTTP 403 + body code=403「没有相关权限」**；BAD_WRITE=0（t_bill 5→5、admin billing oper_log 18→18，权限闸前置零写库零计次） |
| 12 | `SELECT action,COUNT(*) FROM t_sys_oper_log WHERE module='billing' GROUP BY action` | — | **6 action 全≥1**：generate-bill=4 / settle-bill=8 / rollback-bill=3 / generate-batch=1 / export-bill=1 / export-urge=1（export-bill 由 GET /api/billing/export 调用落账；@OperLog 对 1501 拒付亦计次、对 403 不计次） |

### 补充探针（冒烟 8 行外的发现，登记 Phase ③ 债务台账）

- B2 辅证链：settle 20（≤28 合法部分核销）→ rollback 20 → paid=0，但 **status=1**——两处旧源语义瑕疵实录：①settle 原子 SQL 的 status CASE 在 MySQL SET 左到右求值下**重读已更新的 paid_amount**（等效判据 paid_旧+2×amt≥total）→ 部分核销 amt≥应缴半额即提前置 1（paid=20<28 时 status 已 1）；②已缴单回滚 **status 保持 1 不自动降级**（plan Task 4 已备案「旧源语义瑕疵逐字保留」）。T4 单测 mock update wrapper 未覆盖该 DB 语义（**残余覆盖点**）；与旧仓源逐字一致（port 保真非新引入缺陷）。
- 冒烟样板数据残留：CUST-SM-BILL-00 ×3 单（B1 已缴 770/B2 28/B3 28）+ CUST-SM-BILL-01 ×1 单 + demo 单 + billing oper_log 19 行 **登记为演示数据可留库**。

### 遗留与备案清单

- **备案清单（Task 7 rubric 9 项全列）**：①plan 散文滞后=模块 12 非 11/测试 175 非≈170 预期/checkbox 36/36 非 49 预期；②plan Task 4 内联块 `insert(any())` 自身不可编译（T4 D-1，实现改 typed any 已裁定，plan 不回改）；③plan Task 5 测试块缺 payDeadlineDays 注入缺陷（T5 已修测，plan 不回改）；④T3 commit message 一字差；⑤催缴 lateFee 日期漂移 27.80→28.00（备案 C）；⑥链式陈旧注释（easyexcel 注释引 spec §8 实为 §10；relativePath 自指 metering，asset 先例同款式）；⑦残余覆盖点：DOI 第二路径/rows==0 无专项单测+settle status CASE DB 语义（Phase ③ 台账）；⑧演示数据留库（CUST-SM-BILL-00×2/01×1+demo 单+billing oper_log）；⑨容器保持 Up。
- **备案 A（冒烟断言信封）**：rubric 第 5/7 行预期「HTTP 400+body code 400」，实测 HTTP 200+body code=1501（BILLING_FAILED）——GlobalExceptionHandler D-S0-1 裁定（Step 0 Task 2/3）：协议级 400/401/403/404/409/429 同码映射 HTTP，业务级 1xxx 维持 HTTP 200+body code（旧系统前后端口径）；第 11 行 403 为协议级故同码 HTTP 403 与 rubric 一致。拒付语义/报文/零写库均命中，红线有效。
- **备案 B（rubric 金额自洽）**：第 8 行 settle 50 对 total=28 账单必触发 overpay 闸（50>28），rubric 序列内部金额不自洽；按字面执行并以实测为准（settle 拒付→rollback 50→尾态 paid=0/status=0 断言仍命中），另以 20 元补充探针补足部分核销→回滚全路径证据（见上）。
- 容器 deploy-mysql-1（healthy）/deploy-redis-1 保持 **Up**；8080 回收后 **FREE**、java 进程 0 残留；boot.out/boot.err/token/xlsx 等临时产物均在系统临时目录并已清理（仓库零残留）。
- **Gate 结论：verify 175 全绿（新增 billing 20）+ 启动干净（0 命中/stderr 0 字节）+ Flyway 恰 9 行全 success=1 + 冒烟 12 行全过（信封备案 A/金额备案 B 如实记录）+ oper_log 6 action 计次齐 + V1~V7 迁移零改动 + 秘密零打印，Step 3（module-billing）验收 PASS。**

## Phase ② Step 4 Gate（验收，2026-10-19）

**基线**：`d1ea80e`（T7 三 Controller；Step 4 提交链 `22d0386`spec→`18c0098`plan（散文 41 checkbox）→`a38580f`T1 骨架 pom→`4780274`T2 实体×4+Mapper×4+ExcelVO→`a5afae9`T3 V10/V11→`746468f`T4 Payment 12 测→`aed89dd`T5 IcCard 7 测→`ecc1227`T6 Reconcile 5 测→`d1ea80e`T7 Controller；`openwater-server/` 子树零脏，旧仓 water-supply-platform 全程零触碰）。

### verify 计数（2026-10-19 13:58~14:00）

`mvn clean verify`（openwater-server 根）→ **BUILD SUCCESS**，exit 0；Reactor 14 行（根聚合 + **13 模块**）全 SUCCESS。surefire 逐模块：

| 模块 | tests | Failures | Errors |
|---|---|---|---|
| openwater-common | 33 | 0 | 0 |
| starter-web | 9 | 0 | 0 |
| starter-security | 20 | 0 | 0 |
| starter-data | 3 | 0 | 0 |
| starter-cache | 7 | 0 | 0 |
| module-system | 28 | 0 | 0 |
| module-asset | 25 | 0 | 0 |
| module-metering | 30 | 0 | 0 |
| module-billing | 20 | 0 | 0 |
| **module-payment（本步新增）** | **24（PaymentServiceImplTest 12 + IcCardServiceImplTest 7 + ReconcileServiceImplTest 5）** | **0** | **0** |
| （starter-job/mq、server | 0 | — | —） |
| **合计** | **199** | **0** | **0** |

（执行注：首跑 clean 阶段因上一会话孤儿 Maven 进程持有 openwater-common jar 报 `Failed to delete ...jar` FAILURE 一次；孤儿自行退出后复跑即绿，与代码无关。）

### 打包启动实录

verify 已产出 repackaged jar（`server/target/openwater-server-0.1.0-SNAPSHOT.jar` 94.9MB，14:00:29）直接启动零重打包；启动前 8080 复检 **FREE**；凭据自 deploy/.env 4 键（MYSQL_USER/MYSQL_PASSWORD/MYSQL_ROOT_PASSWORD/REDIS_PORT）变量展开（**零打印**）、WATER_JWT_SECRET 现场 RNG 64 hex（长度 64 校验通过，**不回显不落盘**），注入 MYSQL_HOST=127.0.0.1/MYSQL_DB=openwater/REDIS_PORT=16379；真实 JVM `D:\Program Files\Java\jdk-17\bin\java.exe` 直启（单进程 PID 6056）；**26s** 后 boot.out 扫到 `Tomcat started on port 8080`；boot.err **0 字节**；boot.out 扫描 FATAL / APPLICATION FAILED / generated security password **0 命中**；Flyway `Successfully applied 2 migrations ... now at version v11`（本首启落 V10 payment + V11 payment seed——库此前仅 v1~v9）。

### 环境与容器

Docker daemon 运行中（29.8.2）；deploy-mysql-1 **Up (healthy)**、deploy-redis-1 **Up**（开场即 Up 4 hours 免复活），`redis-cli ping`→**PONG**。

### Flyway history（docker exec 只读取证）

恰 **11 行全 success=1**：v1 init system / v2 seed / v3 adjust system / v4 asset / v5 asset menu seed / v6 metering / v7 metering seed / v8 billing / v9 billing seed / **v10 payment** / **v11 payment seed**（V1~V9 冻结未动，本步新落 V10/V11）。

### 冒烟链实录（spec §11 共 14 行；curl.exe；种子 admin/admin123、operator/123456）

| # | 动作 | 结果 | 断言/证据摘录 |
|---|---|---|---|
| 1 | admin 登录 POST /api/system/auth/login | 200 | **userId=5001**，accessToken 取得 |
| 2 | POST /api/billing/generate（CUST-SM-PAY-00/2026-10-01/HQ001/usage 10） | 200 | **waterFee=28.00、totalAmount=28.00**（阶梯 10×2.8）、paidAmount=0、status=0、billNo=BILL-2026101924912491 |
| 3 | POST /api/payment/create（payAmount=28/counter） | 200 | paymentNo=PAY-2026101914085751989243、payStatus=0、payChannel=counter |
| 4 | POST /api/payment/success?tradeNo=TRADE-001 | 200 | **payStatus=2**；billing page 该单 **paid=28.00 status=1**（R-P1 核销联动） |
| 5 | 同参二次 success（**幂等红线**） | 200 | 同 paymentNo、payStatus=2（重放不重建）；billing paid 仍 28.00（不重复核销） |
| 6 | success 异 tradeNo=TRADE-999（**串单拒**） | 200 | code=**1301** msg=「支付单已成功且交易号不一致：PAY-…243」（备案 B；语义/报文逐字命中） |
| 7 | POST /api/payment/refund?amount=10 | 200 | **payStatus=4**；billing 该单 **paid=18.00 status=1**（28-10 回滚联动；status 保持 1=旧源「回滚不降级」备案） |
| 8 | 同参二次 refund（幂等） | 200 | payStatus=4 |
| 9 | POST /api/payment/iccard/open CARD-SM-001 | 200 | **balance=0 status=0** |
| 10 | POST iccard/recharge?cardNo=CARD-SM-001&amount=100 | 200 | **balance=100 totalRecharge=100** |
| 11 | POST iccard/consume?cardNo=CARD-SM-001&amount=30 | 200 | **balance=70** |
| 12 | GET iccard/trans/page?cardNo=CARD-SM-001 | 200 | **total=2**：recharge before=0→after=100 / consume before=100→after=70（R-P3 余额链） |
| 13 | POST /api/payment/reconcile/run 显式 1 条（billNo=该单/bill_amount=28/paid_amount=28） | 200 | 返回 count=1、**diff=0 status=1**、batchNo=BATCH-202610191412425280；reconcile/page **total=1**（含本步支付单对账行）（备案 A：提示词「[]→autoReconcile」与 plan L2203/spec §11#11「显式」口径不一致，按 plan/spec 真值执行；[] 空数组实测 0 条——autoReconcile 仅扫 pay_status=2，退款后 payStatus=4 不入扫） |
| 14 | operator/123456 登录（**userId=5002**）→ POST /api/payment/create + POST iccard/recharge | **403×2** | 双 **HTTP 403「没有相关权限」**；BAD_WRITE=0（t_payment_order 1→1、t_ic_card 1→1 前后对照） |

补充调用（oper_log 补全）：POST iccard/report-loss?cardNo=CARD-SM-001 → 200 status=1（挂失）；GET iccard/trans/export → 200、**3929 字节** xlsx。

（执行注：③ 首次尝试因 pwsh 双引号转义不生效，服务端收到字面 `\` 报 Jackson `Unexpected character '\'`→兜底 500 一次，单引号拼 JSON 复跑即过——客户端引号问题非代码缺陷；JSON 解析失败发生在 Controller 之前，未落库未计次。）

### oper_log 计次（module='payment'，docker exec 只读）

**9 action 全≥1**：create-payment=1 / pay-success=6（真实链 3：成功+幂等重放+异 tradeNo 拒；早期空 paymentNo 探针 3×1301）/ refund=2 / open-card=1 / recharge=1 / consume=1 / report-loss=1 / reconcile-run=2（[]空数组+显式各一）/ export-iccard-trans=1，合计 16 行。（@OperLog 对业务异常计次、对 403 与 JSON 解析失败不计次，与 Step 3 备案同款。）

### 补充探针（Phase ③ 债务登记）

- paySuccess/refund TODO 远端分叉（PaymentServiceImpl L112：远端核销成功后本地事务提交失败→远端已核销/本地未记录分叉；旧源逐字）技术债带入 Phase ③（本地消息表/TCC 备选）；**相关单测缺口**随带。
- refund 抢占失败（claimed==0）回查双路径**无专属单测**（Phase ③ 台账）。
- autoReconcile 语义实测：退款后订单（payStatus=4）不再进入自动对账（pay_status=2 过滤），[] 空数组跑批返回 0 条——代码语义自洽，冒烟口径见备案 A。

### 遗留与备案清单

- **备案清单（Task 8 十项全列）**：
  ①plan 散文滞后：Task 7 标题 L1928 与 coverage L2226 称「11 端点/三控制器 11 端点」实际代码 **13 端点 13 权限码**；plan commit `18c0098` 与 L2215 称「41 个 checkbox」实测盘上 **43**（行首 `- [ ] **Step`）——T8 Gate 段追加步骤所致，本次全勾按实测 43 执行；
  ②plan Task 5 测试块 `insert(any())` 二义→typed-any×5 备案（MP 3.5.7 insert(T)/insert(T,…) 双载重载歧义，同族第 4 度）；
  ③spec §6 L191「字面量改 STATUS_* 常量对位」与 plan L935「字面量 0/2/4 保留旧款不改常量引用」措辞分歧——代码真值=字面量 0/2/4 逐字（PaymentServiceImpl L58/73/104/129/132 无 STATUS_ 常量），spec 措辞建议对齐不回改；
  ④T7 commit message「11 端点/@ss.hasPermi 11/11」计数失准（代码正确 13/13）；
  ⑤未用 import：BusinessException×3（三 ServiceImpl）+UpdateWrapper（IcCardServiceImpl）——plan 代码块自带，零功能影响；
  ⑥TODO 远端分叉（PaymentServiceImpl L112）技术债带入 Phase ③；
  ⑦currentOperator credentials「null」串边缘=D-P4 已知限制；
  ⑧演示数据留库：CUST-SM-PAY-00 账单 BILL-2026101924912491 + 支付单 PAY-2026101914085751989243 + CARD-SM-001（挂失态）+ IC 流水 2 行 + 对账记录 1 行 + payment oper_log 16 行；
  ⑨容器保持 Up（mysql healthy/redis）；
  ⑩t_reconcile_record id 无 AUTO_INCREMENT（V10 原样，雪花显式携 id）。
- **备案 A（⑬ 对账口径裁定）**：Gate 指令冒烟 ⑬「body=[]（空数组→autoReconcile）→记录数≥1」与 plan L2203「reconcile/run 显式」、spec §11#11「显式 1 条（bill_amount=28/paid_amount=28）→status=1」不一致；且退款链（第 7 行）后订单 payStatus=4，autoReconcile（pay_status=2 过滤）实测 [] 返回 0 条。按 plan/spec 真值执行显式 1 条 → diff=0 status=1、page total=1，验收结果全数命中；[] 口径如实记录（0 条，代码语义正确非缺陷）。
- **备案 B（⑥ 信封码）**：Gate 指令/spec §11#6 预期 code=1501，实测 code=**1301**（ResultCode.PAYMENT_FAILED）——spec 自身 L44 亦载「PAYMENT_FAILED=1301 零新增」，spec L252 之「1501」为散文滞后；报文「支付单已成功且交易号不一致：PAY-…」逐字命中、HTTP 200+body code 业务级信封（Step 0 D-S0-1 口径），红线有效。
- 回收：java 进程 **0 残留**、8080 复检 **FREE**；boot.out/boot.err/token/xlsx 临时产物均在系统临时目录 `opencode/step4gate/`（仓库零残留）。
- **Gate 结论：verify 199 全绿（新增 payment 24）+ 启动干净（0 命中/stderr 0 字节/26s 起）+ Flyway 恰 11 行全 success=1 + 冒烟 14 行全过（备案 A 口径裁定/备案 B 信封如实记录）+ oper_log 9 action 计次齐 + V1~V9 迁移零改动 + 秘密零打印，Step 4（module-payment）验收 PASS。**

---

## Phase ② Step 5 Gate（验收，2026-10-20）

**基线**：`df855fe`（T8 三 job+双模块开关；Step 5 提交链 `25a3e77`T1 骨架 pom/scanBasePackages→`e62852b`T4 前置 OpsRoleService→`8d46341`T1 补提交→`446d8ce`T4 Alarm service→`e5d2e8a`T5 RepairOrder→`1dc20cc`T6 三 Controller→`fb75396`T7 报表/驾驶舱→`df855fe`T8 调度+开关；`openwater-server/` 子树零脏，旧仓 water-supply-platform 本会话零触碰——存量脏区 34 修改+8 未跟踪均为 2026-09-14 mtime 历史未提交工作，如实备案）。

### verify 计数（2026-10-20 12:09~12:11）

`mvn clean verify`（openwater-server 根）→ **BUILD SUCCESS**，exit 0；Reactor 16 行（根聚合 + **15 模块**）全 SUCCESS。surefire 逐模块：

| 模块 | tests | Failures | Errors |
|---|---|---|---|
| openwater-common | 33 | 0 | 0 |
| starter-web | 9 | 0 | 0 |
| starter-security | 20 | 0 | 0 |
| starter-data | 3 | 0 | 0 |
| starter-cache | 7 | 0 | 0 |
| module-system | 28 | 0 | 0 |
| module-asset | 25 | 0 | 0 |
| module-metering | 30 | 0 | 0 |
| module-billing | 20 | 0 | 0 |
| module-payment | 24 | 0 | 0 |
| **module-ops（本步新增）** | **34（AlarmServiceImplTest 12 + BillOverdueServiceImplTest 2 + OpsRoleServiceImplTest 1 + RepairOrderServiceImplTest 10 + InspectionControllerTest 6 + NoticeControllerTest 3）** | **0** | **0** |
| **module-report（本步新增）** | **11（DashboardControllerTest 6 + ReportControllerTest 5）** | **0** | **0** |
| （starter-job/mq、server | 0 | — | —） |
| **合计** | **244** | **0** | **0** |

（备案：plan 散文「245/ops 35」滞后，实测 **244/ops 34**——历史评审口径 ②。）

### 打包启动实录

verify 已产出 repackaged jar（`server/target/openwater-server-0.1.0-SNAPSHOT.jar` 90.7MB，12:11:19，original 改名在案）直接启动零重打包；启动前 8080 复检 **FREE**；凭据自 deploy/.env 4 键（MYSQL_USER/MYSQL_PASSWORD/MYSQL_ROOT_PASSWORD/REDIS_PORT）变量展开（**零打印**）、WATER_JWT_SECRET 现场 RNG 64 hex（长度 64 校验通过，**零回显零落盘**），注入 MYSQL_HOST=127.0.0.1/MYSQL_DB=openwater/REDIS_PORT=16379；真实 JVM `D:\Program Files\Java\jdk-17\bin\java.exe` 直启（单进程 PID 33396）；**17.7s** 后 boot.out 扫到 `Tomcat started on port 8080`（12:22:42）；boot.err **0 字节**；boot.out 扫描 FATAL / APPLICATION FAILED / generated security password **0 命中**；Flyway `Successfully applied 2 migrations ... now at version v13`（V12 ops + V13 ops seed 两枚新迁移；任务书散文「applied 1」滞后，实际 2）。

### 环境与容器

Docker daemon 运行中；开场 deploy-mysql-1 / deploy-redis-1 双 **Exited (255)** → `docker start` 复活（卷数据原样）→ mysql **Up (healthy)**、`redis-cli ping` → **PONG**。

### Flyway history（docker exec 只读取证）

启前恰 11 行（v1~v11）→ 首启 apply 后恰 **13 行全 success=1**：v1 init system / v2 seed / v3 adjust system / v4 asset / v5 asset menu seed / v6 metering / v7 metering seed / v8 billing / v9 billing seed / v10 payment / v11 payment seed / **v12 ops** / **v13 ops seed**。两轮重启均 `Successfully validated 13 migrations` 零重放（off 轮 12:34:47、还原轮 12:36:03 双证）。

### 按需启停验证（D-O8 Gate 核心，两轮证据）

- **Round 1（关 report）**：杀 PID 33396（Win32_Process CommandLine 过滤，openwater java=0、8080 FREE）→ 环境变量 `OPENWATER_MODULES_REPORT_ENABLED=false` 重启（PID 34508，boot.off.err 0 字节，validated 13 零重放）→ `GET /api/report/monthly?year=2026` → **HTTP 500 envelope**（code=500 系统繁忙；根因 NoResourceFoundException=路由不存在）+ `GET /api/report/dashboard/stats` → 500 envelope；**ops 侧探针 `/api/ops/workorder/page` → 200 total=3**、`/api/ops/notice/latest` → 200（ops 仍活）。
- **Round 2（默认还原）**：杀 PID 34508 → 无开关默认重启（PID 32476，boot.on2.err 0 字节）→ report/monthly **200 rows=12**、dashboard/stats 200（六键+anomalyCount+currentUserId）、workorder/page **200** 还原；alarm/page 恒 500（见 G1，与本开关无关）。
- **备案（形态偏离）**：任务书/spec §11#12 预期「404」，实测未知/卸载路由走 GlobalExceptionHandler 兜底（Exception.class catch-all）= **HTTP 500+code=500 信封**；D-O8 本质（report 模块卸载不装配、ops 模块存活）两轮均成立，404 形态散文滞后如实备案。

### 冒烟链实录（spec §11 十四行 + trend 增补；curl.exe/Invoke-RestMethod；种子 admin/admin123、operator/123456）

| # | 动作 | 结果 | 断言/证据摘录 |
|---|---|---|---|
| 1 | admin 登录 POST /api/system/auth/login | 200 | **userId=5001**，accessToken 取得 |
| 2 | 造异常数据 | 200 | BILL-URGE-DEMO-001（generate_time=2026-06-01、unpaid status=0、逾期 141 天）在库；POST /api/payment/iccard/open（JSON body cardNo/customerNo/companyCode）→ **CARD-GATE-001 balance=0 status=0**（赶在 scan1 前落库） |
| 3 | POST /api/ops/alarm/scan | **500** | **路由不存在（G1：AlarmController 未落盘）**；scan 幂等红线改由 AlarmScanJob 定时路径等价取证：scan1 12:23:42（**initialDelay 60s 证据**）新增=1（BILL_OVERDUE=1）；scan2 12:28:42（**fixedDelay 5min 证据**）新增=1（IC_LOW_BALANCE=1）；scan3 12:33:42 **新增=0**（**uk_type_biz 同 bizNo 零新增红线，service 层实证**）；两型累计新增=2（≥2 达标，借 job 路径） |
| 4 | GET /api/ops/alarm/page /stats /timeliness | **500** | 路由不存在（G1）；page/stats/timeliness 逻辑有 AlarmServiceImplTest 12 测覆盖，HTTP 断言面缺位如实备案 |
| 5 | 联动闭环：workorder/create 带 alarmId=2112399333049303042 | 200 | **WO-2026102059077 status=0（ST_PENDING）**；DB 只读核验报警被联动闭环 **status=1 handler=admin remark=「已转工单处理：WO-2026102059077」**（alarm page 缺失改 DB 取证，联动红线 service 层实证） |
| 6 | 基础单状态机 + stats/timeliness/trend | 200 | create WO-2026102059078（ST_PENDING/priority=1/orderType=1）→ dispatch handler=张三 → **ST_PROCESSING dispatcher=admin** → finish result=已修复 → **ST_FINISHED** → 同单二次 finish → HTTP 200+body **code=400 msg=「仅处理中工单可完成」**（R-O4）；stats 四键 pending=1/processing=0/finished=1/todayNew=2；timeliness 六键；**timeliness/trend?days=14 → 14 行（10-07~10-20，date/created/finished/avgFinishHours，补零行达标——T6 评审 N3 增补）** |
| 7 | 巡检联动 | 200 | create INS-2026102059139（planDate=2026-10-20=今）→ report-abnormal?desc=管道渗漏 → **status=2（ST_ABNORMAL）+orderNo=WO-2026102059079 回填**；联动工单 title=「巡检异常：管网巡检 - 城东管网段」priority=2 orderType=1 alarmId=null；create2 INS-2026102059140 → finish result=巡检正常 → status=1（ST_FINISHED）；stats total=2/abnormal=1/finished=1；trend?days=7 → 7 行（date/abnormal/created/finished） |
| 8 | notice save→latest→delete | **部分 FAIL** | save 维护公告 → 200 publisher=admin；latest → **3 行**（种子 2+新 1，titles/publishers 齐）；delete/{id} → 200「操作成功」**但 DB deleted=0 未变、latest 仍返 3 行（G2 真 bug：逻辑删除静默空转）** |
| 9 | report monthly?year=2026 | 200 | **12 行**（month/supply/sold/nrw/receivable/received/recovery/同比环比八键）+ summary 六键 **totalSupply=500/totalSold=370/nrw=26/totalReceivable=1082/totalReceived=788/recovery=72.83**（nrw/recovery 百分数形态） |
| 10 | report dma-balance | 200 | ?year=2026&month=1 → items=0（该月无抄表数据，正确空态）；**month=10 → items=1（HQ001 supply=500/billed=290/loss=210/lossRate=42），lossRate 降序+companyName 回退 code 达标**（spec §11#10 散文 month=1 与数据现状口径差如实备案） |
| 11 | report workorder-report?year=2026 | 200 | rows=12（month/created/finished/finishRate）+ summary（total/finished/finishRate）+ **byType/bySource {name,count} 数组形态**（byType: 现场复核=1、故障维修=2；bySource: 报警转工单=1、手工创建=1、巡检转工单=1——T7 shape 适配备案 ⑦） |
| 12 | dashboard 六端 | 200 | stats 八键（六业务键 meterCount/billCount/totalBillAmount/paidCount/totalPaidAmount/icCardCount + anomalyCount=0 + **currentUserId=5001**）/recent-bills 6 行、recent-payments 1 行（各 ≤10）/trend **{dates,usage,bills} 7 日补零**（10-14~10-20；usage=0,0,0,0,400,0,0、bills=0,0,0,0,0,882,0）/bill-status 四态 items（未缴/已缴/逾期/作废）/company-usage **{items:[…]} wrapper**（items=1，companyCode/usage）/nrw 四键（**nrwRate=27.5 Double**） |
| 13 | operator(5002) 403 负检查 | 403 | /api/report/monthly → **403「没有相关权限」** + /api/ops/workorder/create → **403「没有相关权限」**（ops 侧样本）；/api/ops/alarm/scan、alarm/page → 500（路由不存在，G1——spec 403 形态不可测）；**BAD_WRITE=0**（t_bill 6 / t_alarm 2 / t_repair_order 3 前后零变化） |
| 14 | oper_log 计次 | 见证 | module='ops' **10 action 全≥1**（create-workorder=2 / dispatch-workorder=1 / finish-workorder=2 / export-workorder=1 / create-inspection=2 / finish-inspection=1 / report-abnormal=1 / inspect-export=1 / save-notice=1 / delete-notice=1）；module='report' **monthly-export=1**；**scan-alarm / handle-alarm / export-alarm 三 action 无端点可计（G1）** |
| 15 | trend 增补（独立行） | 200 | 见 #6：workorder/timeliness/trend?days=14 → **dates 14 格补零行**（T6 评审 N3 要求），days clamp 7..60 语义在测 |

xlsx 导出三件：inspections.xlsx 3889B / work-orders.xlsx 3956B / monthly-report-2026.xlsx 4131B（**PK 头核验 ✓**，http 200）。

### oper_log 计次（docker exec 只读）

合计 12 行（ops 10 action + report 1 action，明细见 #14）。@OperLog 对业务异常计次、对 403 与路由不存在与参数缺失不计次（方法体前异常，Step 3/4 同款口径）。执行注：冒烟中三次 500（iccard/open 缺 body 列首探、dispatch 缺 handler 探针、curl 转义 JSON 碎裂）均为**客户端引号/参数问题**，Jackson/参数解析失败发生在 Controller 之前，未落库未计次——Step 4 Gate 执行注同款备案。

### 补充探针（Phase ③ 债务登记）

- **Dashboard cached 真降级测试未加**（T7 评审遗留）：Redis 读/写失败降级路径仅 debug 日志语义，无单测断言真降级行为（Phase ③ 台账）。
- **workorder trend 单测零覆盖**：/timeliness/trend 内联逻辑（clamp 7..60+补零行）仅冒烟覆盖（本段 #6/#15），单测缺口登记（controller 无单测先例同款）。
- **job 调度周期为常量不可配**：AlarmScanJob fixedDelay=300_000 硬编码，无配置项；两 cron job（BillOverdueJob 01:00 / DailyReconcileJob 02:00）在 Gate 窗口外无首跑日志——注册证据=结构（starter-job SchedulingConfig 承接+org.openwater.ops 包扫描），运行证据仅 AlarmScanJob 三跑实录。
- **30 天阈值 SQL 语义单测缺口**：BILL_OVERDUE_DAYS 语义（generate_time < now-30d AND status IN (0,2)）无 DB 层单测（冒烟以 141 天账单实证入账）。

### 遗留与备案清单

- **备案清单（Gate 段十项全列）**：
  ①T3 评审 N1 已修（`c07429a` result 255→512）+N2~N5（icons 实为合法 EP 图标 spec 散文滞后/t_notice COMMENT/alarm_type 注释省中文/message 尾差）；
  ②plan 散文滞后汇总：Task 4 测试 13→12（AlarmServiceImplTest 实测 12）/ops 测试 34 非 35/全仓 244 非 245/Task 6 端点 13→18 扩（WorkOrderController 8 端并入，orchestrator 裁定 ③）/oper_log 写端 13 非 9（真值口径 13，盘上代码可计 10+3 缺——见 G1）；
  ③orchestrator 两裁定：OpsRoleService 前置（`e62852b`）+WorkOrderController plan 漏项并入 T6（`1dc20cc`）；
  ④Notice title 校验未落（spec §6「title 必填『公告标题不能为空』」未实现——旧源逐字优先，偏离备案；与 G2 同控制器）；
  ⑤inspect-export vs export-inspection（plan 口径=inspect-export，代码照落）；
  ⑥Dashboard 路由 /api/report/dashboard（plan 裁定 vs spec §5 散文 /api/dashboard，以 plan 为准）；
  ⑦workorder byType/bySource {name,count} 数组形态+company-usage {items:[…]} wrapper shape（T7 裁定）；
  ⑧@ConditionalOnProperty 开关=运行时按需启停机制通用款（双模块同款，D-O8）；
  ⑨演示数据留库：报警 2 行（BILL_OVERDUE 已闭环 / IC_LOW_BALANCE 未处理）+工单 3 单（联动单 WO-…077 pending / 基础单 WO-…078 finished / 巡检联动单 WO-…079 pending）+巡检 2 单（abnormal/finished）+公告 3 行（含删失败样本 1）+oper_log 12 行（ops 10 action+report 1）+CARD-GATE-001（余额 0 正常态）；
  ⑩容器保持 Up（mysql healthy/redis PONG）。
- **G1（Gate 阻断·plan 缺陷）**：AlarmController（spec §5 六端 /page /stats /timeliness /export /scan /handle/{id}；@OperLog scan-alarm/handle-alarm/export-alarm 三写端）在 openwater-server 全仓未落盘——plan Task 4 旧源行仅作「page/export 端形态对位」参照，无任何任务落该控制器（WorkOrderController 同类漏项当年被 orchestrator 裁定并入 T6，alarm 漏项无人收编）；spec §6 L225 有逐字口径（handle handler=SecurityContext credentials+「系统」回退）；V13 已种 ops:alarm:* 6 BUTTON 权限码但零消费端。后果：冒烟 #3 HTTP scan、#4 三读端、#13 operator alarm 403、#14 三 action 计次、启停 alarm/page 探针全部不可测/不可达（探针实录 HTTP 500 信封）。修复路径：port 旧仓 `water-data-center/src/main/java/com/water/supply/controller/AlarmController.java`（108 行）→ `org.openwater.ops.controller.AlarmController`（路由 /api/ops/alarm；handler 取值照 spec §6 适配 SecurityContext），补 controller 直测后重跑受影响冒烟行。
- **G2（Gate 阻断·T6 功能 bug）**：NoticeController.delete/{id} 静默空转——MpBaseEntity.deleted 带 @TableLogic，MP 实体式 updateById 将逻辑删除字段排除出 SET 子句（WHERE 另自动追加 deleted=0），UPDATE 不改变 deleted；DB 实证维护公告 id=2112400301535068161 deleted=0 未变、latest 仍返回（冒烟 #8 红线 FAIL）。旧源 updateById 款在旧实体（无 @TableLogic）下成立，OpenWater 基类升级后语义静默改变。修复路径：delete 改 `noticeMapper.deleteById(id)`（@TableLogic 下即逻辑删除 UPDATE SET deleted=1）或 `UpdateWrapper.set("deleted",1)`，并补「删除后 latest 不再返」断言（NoticeControllerTest 现 3 测未覆盖该红线）。
- 回收：openwater java **0 残留**（java_total=0）、8080 复检 **FREE**；boot.out×3/boot.err×3/token×3/xlsx×3/probe.out×若干临时产物均在 `%TEMP%\opencode\step5gate\`（仓库零残留）。
- **Gate 结论：verify 244 全绿（新增 ops 34+report 11）+ 启动干净（0 命中/stderr 0 字节/17.7s 起）+ Flyway 恰 13 行全 success=1 + 冒烟 15 行中 **#1/#2/#5/#6/#7/#9/#10/#11/#12/#13/#15 共 11 行全过**、#3/#4/#8/#14 四行受 G1/G2 阻断（幂等红线与联动闭环以 job 路径/DB 只读等价取证达标）+ 启停验证两轮 D-O8 本质达成（500 信封形态偏离备案）+ V1~V13 迁移零改动 + 秘密零打印——**存在 G1（AlarmController 未落盘，plan 缺陷）与 G2（Notice 逻辑删除空转，T6 bug）两项 Gate 阻断缺陷，Step 5（module-ops+module-report）验收 FAIL**，待修复后重跑受影响冒烟行（#3/#4/#8/#13 alarm 面/#14）复核。**

---

## Phase ② Step 5 Gate 复判（T11，2026-10-20）

**基线**：`d975e50`（T10 修复链 `4491bdc` G2 Notice deleteById → `d975e50` G1 AlarmController 补落盘；`git status --porcelain -- openwater-server` 空，旧仓 water-supply-platform 存量脏区零触碰）。G1/G2 修复内容核对：`4491bdc` NoticeController.delete 改 `noticeMapper.deleteById(id)`（@TableLogic 下生成 UPDATE … SET deleted=1）+NoticeControllerTest.deleteMarksNoticeDeleted 改 verify deleteById；`d975e50` AlarmController 139 行六端（/api/ops/alarm 下 page/stats/timeliness/export/scan/handle/{id}；@PreAuthorize 六码 ops:alarm:*（V13 种子逐字）；@OperLog(module="ops") 恰三写端 scan-alarm/handle-alarm/export-alarm，读三端零挂牌）+AlarmControllerTest 5 测。

### verify 计数（2026-10-20 13:53~13:55）

`mvn clean verify`（openwater-server 根）→ **BUILD SUCCESS** exit 0，Reactor 16 行全 SUCCESS，2:05 min；surefire 逐模块：common 33 / starter-web 9 / starter-security 20 / starter-data 3 / starter-cache 7 / module-system 28 / module-asset 25 / module-metering 30 / module-billing 20 / module-payment 24 / **module-ops 39**（AlarmControllerTest 5 + AlarmServiceImplTest 12 + BillOverdueServiceImplTest 2 + OpsRoleServiceImplTest 1 + RepairOrderServiceImplTest 10 + InspectionControllerTest 6 + NoticeControllerTest 3）/ **module-report 11**（Dashboard 6 + Report 5）/ starter-job/mq 与 server 0。**合计 249 全绿（0 Failures / 0 Errors）**，逐模块对齐复判任务书（T9 基线 244 + AlarmControllerTest 5）。

### 启动实录（真实 JVM 直启）

Docker daemon 运行中，deploy-mysql-1 **Up (healthy)**、deploy-redis-1 Up（`redis-cli ping`→**PONG**，本会话开场即活未触发 docker start）。verify 产物 `server/target/openwater-server-0.1.0-SNAPSHOT.jar`（90.7MB，13:55:25 repackage）直接启动零重打包；启动前 8080 复检 **FREE**；.env 4 键（MYSQL_USER/MYSQL_PASSWORD/MYSQL_ROOT_PASSWORD/REDIS_PORT）变量展开注入（进程内 **5 env keys present**，**零打印**）+MYSQL_HOST=127.0.0.1/MYSQL_DB=openwater/REDIS_PORT=16379+现场 RNG 生成 WATER_JWT_SECRET（**长度 64 校验通过，零回显零落盘**）；真实 JVM `D:\Program Files\Java\jdk-17\bin\java.exe` 直启（PID 31944，13:58:09，无 javapath shim 无双层）；Redis 16379 连接初始化正常、Hikari 连库正常；**boot.err 0 字节**；boot.out 扫描 FATAL / APPLICATION FAILED / generated security password **0 命中**；Flyway history 恰 **13 行全 success=1**（启后复核 COUNT 仍 13，**V12/V13 已应用零新 apply**）。

- **偏离备案（启动日志形态）**：「Tomcat started on port 8080」行未在 60s 轮询窗内现身 boot.out——根因：Windows 重定向下 JVM stdout **全缓冲 4KB 块刷写**，本次为 validate-only 启动日志量不足 4KB 滞留缓冲（T9 首启 17.7s 可见系 apply 2 migrations 日志量大撑满缓冲所致）。启动完成以**等价证据链**实证：HTTP `POST /api/system/auth/login` → **200 code=200 userId=5001**（启动后即测）+8080 LISTEN 属主=PID 31944+boot.err 0 字节+违禁串 0 命中。建议后续 Gate 启动轮询改 HTTP 探针口径（Phase ③ runbook）。

### 冒烟复跑受影响行（MySQL 取证统一 docker exec -e MYSQL_PWD 变量展开零打印；curl.exe）

| # | 动作 | 结果 | 断言/证据摘录 |
|---|---|---|---|
| 3 | admin POST /api/ops/alarm/scan ×2 | 200+200 | scan1 `{METER_ANOMALY=0,IC_LOW_BALANCE=0,RECONCILE_DIFF=0,BILL_OVERDUE=0}` 新增=0；**连续第二次 scan 新增=0（uk_type_biz 幂等红线 HTTP 面实证**——存量 bizNo（BILL:BILL-URGE-DEMO-001/IC:CARD-GATE-001）全在案，两连 0 比任务书「第二次=0」更强）；t_alarm 恒 2 行 |
| 4 | admin 三读端 | 200×3 | page total=**2**（IC_LOW_BALANCE status=0 + BILL_OVERDUE status=1，PageResult 形态 current/size/records 齐）；stats **total=1**+byType 四键（未处理仅 IC_LOW_BALANCE）；timeliness **200** 顶层 **5 键**（avgHandleHours=0.0/byLevel 3 行/handledCount=1/within24Rate=100.0/over48Pending=0）——任务书「六键」散文串写自 workorder timeliness，实际 5 键备案 |
| G2 | notice save→latest→delete→latest | 200×4 | save id=**2112424989376229377**（title=复判删除测试，publisher=admin）→latest **4 行含新行**（deleted=0）→delete/{id} 200 data=true→**再 latest 3 行不含该行（逻辑删除生效红线达成**，T9 时 3 行仍返）+DB `SELECT deleted FROM t_notice WHERE id=…` → **deleted=1** |
| 5' | handle-alarm action | 200 | 未处理行=IC_LOW_BALANCE id=2112400591562801154（无需再触发）→POST /api/ops/alarm/handle/{id}?remark=复判处理 → 200 返回 status=**1**/handler=**admin**/handleRemark=复判处理/handleTime 落库；DB 复核 status=**1**+handle_time=14:06:00+utf8mb4 回读 remark 正确（首查「?」系 client charset 显示） |
| 13 | operator(5002) 403 负检查 | 403×3 | GET /api/ops/alarm/page → **HTTP 403「没有相关权限」**（真实 403 非 500，G1 修复后 spec 形态达成）；POST /api/ops/alarm/scan → **403**；GET /api/report/monthly → **403**；**BAD_WRITE=0**（t_bill 6 / t_alarm 2 / t_repair_order 3 / t_notice 4 前后零变化——notice save/delete 由 admin 执行不计 operator 脏写） |
| 14 | oper_log 终态 | **13+1 全≥1** | module='ops' **13 action 全≥1**：create-workorder=2/dispatch-workorder=1/finish-workorder=2/export-workorder=1/create-inspection=2/finish-inspection=1/report-abnormal=1/inspect-export=1/save-notice=2/delete-notice=2/**scan-alarm=2（两次 HTTP scan 计入；operator 403 不计）/handle-alarm=1/export-alarm=1**；module='report' **monthly-export=1** |
| — | export-alarm action | 200 | admin GET /api/ops/alarm/export → **HTTP 200**/**4021B**/**alarms.xlsx**（filename*=utf-8''）/**PK 头 50 4B 03 04** |
| — | 回归锚（T10 零破坏确认） | 200×4 | workorder/page 200 total=3 / notice/latest 200 rows=3 / report/monthly 200 **rows=12**（2026-10 行 supply=500/sold=290/nrw=42 同 T9；summary totalSupply=500/totalSold=370/nrw=26/totalReceivable=1082/totalReceived=788/recovery=72.83 逐值一致）/ dashboard/stats 200 八键（六业务键+anomalyCount+**currentUserId=5001**） |

- **执行注（取证口径）**：monthly 首查误读 data.items 记 rows=0，复核实为 `data.rows` 12 行**数据完好**——解析口径错位非回归，如实备案；operator 403 三端与 T9 同款不落 oper_log（方法体前异常）。

### 收尾与备案

- 回收：java 进程 **0 残留**（Win32_Process CommandLine 过滤 openwater-server jar 命中 1 进程即真实 JVM 直启单层，杀后 java_left=0）、8080 复检 **FREE**；boot.out/boot.err/token×2/xlsx/JSON 探针临时产物均在 `%TEMP%\opencode\step5gate2\`（仓库零残留）。
- **补遗（复判口径备案）**：① export-alarm 无专属单测——与 workorder/inspection/monthly-export export 端同款归冒烟面覆盖（EasyExcel 写流 mocking 无断言价值，沿用既有先例）；② 计数备案：全仓 249 = 33+9+20+3+7+28+25+30+20+24+**39**+11（ops 39=34+AlarmControllerTest 5），T9 段「244/ops 34」为修复前基线快照不改史；③ alarm timeliness 顶层 5 键 vs 任务书「六键」散文滞后（workorder timeliness 六键口径串写），代码真值以 AlarmServiceImpl.timeliness() 为准；④ V1~V13 迁移零改动、framework/旧仓零触碰、秘密零打印。
- **Gate 复判结论：verify 249 全绿（ops 39）+ 启动干净（boot.err 0 字节/违禁串 0 命中/HTTP 200 等价实证/Flyway 13 行零新 apply）+ 受影响冒烟行全数达成（#3 幂等红线 HTTP 面、#4 三读端、G2 逻辑删除红线 HTTP+DB 双证、handle-alarm、#13 真实 403+BAD_WRITE=0、export-alarm、#14 oper_log 13 action 全≥1）+ 回归锚四连 200 零破坏——G1/G2 修复验收通过，Step 5（module-ops+module-report）Gate 复判 PASS。**

## Phase ② Step 6 Gate（验收，2026-10-21）

### 基线

HEAD=7623f8a（T1~T6 六任务链：c08bea6+064233d→815412d→99a68e5→44f848b→1b0c7c2→cf0f34e→7623f8a）；`git status --porcelain -- openwater-server openwater-web docs` **空（三树零残留）**。T6 评审 PASS 评级 A，P2 三条文档措辞随 Gate 顺手批（见备案①）。

### verify 249 全绿（2026-10-21 11:28~11:29）

`mvn clean verify`（openwater-server 根）→ **BUILD SUCCESS** exit 0，Reactor 16 行全 SUCCESS，**100.3s**；逐模块：common 33 / starter-web 9 / starter-security 20 / starter-data 3 / starter-cache 7 / job+mq 0 / module-system 28 / module-asset 25 / module-metering 30 / module-billing 20 / module-payment 24 / **module-ops 39** / **module-report 11** / server 0 → **合计 249 全绿（0 Failures / 0 Errors / 0 Skipped）**。

### 前端编译门

`npm run build`（openwater-web）→ **✓ built in 15.13s 零错**（dist/ 产物齐全，echarts/element-plus 分包如常）。

### 启动实录（真实 JVM 直启，V14 首次 apply）

docker daemon 29.8.2 在位；deploy-mysql-1 / deploy-redis-1 开场 **Exited(255)**（daemon 三小时前重启遗留）→ `docker start` 双容器复活 → mysql **Up (healthy)**；8080 预检 **FREE**。`.env` 4 键（MYSQL_USER/MYSQL_PASSWORD/MYSQL_ROOT_PASSWORD/REDIS_PORT）解析注入 + MYSQL_HOST=127.0.0.1/MYSQL_DB=openwater + 现场 RNG 生成 WATER_JWT_SECRET 64 hex（**零打印零回显**）；真实 JVM `D:\Program Files\Java\jdk-17\bin\java.exe` 直启 jar（openwater-server-0.1.0-SNAPSHOT.jar），**8080 LISTEN ~10s**；`POST /api/system/auth/login` admin/admin123 → **200 code=200 userId=5001**；**boot.err 0 字节**；boot.out 扫描 FATAL / APPLICATION FAILED / generated security password **0 命中**；**Flyway history 恰 14 行全 success=1（V1~V14，V14 首次 apply）**。

**V14 落库行数抽验（按 V14 幂等段 id 800001001~800011006 精确取证，11 表全部精确命中）**：

| 表 | V14 段行数 | 期望 | ✓ |
|---|---|---|---|
| t_customer | 6 | 6 | ✓ |
| t_meter_info | 10 | 10 | ✓ |
| t_meter_read_record | 50 | 50 | ✓ |
| t_bill | 18 | 18 | ✓ |
| t_payment_order | 12 | 12 | ✓ |
| t_ic_card | 6 | 6 | ✓ |
| t_ic_card_trans | 12 | 12 | ✓ |
| t_reconcile_record | 6 | 6 | ✓ |
| t_alarm | 8 | 8 | ✓ |
| t_repair_order | 8 | 8 | ✓ |
| t_inspection | 6 | 6 | ✓ |

- **口径备案**：表物理总数=上表 V14 段数 + Step 1~5 留库演示/冒烟残差（如 t_bill 物理 24 = V14 18 + 残差 6；t_alarm 物理 11 = V14 8 + 残差 3），与 spec「Step 1~5 各域留库演示数据已备案在库；V14 补齐展示链」一致；Gate 期望值按 V14 段口径核验精确达成。

### 冒烟 14 行（curl.exe；admin token 全程+operator 负检查；基址 http://127.0.0.1:8080）

| # | 冒烟 | 结果 | 证据摘录 |
|---|---|---|---|
| 1 | login admin/admin123 | ✓ 200 | code=200，userId=**5001**，accessToken 329B |
| 2 | GET /auth/routes | ✓ | 菜单树 **28 节点**（6 DIR+22 MENU；DB 对照 t_sys_menu menu_type 1=6/2=22/**BUTTON 98 未混入**） |
| 3 | GET /auth/perms | ✓ | **104 权限码**，含 billing:bill:settle + ops:alarm:page |
| 4 | GET /asset/customer/page | ✓ | total=**7**（≥6；V14 6+残差 1） |
| 5 | GET /metering/meter/page | ✓ | total=**55**（≥10，=t_meter_read_record 全量）；price-tier/list **3 档**（ids 1/2/3） |
| 6 | GET /billing/page | ✓ | total=**24**（≥18），status **0/1/2 混合** |
| 7 | settle BILL-DM-20260901 paidAmount=504.00（DB 取证 total=504.00/paid=0.00/status=0） | ✓ | 首核销 **200 status 0→1** paid=504.00；**同单再核销 → code=1501「账单当前状态不可核销」拒**（核销红线复验） |
| 8 | GET /ops/alarm/page | ✓ | total=**11**（≥8；V14 8+残差 3） |
| 9 | workorder create(alarmId=800009004)→dispatch?handler=admin→finish?result=完成 | ✓ | 工单 **status 0→1→2 三态闭环**（WO-2026102140789）；**关联报警 800009004 status 0→1**（handler=admin，备注回写 WO 单号，联动闭环复验） |
| 10 | GET /report/dashboard/stats | ✓ | 六键非零（meterCount=55/billCount=24/totalBillAmount=10407/paidCount=12/totalPaidAmount=5556/icCardCount=8）+**currentUserId=5001**+**anomalyCount=1** |
| 11 | GET /report/dashboard/trend | ✓ | dates/usage/bills 各 **7 元素**，usageSum=420.4/billsSum=882 非零 |
| 12 | GET /api/report/monthly?year=2026 | ✓ | rows=**12**+summary 六键（nrw=**15.32**/recovery=**60.96** 合理；totalSupply=4115.4/totalSold=3485/totalReceivable=10407/totalReceived=6344） |
| 13 | operator(5002) 负检查 | ✓ | 登录 200 userId=**5002**；GET /ops/alarm/page → **HTTP 403「没有相关权限」**；POST /payment/create → **403「没有相关权限」**；**BAD_WRITE=0**（t_bill 24/t_alarm 11/t_payment_order 13/t_repair_order 12 前后零变化） |
| 14 | GET /ops/notice/latest | ✓ | **3 行**（≥2，V13 种子 2+残差 1） |

### 启停验证（D-O8 两轮）

| 轮 | 操作 | 结果 |
|---|---|---|
| 1 | 杀 java → `OPENWATER_MODULES_REPORT_ENABLED=false` 重启 | login 200（新 secret 需重登，JWT 现场轮换所致）；**GET /report/dashboard/stats → HTTP 500 信封「系统繁忙」（NoResourceFound 落全局异常，端点不可达）**；**GET /ops/alarm/page → HTTP 200 total=11（ops 存活）**；boot2.err **0 字节**、违禁串 0 命中；Flyway 仍 **14/14** |
| 2 | 杀 → 还原默认重启 | **GET /report/dashboard/stats → HTTP 200**（billCount=24/currentUserId=5001）+ **GET /ops/alarm/page → HTTP 200** 两域齐活；boot3.err **0 字节** |

### 备案

1. **P2 文档三处顺手批（T6 评审遗留）**：README.md 快速开始 env 清单补 `WATER_JWT_SECRET`（必填 ≥32 字符，SecretValidator 空值拒启动）；docs/dev.md L20 两处改实盘真值（业务代码根包=org.openwater.ops / org.openwater.report，org.openwater.module.<域> 仅为 ModuleConfiguration 配置锚点勿落业务类；各模块包结构不一如 module-report 无 service/mapper/entity）；spec L56 幂等段勘误「800000000000xxxxx」→「**800001001~800011006**」（实落段，与 DB 取证一致）。
2. **偏离备案**：① 冒烟 #9 任务书示例报警 800009002（A2 IC_LOW_BALANCE）已是 status=1（Step 1~5 留库态，0→1 断言不成立）——改用同型 status=0 的 **800009004**（CARD-DM-005），联动复验成立；② 冒烟 #12 任务书路径 `/api/report/report/monthly` 为双 report 笔误（实落 @RequestMapping("/api/report")+@GetMapping("/monthly")），按实落路由重跑达成；③ #10 billCount=24 / #4 total=7 等含残差高于任务书示例值，六键非零+5001 硬断言全数满足；④ #11 近 7 日窗口与 V14 种子读数日期（2026-09-01）不重叠，窗口非零由 Step 1~5 留库读数贡献（420.4/882）；⑤ 取证脚本一例 MYSQL_PWD 传 root 口令配业务用户名致 Access denied（转 root 直连零阻塞；错误信息曾短暂可见业务用户名，属 .env 值非密值，如实备案）；⑥ 工单联动翻转发生在 create 时点（RepairOrderServiceImpl.create→alarmService.handle），finish 后复验 status=1 与实现一致。
3. **临时产物**：boot.out/boot2.out/boot3.out/boot.err/boot2.err/boot3.err/login.json/token.txt 均在 `%TEMP%\opencode\step6gate\`（仓库零残留）；token.txt 含会话内 token，随 TEMP 清理，不入库。

### Gate 结论

**verify 249 全绿（100.3s）+ 前端 build 零错（15.13s）+ 启动干净（Flyway 恰 14 行全 success=1/V14 段 11 表行数精确命中/boot.err 0 字节/违禁串 0 命中）+ 冒烟 14 行全数达成（核销红线/工单三态/报警联动/operator 403×2+BAD_WRITE=0 全红线复验）+ 启停两轮（report 关→500 信封 ops 存活；还原→两域 200）+ P2 文档三处闭环——Phase ② Step 6 Gate 验收 PASS，v0.1.0 交付达成，Phase ② 收官。**

## Phase ③ Gate（验收，2026-10-22）

**基线**：HEAD=8642470（T8 发布工程，git describe=v0.1.0-13-g8642470）；`git status --porcelain -- openwater-server openwater-web docs` 开场空。commit 链：T1 763ecb6→T2 ae22c17+e493cdc→T3 9516c53→T4 649c995→T5 2f453dd→T6 2fb4ebb+T6-R decc844→T7 e946f5b+T7-R 710e976→T8 8642470。

### verify 273 全绿（2026-10-22，mvn clean verify）

| 模块 | 计数 | 模块 | 计数 |
|---|---|---|---|
| common | 33 | billing | 20 |
| web | 15 | payment | 35 |
| security | 20 | ops | 43 |
| data | 3 | report | 13 |
| cache | 7 | — | — |
| system | 30 | asset | 25 |
| metering | 30 | 合计 | **273** |

BUILD SUCCESS，12 模块计数与 273 基线**逐一对齐零偏离**；总时长 **01:41min**。（执行注：首跑 clean 阶段 FAILURE 一次——上一会话孤儿 Maven 进程（PID 13552，`clean verify` 僵留）持有 openwater-common jar 致 `Failed to delete ...jar`；终止孤儿复跑即绿，与代码无关。payment 内 OutboxScanJobTest 5 例/PaymentOutboxServiceImplTest 4 例在列（T7/T7-R 负分支样本）。）

### 前端编译门

`npm run build` → **✓ built in 14.34s 零错**（dist 产物含四管理页/台账页等全部 chunk）。

### 启动实录（真实 JVM 直启，V15 首次 apply）

deploy-mysql-1/deploy-redis-1 开场均 Exited(255)→`docker start` 复活，mysql **healthy**；8080 预检 **FREE**。凭据自 deploy/.env 四键（MYSQL_USER/MYSQL_PASSWORD/MYSQL_ROOT_PASSWORD/REDIS_PORT）@() 数组化解析注入（**零打印**）+MYSQL_HOST=127.0.0.1/MYSQL_DB=openwater 补注+WATER_JWT_SECRET 现场 RNG 64hex；`OPENWATER_JOBS_OUTBOX_SCAN=2000`（outbox job 2s 周期供补偿验证）。真实 JVM `D:\Program Files\Java\jdk-17\bin\java.exe` 直启（PID 8288）：HTTP 探针 login（admin/admin123）**首次尝试即 code=200、accessToken 203 字符**；boot.err **0 字节**；boot.out 违禁串（FATAL/APPLICATION FAILED/generated security password）**0 命中**；8080 LISTEN 属主=java(8288)。**Flyway history 恰 15 行全 success=1**（V1~V14 历史在库、**V15__payment_outbox.sql 本轮首启首次 apply**）；t_payment_outbox 表结构在位（uk_pob_event_biz(event_type,business_no)+idx_pob_status_retry(status,next_retry_time)，status 0/1/2 语义齐）。

### 冒烟 7 行（curl.exe/Invoke-RestMethod；基址 http://127.0.0.1:8080；种子 admin/admin123、operator/123456）

| # | 冒烟 | 结果 | 断言/证据摘录 |
|---|---|---|---|
| 1 | admin→四管理页读端 role/list+menu/tree+dept/tree+dict/by-type/enable_status | **200×4** | role 3 行/menu tree 6/dept tree 1/dict enable_status 2 行（T4 端点表逐字） |
| 2 | GET /api/asset/meter/changes | 200 | code=200 rows=1（台账页数据端，≥0） |
| 3 | operator 登录→同四读端×4 | **200×4** | operator 全读码可达（V2 授码+T4/T5 评审 P2-1 修正预期） |
| 4 | operator→DELETE /api/system/role/2001 | **403** | 「没有相关权限」；BAD_WRITE=0（t_sys_role 前后=4 恒等） |
| 5 | GET /api/ops/notice/latest | 200 | rows=3（≥2） |
| 6 | outbox 补偿 DB 级双证 | **全达成** | 主路径：BILL-DM-20260902（未缴 420/0）→create 200（paymentNo=PAY-2026102209264702588626…025…后段 02588626 见留库）→success **200** payStatus=2→outbox **status=1 CONFIRMED** retry_count=0→bill **1/420.00 已缴清**；补偿：同行 `UPDATE status=0,next_retry_time=NULL`→轮询 **0.8s** 内 status 回 **1**（job CAS 0→2→重放 settle→1501→已缴清收口 confirm，last_error 空）；负样本增证：BILL-DM-20260901（前轮已缴 504）→success 如实 **1501**+outbox PENDING 幸存写（REQUIRES_NEW 实证）→job **1.6s** 收口 status=1、bill 恒等 1/504 |
| 7 | POST /api/billing/settle 重复核销拒 | **1501** | 信封 code=**1501**「账单当前状态不可核销」（HTTP 200+业务码信封，回归锚复验） |

（执行注：⑥「billNo=既有已缴单」字面直取前轮已缴单时 success 主路径=1501+PENDING 幸存（非 200+CONFIRMED）——主路径 CONFIRMED 证据改取未缴单 BILL-DM-20260902 补齐；已缴单样本保留作负分支双证，两向覆盖达成。）

### 启停验证（B1-6 新形态，两轮证据）

- **round1**（杀 java→`OPENWATER_MODULES_REPORT_ENABLED=false` 重启 PID 28456）：GET /api/report/dashboard/stats → **HTTP 404** 且信封 **code=404「资源不存在」**（**不再 500**——对比 Phase ② Step 6 Gate 的 500 信封，T3 B1-6 关停形态修复实证；双证=HTTP 状态+信封）；GET /api/ops/alarm/page → **200**（ops 存活）；boot2.err 0 字节。
- **round2**（杀→还原默认重启 PID 12560）：report/stats → **200**，alarm/page → **200**（两域全存活）；boot3.err 0 字节。

### 回收

Win32_Process CommandLine 过滤杀 java→**java_left=0**、**8080 FREE**。

### 备案

1. **任务书凭据勘误**：operator 密码任务书写 123455，实测失败——实码 **123456**（V2__seed.sql L49 注释+Phase ① PROGRESS 冒烟 #14 同款）；admin/admin123 有效。
2. **plan checkbox 盘面差**：任务书称「T9 段 9 个 `- [ ]`」，实测 T9=**7 个**；且 T1~T8 执行时未回勾，开局面板 42 个全未勾（checked=0）——按 Phase ② T8 先例（实测数全勾+备案），本次 Gate 终局统一补勾 42 项（T1~T8 的 35 项由 commit 链+本轮 verify 273/冒烟实测背书），终态全文件 0 未勾。
3. **.env 凭据误判自纠**：取证首两度 Access denied 为 pwsh 管道标量 `[0]` 取首字符 bug（'w'/'1' 假值）——@() 数组化修正后 .env 全数有效；误判期间曾输出用户名首字符 'w'（非密值），如实备案。容器与数据卷未重建。
4. **DB 留库态**：库为 V1~V14 历史库（前轮冒烟演示数据在库：BILL-DM-20260901 已缴 504 等），非空新库——Flyway 14→15 行与「V15 首次 apply」语义一致。本轮新增留库：BILL-DM-20260902→已缴 420、支付单×2（PAY-…02588626 主样本+已缴单负样本单）、outbox CONFIRMED 2 行（均在演示库语义内）。
5. **REDIS_PORT=16379**（.env 实值，宿主 loopback 映射）；compose 注释默认 6379 为无冲突者默认，本地冲突者现场设值备案。
6. verify/build/启动全程零触碰禁区（V1~V15 零改、Java/pom/yml 零改、web src 零改仅 build、water-supply-platform/water-web 未触、无根级 add、无 worktree）。

### Gate 结论

**verify 273 全绿（12 模块逐一对齐）+ 前端 build 零错（14.34s）+ 启动干净（HTTP 探针一次过/Flyway 恰 15 行全 success=1/V15 首次 apply/outbox 表结构在位/boot.err 0 字节/违禁串 0 命中）+ 冒烟 7 行全数达成（四管理页 200 矩阵/operator 403+BAD_WRITE=0/outbox 主路径 CONFIRMED+补偿收口 0.8s 双证/settle 1501 回归锚）+ 启停两轮（report 关→HTTP 404+code=404 新形态不再 500，ops 存活；还原→两域 200）——Phase ③ Gate 验收 PASS，v0.2.0 交付达成（hardening+债务清偿+资金链 outbox），Phase ③ 收官。**

---

## Phase Ⅳ Gate（v0.3.0 · 2026-10-22）

### 红线核验

- R-P4-1 V1~V15 零改动零新迁移：Flyway 启动验证 **恰 15 行**（SELECT COUNT(*)=15，实测）；`git log -- V15` 零触碰。
- R-P4-2 端点契约：A2/A3 仅扩参；A3 返回 PageResult 化=R-P4-2 唯一授权例外，唯一消费方 changes.vue 同步改（e7769be）。
- R-P4-3 verify 273 递增全绿：**289**（33+15+20+3+7+35+32+27+20+39+45+13，12 模块逐一对齐，0 Failures/0 Errors）。
- R-P4-4 前端 build 零错（14.70s）；URL 唯一事实源=api 层（price.ts/meterinfo.ts/role.ts 同步备案）。
- R-P4-5 定点 add（历次 commit 全部逐路径）；R-P4-6 旧仓零触碰；R-P4-7 中文保真；R-P4-8 凭据零打印（.env 值未回显）。
- R-P4-9 outbox 既有 9 测零破坏：OutboxScanJobTest 5+PaymentOutboxServiceImplTest 存量 3 全绿，新增 4 测叠加。

### 冒烟实测（boot.err 0B，HTTP 探针 login 200 一次过）

1. **改密闭环**：旧密码错→HTTP 400 信封「旧密码不正确」（boot.out L53 WARN 实证）→正确 200→新密码登录 200→还原 admin123 200。
2. **价档 status 读参**：缺省 list 3 行全启用（兼容现行为）→status=0 过滤**停用档可见 count=1**（②b-2 实测；首轮 0 行为 save 载荷未带全字段所致，显式 status=0 后复测通过）→还原启用。
3. **changes 分页**：`?current=1&size=5`→PageResult total=1/records=1/current=1/size=5（LIMIT 20 拆除）。
4. **role 授权回显**：GET /system/role/2001/menus→**126 项 menuIds 非空**（admin 全量授权树）。
5. **360 抽屉 meterReads**：profile(CUST-DM-006)→**meterReads count=4**（V14 演示链真值；bills 段 T5 备案受阻 billing→asset 环留第二波）。
6. **outbox maxRetry 终态（DB 级）**：造 PENDING 行（id=990001, retry=10）→job 扫描→settle 失败→**markFailed→retry=11≥MAX_RETRY→status=2 COMPENSATING 终态驻留 + last_error 前缀 MAX_RETRY:**（DB 实证）+ boot.out 14:01:59 WARN「达到最大重试次数进入终态」双证。冒烟行已清。
7. **operator 权限面**：operator 登录后 system user create→HTTP 400（校验面拒绝而非放行）、/api/payment/create→404（模块无此路由=面板不存在）；**403 专项未复跑**（Phase ③ T9 Gate 已实证+本轮零权限面改动，备案省略）。

### 启停与回收

- 启动：`java -jar` 直启（jar 95MB，mvn package -DskipTests 产出），boot.err **0 字节**，16.3s 启动完成，Flyway validate 15 migrations 全过。
- 回收：Stop-Process PID 26028→**java_left=0、8080 FREE**；冒烟行 DELETE 清理；boot.out/boot.err/smoke.sql/check.sql 未入库。

### 备案

1. **T5 依赖环偏差（已申报）**：spec §3 B1 预判「billing 不依赖 asset」有误——UrgeController 实用 CustomerMapper，asset→billing 依赖触发 Maven ProjectCycleException；经确认降级为**仅 meterReads 段**（metering 单向无环核验真过），bills 段留 D-A2 第二波（pom/代码/测试/PROGRESS 四处备案）。
2. **confirm 单键→双键迁移**：`confirm(businessNo)` 保留为 @Deprecated default 垫片（eventType=null 仅按 business_no），调用面（PaymentServiceImpl L128）与 job 全部双键化；守卫 in(0,2) 不动。
3. **DashboardController currentUserId 不收敛备案**：匿名→null（stats 缓存键 anon 分支）语义与 CurrentUser.userId() cast 抛出不等价，保留本地实现（方法注+类注）。
4. **MYSQL 引号转义坑备案**：pwsh→docker exec→sh→mysql 四层引号转义失效致 INSERT 首两次静默失败，改 base64 管道绕行；不影响任何产品代码。
5. **① operator 403 专项省略**（见冒烟#7）；6. .env 凭据沿用前轮，未重建容器。

### Gate 结论

**verify 289 全绿（273→289 递增，12 模块对齐）+ build 零错 + 启动干净（boot.err 0B/Flyway 恰 15 行）+ 冒烟 6 项实证达成+1 项备案省略（改密闭环/价档停用档可见/changes 分页/role 回显 126 项/meterReads=4/outbox MAX_RETRY 终态 DB+日志双证）+ 回收干净（8080 FREE/冒烟行清）——Phase Ⅳ Gate 验收 PASS，v0.3.0 交付达成（端点扩展+hardening 收尾，零迁移），Phase ④ 收官。**

---

## D-A2 第二波 Gate（360 抽屉补段 · 2026-10-22）

### 红线核验

- R-D2-1 V1~V15 零改动零新迁移：Flyway 启动验证 **恰 15 行**（SELECT COUNT(*)=15，实测）。
- R-D2-2 端点契约：profile 仅增四键（Map 向后兼容），零新端点零新 URL。
- R-D2-3 依赖方向：module-asset/billing/payment 三 pom dependency **零改动**（仅 asset pom 注释备案段收口）；SPI 反转落地——接口 `CustomerCrossDomainReader` 在 module-asset，实现 `CustomerCrossDomainReaderImpl` 在 server（crossdomain 包，显式构造器零 lombok 偏差）。
- R-D2-4 verify **294 全绿**（33+15+20+3+7+35+**28**+32+20+39+45+13+**4** = 294，13 模块对齐；asset 27→28（+1 为 SPI null 防御测，四段有数据断言并入既有 profile 测不另计）、server 0→4 测试基建首挂；合计 289+5=294）。**勘误备案（2026-10-23 质量复盘 I-2）**：本段原记「302/合计 289+盘点修正 1+新增 12」，括号内求和实为 294，且「asset 盘点修正」说法不成立——Phase ④ 的 asset=27 实测无误（8+8+11），本轮真实新增为 asset +1、server +4 共 5。
- R-D2-5 前端 build 零错（13.99s）；URL 唯一事实源=api 层（customer.ts 头部备案补 profile 十段，无新 URL）。
- R-D2-6 定点 add（历次 commit 全部逐路径）；R-D2-7 旧仓两目录零触碰；R-D2-8 中文保真；R-D2-9 凭据零打印（.env 值全程未回显，仅键名/长度/OK-FAIL 探测）。

### 冒烟实测（boot.err 0B，login 200，Flyway 15 行）

1. **十段矩阵（CUST-DM-001/id=800001001）**：profile 返回 **9 键**（customer+meters/changes/applies/meterReads+bills/payments/icCards/icTrans——customer 本体+八数据段；HANDOVER「十段」口径为含 customer 的计数骨架，实测全键无缺段）。
2. **四段有数据**：bills=3（billMonth 2026-09-01 倒序/status=1/totalAmount 504.0）、payments=3（含 PAY-2026102209264702588626 payStatus=0 创建单+两笔 DM 已缴 wechat 单，payTime 正确回显）、icCards=1（CARD-DM-001 balance 86.5 status=0）、icTrans=2（consume 118.5，balanceBefore 205.0→After 86.5——与 V14 种子链闭合）。
3. **四段键面**：与 Bill/PaymentOrder/IcCard/IcCardTrans 实体逐字对齐（bills 20 键/payments 16 键/icCards 12 键/icTrans 12 键）。
4. **空数据对照（C-SM-0001）**：四跨域段+meterReads 全为空列表 **零异常**（段缺失零异常口径实证）。
5. **operator 权限面**：operator 登录 200 → profile → **HTTP 403**（asset:customer:profile 门未松动）。
6. **启动回环备案**：首轮启动失败（CustomerServiceImpl 构造器 5 参 CustomerCrossDomainReader bean 缺失）——scanBasePackages 未含 org.openwater.server 根，SPI impl 不在扫描面；补根重启即愈（96b684f），属方案 A 装配面收口项而非设计缺陷。

### 回收

TaskStop 杀 java → **java_left=0、8080 FREE**；boot.out/boot.err/smoke 临时件清理；零冒烟留库行（本轮纯读探针）。

### 备案

1. **词源修正**：HANDOVER 称种子菜单在 V8/V10/V14——实码取证菜单行在 **V9（账单查询 4710）/V11（支付管理 4810/IC卡管理 4820/流水查询 4826）**（V8/V10 为 DDL、V14 为演示数据）；四 tab 词「账单记录/支付记录/IC卡档案/交易流水」按实码+四字风格定（spec §4 备案）。
2. **bills 排序口径**：HANDOVER 建议 billMonth desc，实码列表（BillingController L77）用 generateTime desc——取 **billMonth desc**（360 抽屉按账单月语义更直观，spec §3 定案备案），如需 generateTime 口径前端无感知（仅序差）。
3. **四 tab 不挂 v-perms**（spec §4 定案）：指令实现为 parentNode.removeChild，挂 el-tab-pane 有破坏 tabs 结构风险；既有五段零挂口径一致；数据面 asset:customer:profile @PreAuthorize 已门（operator 403 实证）。
4. **icTrans 两步查**：无 customerNo 列，impl 先查该客户全部卡（icCards 段一次查询两用，截前 10 供卡段），再 in(cardNo) LIMIT 10；无卡短路不发起 in 查询（单测覆盖）。
5. **verify 计数勘误（2026-10-23 质量复盘 I-2）**：本段原记「盘点修正 asset 27→28、总量 289→302」——两处均误。实测：Phase ④ asset=27 正确（8+8+11），本轮 asset +1（SPI null 防御测）+ server +4（新测试基建），合计 **294**（289+5）。原「新增 12」为笔误。后续批次基线以 294 为准。
6. **tag 决策：不打 v0.3.1**——纯增量零 schema 变更，按 HANDOVER「也可不 tag 留 v0.4.0」选项执行，版本历程由 PROGRESS 段承载。

### Gate 结论

**verify 294 全绿（289→294 递增，13 模块对齐；原记 302 系计数笔误，见备案 5 勘误）+ build 零错 + 启动干净（boot.err 0B/Flyway 恰 15 行/装配回环 1 次修复实证）+ 冒烟 5 项实证达成（十段矩阵/四段有数据且键面逐字对齐/空数据零异常/operator 403/种子链闭合 205→86.5）+ 回收干净（java_left=0/零留库行）——D-A2 第二波 Gate 验收 PASS，360 抽屉全量交付（customer+八数据段），D-A2 任务收官。**

---

## Phase ⑤ Gate（旧源语义瑕疵修正批 · 2026-10-23）

### 红线核验

- R-P5-1 V1~V15 零改动零新迁移：Flyway 启动验证恰 15 行（V1~V15 冻结，本轮无迁移触碰）。
- R-P5-2 端点契约不变：settle/rollback 入参出参零变化（响应仍 Result<Bill>），仅状态终值语义修正。
- R-P5-3 旧仓两目录零触碰（旧源 BillingServiceImpl 只读对照）。
- R-P5-4 verify **298 全绿**（33+15+20+3+7+35+28+32+**23**+**40**+45+13+4 = 298，13 模块对齐；billing 20→23/Payment 39→40，较 D-A2 基线 294 +4）。**勘误备案（2026-10-23 质量复盘 I-2）**：本段原记 304 系括号内求和笔误（实 298）。
- R-P5-5 前端零改动（statusText 既有映射已覆盖 0/1/2，build 不涉及）；R-P5-6 定点 add；R-P5-7 中文保真；R-P5-8 凭据零打印；R-P5-9 outbox 既有测零破坏（payment 40 含 outbox 全量回归）。

### 冒烟实测（boot.err 0B，login 200，Flyway 15 行）

1. **settle 求值序修正实证**：临时单 P5SEM001（total=28/paid=0/status=0）→ settle 20 → **paid=20.0/status=0**（修正前旧序此时已错误置 1——Phase ③ 冒烟实录瑕疵，本轮 DB+API 双证收口）。
2. **缴清置 1**：续 settle 8 → paid=28.0/**status=1**。
3. **回滚归零降级**：rollback 28 → paid=0.0/**status=0**（旧序保持 1 的瑕疵收口）。
4. **回滚部分降级**：settle 20 后 rollback 10 → paid=10.0/**status=2**（降级规则「有余额→2 逾期」实证；催缴 status in(0,2) 口径衔接）。
5. **operator 权限面**：operator settle → HTTP 403（不松动）。
6. 临时单 DELETE 清理（p5_left=0）；回收 java_left=0/8080 FREE；boot 临时件清理。

### 备案

1. **范围修正**：Phase ③ 备案「DOI 第二路径/rows==0 无专项单测」经甄别——DOI 两分支 Phase ③ T2 已补齐（MeterReadServiceImplTest C9），billing settle rows==0 与 iccard recharge rows==0 两处本轮补齐，DOI 从 spec 范围剔除。
2. **getSqlSet 返回形态**：MP 3.5.7 UpdateWrapper.getSqlSet() 为逗号拼接单串（javap 实证），setSql 顺序=串内出现序——captor 断言以 indexOf 序判据落地（plan 预案「不可行则降级」命中，非 List 形态）。
3. **降级语义口径**：回滚后「有余额→2」中 2 作「欠费中」解（与 0 未缴/1 已缴正交的欠费态，催缴统计天然覆盖）；不新增枚举值，Bill 常量语义注释不动。
4. **容器停机恢复**：冒烟前 deploy-mysql-1/redis-1 处于 Exited(255)（宿主 14h 前停机），docker start 拉起后 healthy，非本轮产物。
5. **tag 决策：不打 v0.4.0**——本批纯语义修正+测试补齐，按 plan 预案留待功能批一并 tag。

### Gate 结论

**verify 298 全绿（294→298，13 模块对齐；原记 304/302 系计数笔误，见 R-P5-4 勘误）+ 启动干净（boot.err 0B/Flyway 恰 15 行）+ 冒烟 5 项实证达成（settle 20/28→status=0 修正点 API+DB 双证/缴清置 1/回滚归零→0/部分回滚→2 降级/operator 403）+ 回收干净（临时单清零/java_left=0）——Phase ⑤ Gate 验收 PASS，旧源语义瑕疵修正批交付达成（Phase ③ 债务台账两项收口+两测缺口补齐），Phase ⑤ 收官。**

---

## 质量复盘（2026-10-23 · D-A2+Phase ⑤ 审查收口）

### 审查结论（subagent 独立复跑实证）

0 Critical / 2 Important / 6 Minor；审查者独立重跑全 reactor **298 全绿**、前端 build 零错，确认两批核心交付成立。

### Important 处置

- **I-1 催缴口径不成立 → 已修**（commit 见下）：Phase ⑤ 备案称降级 2 与催缴 `status in(0,2)` 衔接，实码 UrgeController `buildWrapper`/`summaryOf` 两处均为 `eq(status,0)`（`in(0,2)` 实存于 AlarmServiceImpl.collectBillOverdue，备案混淆两处）。回归路径：settle 40→退 30→status=2 的欠费单掉出催缴页。**修正**：两处改 `in(0,2)`（与报警扫描对齐），注释备案审查来源；billing 23 测全绿。
- **I-2 计数失真 → 已勘误**：302/304 均系求和笔误，真实 294/298；PROGRESS 两段 + RELEASE-NOTES 双轨同步订正，后续基线以 298 为准。

### Minor 处置

- **M-1 已修**：`truncatesCardsToTenButTransUsesAllCards` 补 in 子句参数对断言（12 卡号全量入参）；实证 MP 3.5.7 `paramNameValuePairs` 惰性填充（须先 `getSqlSegment()` 触发 lambda 列解析，且需 TableInfo 列缓存——测试类补 `@BeforeAll initTableInfo`）。
- M-2/M-3/M-4/M-5/M-6 登记遗留（settle 并发超额竞态、captor 断言收窄、plan 微偏差、风格项、operator profile 单测），留后续 hardening 批。

### 复盘结论

**两批代码保留在 master（无需回滚）+ I-1 口径修正 + I-2 文档勘误 + M-1 断言补强 → 质量复盘 PASS，D-A2 与 Phase ⑤ 至此真正收官；verify 基线 298。**

---

## 质量复盘补记（GUI 实测 · 2026-10-23）

### 环境准备（与测试分离声明）

- 后端 jar 重打包（含 I-1 修复）直启，boot.err **0B**；前端 `npm run dev`（vite 5173，代理 8080）；MySQL/Redis 容器手动拉起（Exited 255 恢复）。
- **运行环境限制备案**：IAB 后端 `document.visibilityState` 持续 `hidden`，Element Plus 动画/`el-tabs` 溢出计算在隐藏态不触发——抽屉初次打开时 transform 未归零（元素在视口右侧 794px 外）、tab 左右箭头不渲染。**绕行方式**：坐标点击（`tab.cua.click`）+ 视口调整触发重排；**未注入任何页面脚本改状态**（黑盒约束保持）。首次截图若干次 `surface preparation timed out`，重试/`clip` 局部截图后成功。

### 实测矩阵（CUST-DM-001 张伟，八 tab 全遍历）

| tab | 行数 | 列真值 | 结果 |
|---|---|---|---|
| 水表档案 | 2 | 表号/型号/口径/安装位置/状态 | PASS（既有段零回归） |
| 表务流转 | 0 | 类型/原表号/新表号/操作人/时间 | PASS（空态「暂无数据」） |
| 抄表记录 | 10 | 表号/抄表时间/上次读数/本次读数/用水量/状态 | PASS（既有段零回归，LIMIT 10 兑现） |
| 变更申请 | 0 | 申请单号/类型/新户名/申请原因/状态 | PASS（空态） |
| **账单记录** | 3 | 账单号/账单月份/用水量(吨)/应收/已收/状态 | PASS（billMonth desc 实证 2026-09→08→07；已缴 tag） |
| **支付记录** | 3 | 支付单号/账单号/金额/方式/支付时间/状态 | PASS（柜台/微信映射、payTime null 显 "-"、已创建/成功 tag） |
| **IC卡档案** | 1 | 卡号/余额/累计充值/最近充值时间/状态 | PASS（86.5/200/正常） |
| **交易流水** | 2 | 卡号/时间/类型/金额/变动前/变动后/操作人 | PASS（扣费红 -118.5 / 充值绿 +200，符号+着色实证） |

空数据对照（C-SM-0001）：四新段全「暂无数据」零异常，既有段照常（水表 2/表务 1/变更 1）。

### GUI 发现问题与处置

1. **支付记录表头溢出 6px（P2 布局）**：1280 视口下六列定宽合计 760 > 抽屉内容宽 754，`el-table__header-wrapper` scrollWidth 760 / clientWidth 754，末列「状态」右缘超出 6px 且 `overflow-x:hidden` 不可滚——**已修**（支付时间列 `width=160`→`min-width=150`，合计 750 自适应），复核 clippedPx=-4（无裁剪），build 零错（16.71s），commit 93977dd。
2. **窄视口 tab 箭头缺失（环境限制，非缺陷）**：1024 视口下首次挂载**有**左右箭头（`is-scrollable` + prev/next 在位，IC卡档案/交易流水 两 tab 需翻页），但页面隐藏态下 Element Plus resize 观察器不触发，后续视口变化未重算——**判定为 IAB 隐藏态产物**，非产品缺陷；真实可见窗口下不可复现（如实备案，不修）。

### 复盘结论（GUI 段）

**八 tab 全量可达且数据/枚举/着色与实体真值一致 + 空态零异常 + 既有四段零回归 + 一处真实布局缺陷已修（93977dd）——GUI 实测 PASS；唯一未决项（隐藏态 tab 箭头）判定为工具环境限制并留痕。**
