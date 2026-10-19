# OpenWater Phase ② Step 5：module-ops + module-report（运营+报表）实施规格（设计确认稿）

- 日期：2026-10-19
- 状态：设计已获用户确认（「确认」@211@，D-O1~D-O10 全推荐案）；本文为实施唯一口径
- 上游真相：`specs/2026-10-17-openwater-open-source-design.md`（§5 机制/§7 种子/§9 收口/§10 节奏）+ `specs/2026-10-17-openwater-phase2-decomposition.md`（Step 5 行=module-ops + module-report，新写为主；按需启停能力验证）+ Step 3/4 模块先例
- 执行方式：三段式 subagent（实现→spec 评审→quality 评审），每任务定点 commit，禁 `git add -A`；连续执行，三类分歧例外请示

## 1. 范围与砍除

**module-ops 收编（逐字 port + 备案适配）**：
| 旧源（water-data-center） | 内容 | 去向（org.openwater.ops） |
|---|---|---|
| service/impl/AlarmServiceImpl（325 行） | 报警扫描四 collector/page/stats/timeliness/handle | service.impl.AlarmServiceImpl |
| service/AlarmService 接口 | 5 方法 | service.AlarmService |
| controller/AlarmController（108 行） | 6 端点 | controller.AlarmController |
| entity/Alarm（85 行）+AlarmMapper | 实体/Mapper | entity.Alarm + mapper.AlarmMapper |
| excel/AlarmExcelVO（38 行 9 列） | 导出视图 | excel.AlarmExcelVO |
| service/impl/RepairOrderServiceImpl（192 行） | 工单状态机+报警联动闭环 | service.impl.RepairOrderServiceImpl |
| service/RepairOrderService 接口 | 5 方法 | service.RepairOrderService |
| controller/WorkOrderController（172 行） | 8 端点 | controller.WorkOrderController |
| entity/RepairOrder（78 行）+RepairOrderMapper | 实体/Mapper | entity.RepairOrder + mapper.RepairOrderMapper |
| excel/WorkOrderExcelVO（41 行 10 列） | 导出视图 | excel.WorkOrderExcelVO |
| controller/InspectionController（264 行内联逻辑） | 7 端点+巡检异常联动建工单 | controller.InspectionController |
| entity/Inspection（64 行）+InspectionMapper | 实体/Mapper | entity.Inspection + mapper.InspectionMapper |
| excel/InspectionExcelVO（44 行 11 列） | 导出视图 | excel.InspectionExcelVO |
| controller/NoticeController（93 行） | 3 端点 | controller.NoticeController |
| entity/Notice（38 行）+NoticeMapper | 实体/Mapper | entity.Notice + mapper.NoticeMapper |
| service/UserRoleService（71 行） | 精简为 roleNamesByUserId（D-O3） | service.OpsRoleService |
| service/impl/BillOverdueServiceImpl（49 行）+接口 | markOverdue 逾期标记 | service.impl.BillOverdueServiceImpl（读 org.openwater.billing.* Bill/BillMapper） |
| job/AlarmScanJob（27 行） | @Scheduled(5min/initial 1min) | job.AlarmScanJob |
| job/DailyReconcileJob（46 行） | @Scheduled 每日 02:00+直调 | job.DailyReconcileJob（砍 RestTemplate/密钥头） |

**module-report 收编**：
| 旧源 | 内容 | 去向（org.openwater.report） |
|---|---|---|
| controller/ReportController（394 行） | monthly/monthly-export/dma-balance/workorder-report | controller.ReportController |
| controller/DashboardController（319 行） | 7 端点+cached 缓存包装 | controller.DashboardController |
| dto×4（GroupCount/CountAmount/CompanyUsage/DailyValue record） | 聚合 DTO | dto 包 |
| excel/ReportExcelVO（38 行 9 列） | 月度报表导出 | excel.ReportExcelVO |

