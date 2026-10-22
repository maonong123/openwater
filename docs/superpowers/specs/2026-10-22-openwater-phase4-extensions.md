# OpenWater Phase Ⅳ：端点扩展+hardening 收尾 spec（2026-10-22）

## 1. 范围与授权

- **P4-A 端点/读扩展批（先行）**+**P4-B hardening 补刀批**；一 spec 一 plan 连续执行；终点 **tag v0.3.0**（pom 保持 SNAPSHOT 不改）。
- **本批授权四处新端点**（打破「零新端点」的唯一一批）：自助改密/价档 status 读参/changes 分页/角色授权回显——全部复用现有表，**零迁移（无 V16）**。
- V1~V15 冻结；旧仓两目录零触碰；openwater-web src 允许改。

## 2. P4-A 四件定稿

| # | 项 | 后端 | 前端 | 测试 |
|---|---|---|---|---|
| A1 | 自助改密 | `PUT /api/system/auth/password` body `{oldPassword,newPassword}`：旧密码 bcrypt 校验错→400「旧密码不正确」；通过→新密码加密更新+@OperLog(module="system",action="change-password")；不挂权限码（任何认证用户改自己） | MainLayout 恢复改密下拉+弹窗（T5 砍除面恢复，改调新端点）；profile 页「密码安全」文案恢复自助口径 | service 2~3 测（旧密码错/成功更新/新密码规则若现有校验复用） |
| A2 | 价档读扩展 | `GET /metering/price-tier/list` 扩可选 `status` 参数：null/缺省=仅启用（**兼容现行为**）；0/1=按值过滤 | price 页补状态筛选下拉（全部/启用/停用）→停用档可见→再启用走既有编辑弹窗 status switch——**B2-5 读路径盲区收口** | service 2 测（缺省仅启用/status=0 过滤） |
| A3 | 表务台账分页 | `GET /asset/meter/changes` 扩 `current/size`（默认 1/20）→返回改 **PageResult\<MeterChange\>**（唯一消费方=前端 changes.vue 同步改=授权破坏性变更；无参调用行为兼容） | changes.vue 真分页（el-pagination+total；内存分页代码拆除） | controller/service 2~3 测（默认参/显式参/total 正确） |
| A4 | 角色授权回显 | `GET /api/system/role/{id}/menus`→`Result<List<Long>>`（sys_role_menu 读）+@PreAuthorize system:role:update（与写端同码） | role 页授权弹窗打开时回显勾选（el-tree setCheckedKeys）——T4 遗留收口 | service 2 测（有授权/零授权） |

## 3. P4-B hardening 批

| # | 项 | 定稿 |
|---|---|---|
| B1 | 360 抽屉跨域段第一波 | customer profile（GET /asset/customer/profile/{id}）扩 **meterReads（LIMIT 10）+bills（LIMIT 10）** 两段（D-A2 渐补；payments/icCards/icTrans 留后续）；前端 360 抽屉恢复两段 tab（词取 V5/V6/V8 菜单名）；service 测 2~3 |
| B2 | outbox 增强 | ①payload 携 paymentNo：重放成功后核实支付单状态（pay_status≠2 时补偿日志告警）②退避终态：retry_count≥10→不再重试（next_retry 置远期+last_error 标记 MAX_RETRY 终态+warn 日志）③confirm 收口补 event_type 维度（三参化对齐 markFailed） |
| B3 | sweep 批 | InspectionController.trend 单测（T2 遗留）；getPrincipal() 收敛补刀（AuthController L48/61/67/UserAdminController:81/PermissionService:31——**DashboardController:361 currentUserId 语义不等价保留备案**）；陈旧注释两处（Dashboard currentUserId javadoc 引已删 instanceof/IcCard 注释引已删 currentOperator）；README 一键块补打包步一行；RELEASE-NOTES `uk_business_no`→实名 `uk_pob_event_biz（event_type+business_no）` |

## 4. 红线

R-P4-1 V1~V15 零改动零新迁移；R-P4-2 现有端点契约不变（A2/A3=扩参，A3 返回形态变更为唯一授权例外+唯一消费方同步）；R-P4-3 verify 回归锚 273 递增全绿；R-P4-4 前端 build 零错+URL 唯一事实源；R-P4-5 定点 add（禁根级 -A/.）；R-P4-6 旧仓零触碰；R-P4-7 中文保真；R-P4-8 凭据零打印；R-P4-9 outbox 改动不破坏 T7-R 既有 9 测（幂等/收口语义保持）。

## 5. 测试与 Gate

- 新增测试≥14（A 批 8~10+B 批 5~6）；全 Mockito 不连库。
- Gate：①verify 全绿（新基线 287±）②build 零错③jar 启动 Flyway 仍 15 行④冒烟：admin 改密闭环（旧密码错 400→正确 200→新密码登录成功）/价档 status=0 可见/changes total≥1 分页/role 回显/360 抽屉两段/outbox maxRetry 终态（DB 级）⑤operator 权限复查 403 面 ⑥回收+PROGRESS Phase Ⅳ Gate 段+plan 全勾+**tag v0.3.0**。

## 6. plan 编排预估

T1=A1 自助改密（后端+前端+测）/T2=A2 价档读扩展/T3=A3 台账分页/T4=A4 授权回显/T5=B1 360 抽屉/T6=B2 outbox 增强/T7=B3 sweep/T8=Gate。三段式逐任务（实现→spec 评审→quality 评审）；plan 分段写入。