**砍除**：数据接入域全部（DataSync/DataLineage/FieldMapping services+controllers+adapter/*+kafka 4 文件+XxlJobConfig）；业务副本域（Customer/CustomerApply/MeterInfo/MeterChange/ReconcileRecord/UrgeController 等已收编模块）；WaterCompany 域全部（Controller/Service/Impl/Entity——多级公司→部门树替代，dma-balance companyName 回退 code）；LogController+LogExcelVO（module-system LogQueryController /api/system/log 已有）；SystemHealthController/JobTriggerController；xxl-job 依赖（BillOverdueJob/DailyReconcileJob 换 @Scheduled，D-O5）。

## 2. 溯源档案

| 事实 | 出处 |
|---|---|
| t_alarm DDL 12 业务+基列+uk_type_biz(alarm_type,biz_no)+idx_status/idx_create_time | `water-supply-platform/sql/upgrade-004-alarm.sql` |
| t_repair_order DDL 13 列（无 by）+uk_order_no+idx_status/idx_alarm | `sql/upgrade-007-workorder.sql` |
| t_inspection DDL 11 列（无 by 无 update_time）+uk_inspect_no+idx_status/idx_plan_date | `sql/upgrade-009-inspection.sql` |
| t_notice DDL 4 列（无 by 无 update_time）+idx_create_time+种子公告 2 行 | `sql/upgrade-006-meter-info.sql` L44+ |
| 报警扫描四规则/防重双保险/enrich | AlarmServiceImpl（325 行） |
| 工单状态机/联动闭环/trend | RepairOrderServiceImpl+WorkOrderController |
| 巡检联动建工单/统计 | InspectionController（264 行） |
| CJJ92-2016 产销差率、水费回收率、IWA 简化 DMA、同比环比口径 | ReportController（394 行） |
| Dashboard 缓存 120s+降级直查/六键统计/四态补齐 | DashboardController（319 行） |
| markOverdue 逐条 updateById | BillOverdueServiceImpl（49 行） |
| OpenWater 对位：V1 无 t_water_company；LogQueryController @RequestMapping("/api/system/log") 已有；Aggregates=org.openwater.billing.util | grep 实证 |

## 3. D-O 决策记录（用户已批）

| # | 决策 |
|---|---|
| D-O1 | 双模块一 Gate：module-ops + module-report；report→ops 单向（RepairOrderService 复用）+ report→billing（Aggregates 复用 org.openwater.billing.util） |
| D-O2 | 跨域读依赖：ops→metering/billing/payment/asset（报警四 collector）+ ops→system（职位显示三 mapper）；report→ops/metering/billing/payment。全部单向无环 |
| D-O3 | UserRoleService 精简：module-ops 新建 OpsRoleService（仅 roleNamesByUserId，读 org.openwater.system.* SysUser/SysUserRole/SysRole mappers）；isAdmin 砍除→Notice save/delete 挂 @ss.hasPermi('ops:notice:manage')（D-A3 先例） |
| D-O4 | 五件套归一（D-P7 同款）：四表全补 version+update_time（t_repair_order/t_inspection/t_notice 旧缺 update_time）；t_alarm 保留 create_by/update_by 平铺（旧源有 by）；三表不造 by |
| D-O5 | 三 job：AlarmScanJob @Scheduled(fixedDelay=5×60×1000, initialDelay=60×1000) 保留；BillOverdueJob→@Scheduled(cron="0 0 1 * * ?") 收编 markOverdue；DailyReconcileJob→@Scheduled(cron="0 0 2 * * ?")+reconcileService.reconcileBatch(null) 直调（砍 RestTemplate/X-Internal-Secret）；xxl-job 依赖全砍 |
| D-O6 | currentOperator 统一：X-User-Name header（Alarm handle）/传 null（WorkOrder create）/StpUtil（Notice）→SecurityContext credentials+「系统」回退（D-P4 先例款） |
| D-O7 | 保真点：Dashboard cached 120s TTL+异常降级直查（StringRedisTemplate+ObjectMapper）；nrw 返回 double；月度报表同比环比跨年换算（1月→去年12月）/补零行/percentChange null 守卫；CJJ92-2016 产销差率/水费回收率口径逐字；DMA loss=(supply-billed).max(ZERO)+lossRate 降序；uk_type_biz 防重双保险（预查 exists+同事务 add） |
| D-O8 | 按需启停：两模块配置类挂 @ConditionalOnProperty(name="openwater.modules.ops.enabled"/"openwater.modules.report.enabled", havingValue="true", matchIfMissing=true)——Gate 冒烟 -Dopenwater.modules.report.enabled=false 启动→report 端点 404→还原复启 200 |
| D-O9 | 菜单 50xx：V13 种子 35 行（5000 DIR 运营中心 icon "tool" sort 60+5010 报警中心/5020 工单管理/5030 巡检管理/5040 通知公告/5050 统计报表/5060 驾驶舱 六 MENU+28 BUTTON）+role_menu 35 对 (2001,X)，2002 零授；35 权限码逐端点一码；旧公告种子 2 行（70000000000000301/302）并入 V13 |
| D-O10 | controller 内联保真：Inspection/Report/Dashboard 逻辑在 controller 形态保留（不抽 service）；测试=controller 直测（new+mock） |

**附加裁定**：
- 实体四件全 extends MpBaseEntity（无 implements Serializable/serialVersionUID——基类已 Serializable）；Alarm.handlerRole 保留 @TableField(exist=false)；by 平铺无填充（t_alarm 有 by，三表无 by 不造列）。
- 状态/类型常量随实体平移（String TYPE_*/int LEVEL_*/ST_*）；impl 字面量按旧源逐字保留（与 Step 4 同款裁定）。
- WaterCompany 域砍除后：ReportController dma-balance 的 WaterCompanyMapper 注入删除，companyName 直接回退 companyCode（asString 兜底语义不变）；waternary 口径不受影响。
- markOverdue 精准语义：只标 status=0（未缴）超 30 天账单为 2（逾期）；不动已缴/作废单。

## 4. V12__ops.sql（四表 DDL）

```sql
-- =============================================================
-- V12: 运营域四表（module-ops）
-- 业务列逐字转录自 water-supply-platform/sql：upgrade-004-alarm.sql（t_alarm）、
--   upgrade-007-workorder.sql（t_repair_order）、upgrade-009-inspection.sql（t_inspection）、
--   upgrade-006-meter-info.sql（t_notice）
-- 五件套归一（D-O4/D-P7 同款）：四表补 version INT 归一 MpBaseEntity 五件套；
--   t_repair_order/t_inspection/t_notice 旧缺 update_time → 补齐；
--   t_alarm 保留旧 create_by/update_by（平铺无自动填充）；三表不造 by 列
-- id 策略：DDL 声明 AUTO_INCREMENT，实体 ASSIGN_ID 显式雪花携 id（自增休眠，V4 同款声明）
-- uk_type_biz/uk_order_no/uk_inspect_no 旧名逐字保留；普通索引按规约前缀化 idx_al_/idx_wo_/idx_in_/idx_no_
-- 本文件只写，由 Flyway 启动 apply
-- =============================================================
DROP TABLE IF EXISTS `t_alarm`;
CREATE TABLE `t_alarm` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `alarm_type`    VARCHAR(32)  NOT NULL COMMENT '类型:METER_ANOMALY/BILL_OVERDUE/RECONCILE_DIFF/IC_LOW_BALANCE',
    `level`         TINYINT      NOT NULL DEFAULT 1 COMMENT '级别:1一般 2重要 3紧急',
    `title`         VARCHAR(128) NOT NULL COMMENT '报警标题',
    `content`       VARCHAR(512) DEFAULT NULL COMMENT '报警内容',
    `biz_no`        VARCHAR(64)  NOT NULL COMMENT '业务键（类型内去重）',
    `company_code`  VARCHAR(32)  DEFAULT NULL COMMENT '所属公司编码',
    `status`        TINYINT      NOT NULL DEFAULT 0 COMMENT '状态:0未处理 1已处理',
    `handler`       VARCHAR(64)  DEFAULT NULL COMMENT '处理人',
    `handle_remark` VARCHAR(255) DEFAULT NULL COMMENT '处理备注',
    `handle_time`   DATETIME     DEFAULT NULL COMMENT '处理时间',
    -- 统一基列
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `create_by`     BIGINT       DEFAULT NULL,
    `update_by`     BIGINT       DEFAULT NULL,
    `deleted`       TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`       INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_type_biz` (`alarm_type`, `biz_no`),
    KEY `idx_al_status` (`status`),
    KEY `idx_al_create_time` (`create_time`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='统一报警';

DROP TABLE IF EXISTS `t_repair_order`;
CREATE TABLE `t_repair_order` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `order_no`      VARCHAR(32)  NOT NULL COMMENT '工单号',
    `alarm_id`      BIGINT       DEFAULT NULL COMMENT '来源报警ID（可空=手工创建）',
    `order_type`    TINYINT      DEFAULT 1 COMMENT '类型:1故障维修 2现场复核 3催缴协办',
    `title`         VARCHAR(128) NOT NULL COMMENT '标题',
    `description`   VARCHAR(512) DEFAULT NULL COMMENT '问题描述',
    `priority`      TINYINT      DEFAULT 1 COMMENT '优先级:1一般 2重要 3紧急',
    `status`        TINYINT      DEFAULT 0 COMMENT '状态:0待派单 1处理中 2已完成',
    `company_code`  VARCHAR(32)  DEFAULT NULL COMMENT '所属公司',
    `dispatcher`    VARCHAR(64)  DEFAULT NULL COMMENT '派单人',
    `handler`       VARCHAR(64)  DEFAULT NULL COMMENT '处理人',
    `result`        VARCHAR(512) DEFAULT NULL COMMENT '处理结果',
    `dispatch_time` DATETIME     DEFAULT NULL COMMENT '派单时间',
    `finish_time`   DATETIME     DEFAULT NULL COMMENT '完成时间',
    -- 统一基列
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `deleted`       TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`       INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_order_no` (`order_no`),
    KEY `idx_wo_status` (`status`),
    KEY `idx_wo_alarm` (`alarm_id`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='维修工单';

DROP TABLE IF EXISTS `t_inspection`;
CREATE TABLE `t_inspection` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `inspect_no`    VARCHAR(32)  NOT NULL COMMENT '巡检单号',
    `inspect_type`  TINYINT      DEFAULT 1 COMMENT '类型:1管网巡检 2表井巡检 3大表核查',
    `company_code`  VARCHAR(32)  DEFAULT NULL COMMENT '所属公司',
    `inspector`     VARCHAR(64)  DEFAULT NULL COMMENT '巡检人',
    `plan_date`     DATE         DEFAULT NULL COMMENT '计划日期',
    `address`       VARCHAR(200) DEFAULT NULL COMMENT '巡检区域/位置',
    `status`        TINYINT      DEFAULT 0 COMMENT '状态:0待巡检 1已完成 2异常上报',
    `result`        VARCHAR(255) DEFAULT NULL COMMENT '巡检结果',
    `abnormal_desc` VARCHAR(512) DEFAULT NULL COMMENT '异常描述',
    `order_no`      VARCHAR(32)  DEFAULT NULL COMMENT '联动工单号（异常上报自动生成）',
    `finish_time`   DATETIME     DEFAULT NULL COMMENT '完成时间',
    -- 统一基列
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `deleted`       TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`       INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_inspect_no` (`inspect_no`),
    KEY `idx_in_status` (`status`),
    KEY `idx_in_plan_date` (`plan_date`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='巡检任务';

DROP TABLE IF EXISTS `t_notice`;
CREATE TABLE `t_notice` (
    `id`           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    `title`        VARCHAR(128)  NOT NULL COMMENT '标题',
    `content`      VARCHAR(1000) DEFAULT NULL COMMENT '内容',
    `notice_type`  TINYINT       DEFAULT 0 COMMENT '类型:0公告 1通知',
    `publisher`    VARCHAR(64)   DEFAULT NULL COMMENT '发布人',
    -- 统一基列
    `create_time`  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`  DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `deleted`      TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`      INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    KEY `idx_no_create_time` (`create_time`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='系统通知公告';
```

## 5. 端点矩阵（35 端点）

**module-ops 24 端**（@OperLog(module="ops") 13 写端；读端 11 零挂牌）：

| 控制器 | 端点 | 方法 | 权限码 | @OperLog action |
|---|---|---|---|---|
| AlarmController /api/ops/alarm | /page /stats /timeliness /export /scan /handle/{id} | GET×4+POST×2 | ops:alarm:page/stats/timeliness/export/scan/handle | scan-alarm/handle-alarm/export-alarm（写 3） |
| WorkOrderController /api/ops/workorder | /page /stats /timeliness /timeliness/trend /export /create /dispatch/{id} /finish/{id} | GET×5+POST×3 | ops:workorder:page/stats/timeliness/trend/export/create/dispatch/finish | create-workorder/dispatch-workorder/finish-workorder/export-workorder（写 4） |
| InspectionController /api/ops/inspection | /page /stats /trend /export /create /finish/{id} /report-abnormal/{id} | GET×4+POST×3 | ops:inspection:page/stats/trend/export/create/finish/report-abnormal | create-inspection/finish-inspection/report-abnormal/export-inspection（写 4） |
| NoticeController /api/ops/notice | /latest /save /delete/{id} | GET+POST+POST | ops:notice:latest/save/delete | save-notice/delete-notice（写 2） |

**module-report 11 端**（@OperLog(module="report") 1 写端；读端 10 零挂牌）：

| 控制器 | 端点 | 方法 | 权限码 |
|---|---|---|---|
| ReportController /api/report | /monthly?year= /monthly/export /dma-balance?year&month /workorder-report?year= | GET×4 | report:report:monthly/monthly-export/dma-balance/workorder |
| DashboardController /api/dashboard | /stats /recent-bills /recent-payments /trend /bill-status /company-usage /nrw | GET×7 | report:dashboard:stats/recent-bills/recent-payments/trend/bill-status/company-usage/nrw |

- @PreAuthorize("@ss.hasPermi('…')") 35/35；@OperLog 写端合计 **14**（ops 13+report 1）
- four export：alarms.xlsx「报警列表」/work-orders.xlsx「维修工单」/inspections.xlsx「巡检任务」/monthly-report-<year>.xlsx「月度报表」；notice 无导出

## 6. 实体/Service/Controller 逐字口径

**四实体**：@Data+@EqualsAndHashCode(callSuper=true)+@TableName+extends MpBaseEntity；常量随实体（Alarm TYPE_*×4+LEVEL_×3；RepairOrder ST_×3+TYPE_×3；Inspection ST_×3；Notice 无常量）；Alarm 平铺 createBy/updateBy 无填充+handlerRole @TableField(exist=false)；三表无 by。

**AlarmServiceImpl**（@Slf4j+@Service+@RequiredArgsConstructor+extends ServiceImpl<AlarmMapper,Alarm>；final 五 mapper=MeterReadRecordMapper/BillMapper/ReconcileRecordMapper/IcCardMapper（跨域读）+OpsRoleService；IC_LOW_BALANCE_THRESHOLD=10/BILL_OVERDUE_DAYS=30）——scan/loadExistingBizNos/四 collector 报文逐字/unhandledStats/timeliness SQL 聚合/enrichHandlerRole（OpsRoleService.roleNamesByUserId 替代 UserRoleService，其余逻辑逐字）/handle：getById null→BusinessException(NOT_FOUND,「报警记录不存在：」+id)→update 局部→updateById→回填。

**RepairOrderServiceImpl**（final AlarmMapper+RepairOrderMapper；SEQ/nextOrderNo=WO-yyyyMMdd+%05d）——page/create（@Transactional：title 必填「工单标题不能为空」→单号→ST_PENDING→priority/orderType 默认→save→**alarmId 非空→alarmService.handle(alarmId,「已转工单处理：」+orderNo,operator) catch 不阻断 log.warn「联动闭环来源报警失败(不阻断)」**）/dispatch（handler 必填/404 含 deleted==1/仅 ST_PENDING「仅待派单工单可派单」→update→re-get）/finish（仅 ST_PROCESSING「仅处理中工单可完成」→ST_FINISHED/result 或「已处理」）/stats/timeliness SQL 聚合——逐字；operator 参数保留签名（D-O6 在 controller 层适配传值）。

**WorkOrderController**：create 端 operator 取 SecurityContext credentials+「系统」回退（旧传 null 占位修正，备案）；dispatch/finish 传值同款；page/stats/timeliness/trend/export 逐字（trend days clamp 7..60+补零行）。

**InspectionController**（内联逻辑保留；final InspectionMapper+RepairOrderService；SEQ/nextInspectNo=INS-yyyyMMdd+%05d；mustGet 404「巡检任务不存在：」含 deleted==1）——page/create（address+inspectType 必填「巡检类型与位置不能为空」→planDate null→今）/finish（result 或「巡检无异常」）/report-abnormal（desc 必填「异常描述不能为空」→联动 create 工单 TYPE_REPAIR/priority=2/title=「巡检异常：」+typeText+「 - 」+address→回填 orderNo/finishTime）/stats/trend/export——operator 取 SecurityContext（旧 X-User-Name header 适配备案）。

**NoticeController**（final NoticeMapper+SysUserMapper；currentUsername=SecurityContext credentials→SysUser.username 查显名+「系统」回退——旧 StpUtil 适配备案）——latest（limit default 5 clamp 1..20+last LIMIT）/save（@ss.hasPermi('ops:notice:save')；publisher=currentUsername；title 必填「公告标题不能为空」）/delete/{id}（@ss.hasPermi('ops:notice:delete')；逻辑删除）。

**AlarmController**：page/stats/timeliness/export/scan 逐字；handle/{id}：handler=SecurityContext credentials+「系统」回退（旧 @RequestHeader X-User-Name 适配备案）；export=page(1,100000)→AlarmExcelVO 循环（level 文案紧急/重要/一般；status 未处理/已处理；createTime format yyyy-MM-dd HH:mm:ss）→alarms.xlsx sheet 报警列表。

**BillOverdueServiceImpl**（module-ops；implements BillOverdueService 单方法 markOverdue；读 org.openwater.billing.* Bill/BillMapper）——逐字 port（STATUS_UNPAID=0/STATUS_OVERDUE=2/OVERDUE_DAYS=30 常量；逐条 updateById 款；log 文案逐字）。

**OpsRoleService**（module-ops 新建；仅 roleNamesByUserId()→Map<Long,String>——读 org.openwater.system.entity/mapper 三件；逻辑逐字 UserRoleService.roleNamesByUserId；isAdmin 砍除备案）。

**ReportController**（final MeterReadRecordMapper+BillMapper+RepairOrderService+Aggregates——WaterCompanyMapper 注入删除备案）——monthly（三段 selectMaps+12 月组装+同比环比跨年换算+percentChange 守卫+summary）/monthly-export（ReportExcelVO 循环 pctText）→monthly-report-<year>.xlsx sheet 月度报表/dma-balance（supply/billed selectMaps+TreeSet 合并+loss max(ZERO)+lossRate 降序+companyName 回退 code）/workorder-report（repairOrderService.listMaps 三段+补齐+类型/来源分布 CASE 逐字）；私有 helpers（toBigDecimal/scale/nrw/percent/percentChange/asString/pctText）逐字平移。

**DashboardController**（final MeterReadRecordMapper/BillMapper/PaymentOrderMapper/IcCardMapper+StringRedisTemplate+ObjectMapper；CACHE_PREFIX="water:dashboard:"/TTL=120）——cached 包装逐字（读失败降级 debug/写失败降级 debug）；stats（userId=SecurityContext principal Long，匿名 null→"anon"——旧 StpUtil 适配备案；六键逐字）/recent-bills+recent-payments（LIMIT 10 实时）/trend（近 7 日补零）/bill-status（四态补齐 names 未缴/已缴/逾期/作废→items）/company-usage（TOP10）/nrw（当月限定+double rate）——逐字。

**DTO×4**：record 平移（org.openwater.report.dto）。

## 7. V13__ops_seed.sql

**菜单 35 行**（列序照 V5/V7/V9/V11：(id,parent_id,name,path,component,icon,sort,menu_type,perm)；BUTTON 行 parent 后全 NULL）：

- 5000 / 0 / 运营中心 / /ops / NULL / tool / 60 / 1 / NULL
- 5010 / 5000 / 报警中心 / /ops/alarm / ops/alarm/index / bell / 1 / 2 / NULL
- 5011~5016 / 5010 / 查询/统计/时效/导出/扫描/处理 BUTTON ×6 / sort 1~6 / perms：ops:alarm:page/stats/timeliness/export/scan/handle
- 5020 / 5000 / 工单管理 / /ops/workorder / ops/workorder/index / tickets / 2 / 2 / NULL
- 5021~5028 / 5020 / BUTTON ×8 / sort 1~8 / perms：ops:workorder:page/stats/timeliness/trend/export/create/dispatch/finish
- 5030 / 5000 / 巡检管理 / /ops/inspection / ops/inspection/index / guide / 3 / 2 / NULL
- 5031~5037 / 5030 / BUTTON ×7 / sort 1~7 / perms：ops:inspection:page/stats/trend/export/create/finish/report-abnormal
- 5040 / 5000 / 通知公告 / /ops/notice / ops/notice/index / message / 4 / 2 / NULL
- 5041~5043 / 5040 / BUTTON ×3 / sort 1~3 / perms：ops:notice:latest/save/delete
- 5050 / 5000 / 统计报表 / /report / report/index / chart / 5 / 2 / NULL
- 5051~5054 / 5050 / BUTTON ×4 / sort 1~4 / perms：report:report:monthly/monthly-export/dma-balance/workorder
- 5060 / 5000 / 驾驶舱 / /dashboard / dashboard/index / monitor / 6 / 2 / NULL
- 5061~5067 / 5060 / BUTTON ×7 / sort 1~7 / perms：report:dashboard:stats/recent-bills/recent-payments/trend/bill-status/company-usage/nrw

- role_menu **35 对**全 (2001,X)；operator 2002 零授（仅注释）
- **公告种子 2 行**（upgrade-006 逐字）：id 70000000000000301/302（title 平台上线通知/欠费催缴提醒；content/publisher/notice_type=1/create_time 按源值）+基列 version=0

## 8. 测试编排（~40 新增，无旧测带入）

**AlarmServiceImplTest（~12）**：scan 四 collector 各一（METER_ANOMALY/BILL_OVERDUE/RECONCILE_DIFF/IC_LOW_BALANCE 报文+LEVEL 断言）+scan 去重（loadExistingBizNos 命中不重复）+scan 空域不报错+unhandledStats（total+byType 四键）+timeliness（SQL 聚合 mock 三段）+handle 三分支（404/成功局部 update/回填）。陷阱预防：@BeforeAll initTableInfo(Alarm.class)+@BeforeEach entityClass。
**RepairOrderServiceImplTest（~10）**：create（title 必填/默认 priority+orderType/单号 WO- 前缀/联动 handle 调用 verify+联动异常不阻断（handle 抛错仍 create 成功））/dispatch 三分支（handler 必填/404/仅待派单+成功 update 局部）/finish 三分支/.stats/timeliness。
**InspectionControllerTest（~6）**：create（必填校验/planDate 默认今/INS- 前缀）/report-abnormal（desc 必填/联动 RepairOrderService.create 参数核验/回填 orderNo）/finish（mustGet 404/成功）。
**NoticeControllerTest（~3）**：latest clamp（1..20）/save（title 必填/publisher=用户名——SecurityContext 测试桩）/delete（逻辑删除）。
**ReportControllerTest（~8）**：monthly（12 行组装/同比环比跨年换算/percentChange null 守卫/summary 累计）/dma-balance（loss max(ZERO)/lossRate 降序/companyName 回退 code）/workorder-report（finishRate/类型来源分布）。
**DashboardControllerTest（~4）**：cached 降级直查（Redis 异常不阻断）/stats 六键+anon/bill-status 四态补齐/nrw double+当月限定。
- 测试款型照 Step 3/4：@ExtendWith(MockitoExtension)+构造注入/new controller(mocks)+setField（cached 字段等）；StringRedisTemplate/ObjectMapper mock；SecurityContext Token 测试桩+@AfterEach 清理（D-O6 端点用到 credentials）。
- Plan 内联块=唯一口径；散文计数冲突以块为准（五度先例）。

## 9. 红线（测试/Gate 必测）

- **R-O1 报警幂等**：uk_type_biz(alarm_type,biz_no)；scan 防重双保险（预查 bizNo 集+exists.add）——重复扫描零新增
- **R-O2 报警联动闭环**：workorder create→alarmService.handle（alarmId 非空）→报警转已处理；联动失败不阻断（catch log.warn）
- **R-O3 巡检异常联动**：report-abnormal→自动建工单（TYPE_REPAIR/priority=2）→回填 orderNo
- **R-O4 工单状态机**：0待派单→1处理中→2已完成 单向；非法迁移拒绝（「仅待派单工单可派单」「仅处理中工单可完成」）
- **R-O5 报表口径**：CJJ92-2016 产销差率=（供水-售水）/供水×100、水费回收率=实收/应收×100；同比环比跨年换算+null 守卫（base≤0→"-"）
- **R-O6 按需启停**：openwater.modules.report.enabled=false→report 端点 404+应用其余正常；还原复启 200
- **R-O7 迁移纪律**：V1~V11 零改动；V12/V13 由 Flyway apply

## 10. pom 接线

- `modules/module-ops/pom.xml`：六件套+module-system+**module-metering+module-billing+module-payment+module-asset**（报警四 collector 读四域 mapper）+easyexcel 3.3.3+lombok(provided)+starter-test(test)——全部无版本（easyexcel 除外）；description=运营域模块：统一报警/维修工单/巡检/通知公告+定时任务（报警幂等/联动闭环/工单状态机）
- `modules/module-report/pom.xml`：六件套+**module-ops+module-metering+module-billing+module-payment**+easyexcel 3.3.3+lombok+starter-test；description=报表域模块：月度报表/DMA 水量平衡/驾驶舱（CJJ92-2016 口径/缓存降级直查）
- 根 pom：modules 两行（payment 后 ops、ops 后 report）+depMgmt 两条件目（T1 教训预置）
- server pom：两条件注释+无版本依赖行（payment 行后）
- ⚠ 依赖环自查：ops→(metering,billing,payment,asset,system)；report→(ops,metering,billing,payment)；billing→(metering,asset,system)；payment→(billing,system)。无环成立。

## 11. Gate 冒烟（14 行）

1. admin 登录（/api/system/auth/login，先例备案）
2. alarm scan 手动触发→count≥0；重复 scan→**零重复新增**（uk_type_biz 幂等红线）
3. workorder create（title=测试工单，operator=admin）→orderNo=WO- 前缀 status=0
4. dispatch {id} handler=张三→status=1 dispatcher=admin
5. finish {id} result=已修复→status=2
6. 再 finish→400/1501 式拒绝「仅处理中工单可完成」（R-O4）
7. inspection create→INS- 前缀；report-abnormal→**自动建工单（orderNo 回填+alarm 联动无）**→status=2
8. notice save（admin）→201 式成功；latest count≥3（含种子 2 行）
9. report monthly?year=2026→rows 12 行+summary 键齐；monthly-export→xlsx PK 头
10. dma-balance→items 降序+lossRate；workorder-report?year=2026→finishRate
11. dashboard stats 六键（含 anomalyCount 与 metering 域一致）；bill-status 四态
12. **启停验证**：-Dopenwater.modules.report.enabled=false 重启→report/dashboard 端点 404+ops 端点正常→还原复启→200
13. operator(5002)：alarm page+workorder create 双 403，BAD_WRITE=0
14. oper_log module='ops'+module='report' 14 action 计次；Flyway 恰 13 行 success=1；`mvn clean verify` 全绿（199+~40=**≈240**）

## 12. 参考文件

- 模板：`specs/2026-10-19-openwater-phase2-step4-payment.md`+`plans/2026-10-18-openwater-phase2-step4-payment.md`（文体/编排）
- 台账：`plans/2026-10-17-openwater-phase1-PROGRESS.md`（Step 4 Gate 段后追加）
- 代码先例：`modules/module-payment/`（实体/Service/Controller/迁移/开关）+ `modules/module-billing/`（Aggregates/UrgeController 内联款）
- 旧仓源：water-data-center（ops 域 14 文件+report 域 8 文件+job 3 文件+UserRoleService）、sql/upgrade-004/006/007/009
- 迁移：`server/src/main/resources/db/migration/`（V1~V11 冻结，本步落 V12/V13）
