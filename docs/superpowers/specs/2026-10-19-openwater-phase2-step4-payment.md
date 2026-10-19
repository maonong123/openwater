# OpenWater Phase ② Step 4：module-payment（收费/退款/IC卡/对账）实施规格（设计确认稿）

- 日期：2026-10-19
- 状态：设计已获用户确认（「确认」@153@，D-P1~D-P7 全推荐案）；本文为实施唯一口径
- 上游真相：`specs/2026-10-17-openwater-open-source-design.md` + `specs/2026-10-17-openwater-phase2-decomposition.md`（Step 4 行=module-payment 收费/退款/IC卡/对账；**资金链红线四断言必测**：核销原子/回调幂等+重放/退款核销回滚/IC 卡流水余额一致性）+ Step 3 模块先例（module-billing 同构模板）
- 执行方式：三段式 subagent（实现→spec 评审→quality 评审），每任务定点 commit，禁 `git add -A`；连续执行，三类分歧例外请示

## 1. 范围与砍除

**收编（逐字 port）**：
| 旧源文件 | 内容 | 去向 |
|---|---|---|
| `water-service-payment/.../service/impl/PaymentServiceImpl.java`（178 行） | createPayment/paySuccess/refund/checkBilling | `org.openwater.payment.service.impl.PaymentServiceImpl` |
| `water-service-payment/.../service/PaymentService.java`（27 行） | 接口 3 方法 | `org.openwater.payment.service.PaymentService` |
| `water-service-payment/.../controller/PaymentController.java`（63 行） | 4 端点 | `org.openwater.payment.controller.PaymentController` |
| `water-service-iccard/.../service/impl/IcCardServiceImpl.java`（204 行） | openCard/recharge/consume/reportLoss/saveTrans/listTransForExport | `org.openwater.payment.service.impl.IcCardServiceImpl` |
| `water-service-iccard/.../service/IcCardService.java`（39 行） | 接口 5 方法 | `org.openwater.payment.service.IcCardService` |
| `water-service-iccard/.../controller/IcCardController.java`（106 行） | 7 端点 | `org.openwater.payment.controller.IcCardController` |
| `water-service-iccard/.../excel/IcCardTransExcelVO.java`（50 行） | 9 列流水导出 | `org.openwater.payment.excel.IcCardTransExcelVO` |
| `water-service-reconcile/.../service/impl/ReconcileServiceImpl.java`（128 行） | reconcileBatch/autoReconcile | `org.openwater.payment.service.impl.ReconcileServiceImpl` |
| `water-service-reconcile/.../service/ReconcileService.java` | 接口 | `org.openwater.payment.service.ReconcileService` |
| `water-service-reconcile/.../controller/ReconcileController.java`（44 行） | 2 端点 | `org.openwater.payment.controller.ReconcileController` |
| `water-service-reconcile/.../entity/ReconcileRecord.java`（53 行） | 实体 | `org.openwater.payment.entity.ReconcileRecord` |
| 旧测试：PaymentServiceImplTest / IcCardServiceImplTest / reconcile 测试（plan 阶段全文读） | 逐字带入+D-P2 适配 | 测试类同款 |

**砍除**：Feign（`BillingClient`→BillingService 直调 D-P2；`IcCardClient` 零本地消费方）、water-gateway、三 Application 启动类、`@InternalApi`（改权限码 D-P3）、`@SysLog`/@Operation（换 @OperLog）、stale Kafka javadoc（paySuccess 注释提「写 Kafka 结果」impl 无——删改备案）、`PayStatusEnum`/`BillStatusEnum`/`PayStatusEnum.SUCCESS=2` 引用（impl 全字面量，实体 int 常量成文）。

**表来源**：t_payment_order/t_ic_card/t_reconcile_record=init.sql L155~198/L201~225；t_ic_card_trans=upgrade-003-iccard-trans.sql。四表全迁本模块（分解授权），V10/V11。

## 2. 溯源档案

| 事实 | 出处 |
|---|---|
| t_payment_order DDL（uk_payment_no/idx×3/pay_status 0创建1支付中2成功3失败4退款/pay_channel wechat\|alipay\|bank\|ic\|counter） | init.sql L155~176 |
| t_ic_card DDL（uk_card_no/balance/total_recharge/status 0正常1挂失2注销/last_recharge_time） | init.sql L180~198 |
| t_ic_card_trans DDL（trans_type recharge\|consume/balance_before/balance_after；旧无 update_time/by/version） | upgrade-003-iccard-trans.sql |
| t_reconcile_record DDL（batch_no/bill_no/payment_no/diff_amount/status 0待对账1一致2不一致） | init.sql L201~225 |
| 支付单号 PAY-yyyyMMddHHmmss+%04d(seq %10000)+%04d(random)（uk_payment_no 兜底） | PaymentServiceImpl L33~42 |
| 回调幂等（status==2 同 tradeNo return/异拒「支付单已成功且交易号不一致：」/终态 3/4 拒/tradeNo 唯一绑定 ne(paymentNo)/原子抢占 in(0,1)→2+trade_no+pay_time/claimed==0 回查双路径） | PaymentServiceImpl L67~121 |
| 退款（幂等 status4 return/仅 2 可退/抢占 eq(2)→4/claimed==0 拒/billNo→rollback 联动） | PaymentServiceImpl L125~157 |
| checkBilling（failPrefix+Supplier：BusinessException rethrow/非 SUCCESS code wrap PAYMENT_FAILED/异常 wrap） | PaymentServiceImpl L162~177 |
| IC 卡 @RedisLock 四方法（key/prefix/leaseTime=-1 看门狗）+原子 setSql+同事务 saveTrans | IcCardServiceImpl L40~122 |
| 对账 dedupe+autoReconcile（batchNo/last("LIMIT 1")/toMap(billNo,(a,b)->a)/skip 已对平） | ReconcileServiceImpl 全文 |
| OpenWater ResultCode 现成 | PAYMENT_FAILED=1301/IC_CARD_FAILED=1401/RECONCILE_FAILED=1201（零新增） |
| OpenWater @RedisLock 兼容 | `starter-cache org.openwater.cache.lock.RedisLock`：key(SpEL 必填)/prefix("")/waitTime(0)/leaseTime(5)/timeUnit(SECONDS)；javadoc L34~36「资金长事务传 -1 启用看门狗」；RedisLockAspect：SpEL 解析+RedisKeyConstants.LOCK_PREFIX+Redisson tryLock+失败 TOO_MANY_REQUESTS「系统繁忙…」+finally unlock |

## 3. D-P 决策记录（用户已批）

| # | 决策 | 内容 |
|---|---|---|
| D-P1 | RedisLock 零改动 | @RedisLock(key="#cardNo"/"#card.cardNo", prefix="iccard:open"/"iccard:trade"/"iccard:loss", leaseTime=-1) 逐字沿用（参数同名兼容，零框架改动） |
| D-P2 | Feign→服务层直调 | PaymentServiceImpl final BillingClient→final BillingService（module-payment pom + module-billing；单向无环 payment→billing→metering/asset）；checkBilling 适配：旧 Supplier<Result<?>>+code 检查→`Supplier<?>` 直调+try/catch（BusinessException rethrow 保 message/其他 wrap PAYMENT_FAILED——服务层失败即抛异常，等价语义备案）；旧测试 @Mock BillingClient→@Mock BillingService |
| D-P3 | @RequireRoles→@ss.hasPermi | 旧角色注解（admin/paymanager、admin/manager/operator）改权限码 13 个（D-M2/D-B2 先例）；对账 run 旧 @InternalApi 同收编 |
| D-P4 | currentOperator 改造 | 网关 X-User-Name header→SecurityContext credentials（String username，「系统」回退；asset 三处复制先例同款）；HttpServletRequest/RequestContextHolder 依赖删除 |
| D-P5 | 路由统一 | /api/payment/**（4）+ /api/payment/iccard/**（7）+ /api/payment/reconcile/**（2） |
| D-P6 | 菜单 48xx | V11 种子 17 行（4800 DIR 收费支付 icon wallet sort 50 + 4810/4820/4830 三 MENU + 13 BUTTON）；13 权限码；role_menu 17 对 (2001,X)，2002 零授 |
| D-P7 | 五件套归一 | 四表补 version；t_ic_card_trans 旧无 update_time/by→补 update_time+version、**不造 by 列**；t_payment_order/t_ic_card/t_reconcile_record by 保留平铺无填充 |

**附加裁定**：
- **状态常量成文**（Step 2/3 款型）：PaymentOrder STATUS_CREATED/PAYING/SUCCESS/FAILED/REFUNDED=0..4；IcCard STATUS_NORMAL/LOST/CANCELLED=0/1/2；IcCardTrans TYPE_RECHARGE="recharge"/TYPE_CONSUME="consume"；ReconcileRecord STATUS_PENDING/CONSISTENT/MISMATCH=0/1/2。
- **Result<Page>→PageResult.of 适配 ×4**（payment/iccard/trans/reconcile page；spec §5 备案）。
- **paySuccess javadoc 删改**：「（更新状态、写 Kafka 结果）」→「（更新状态、联动账单核销）」（stale 备案）。
- **payment page 读端零 @OperLog**（旧 @SysLog 查询类砍除，读端口径同 Step 2/3）。

## 4. V10__payment.sql（四表 DDL）

索引前缀规约：idx_pay_*（t_payment_order）/idx_ic_*（t_ic_card）/idx_ict_*（t_ic_card_trans）/idx_rc_*（t_reconcile_record）；uk 旧名逐字；头注释四要素（来源/D-P7 归一/id 策略 AUTO_INCREMENT+ASSIGN_ID 自增休眠/uk+idx 说明）；零外键。

```sql
DROP TABLE IF EXISTS `t_payment_order`;
CREATE TABLE `t_payment_order` (
    `id`            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    `payment_no`    VARCHAR(64)   NOT NULL COMMENT '支付单号',
    `bill_no`       VARCHAR(64)   DEFAULT NULL COMMENT '账单号',
    `customer_no`   VARCHAR(64)   NOT NULL COMMENT '用户编号',
    `company_code`  VARCHAR(64)   NOT NULL COMMENT '所属公司编码',
    `pay_amount`    DECIMAL(12,2) NOT NULL COMMENT '支付金额',
    `pay_channel`   VARCHAR(16)   DEFAULT NULL COMMENT '方式:wechat微信 alipay支付宝 bank银行代扣 ic卡 counter柜台',
    `pay_status`    TINYINT       DEFAULT 0 COMMENT '状态:0创建 1支付中 2成功 3失败 4退款',
    `trade_no`      VARCHAR(64)   DEFAULT NULL COMMENT '第三方交易号',
    `pay_time`      DATETIME      DEFAULT NULL COMMENT '支付时间',
    `create_time`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `create_by`     BIGINT        DEFAULT NULL,
    `update_by`     BIGINT        DEFAULT NULL,
    `deleted`       TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`       INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_payment_no` (`payment_no`),
    KEY `idx_pay_bill_no` (`bill_no`),
    KEY `idx_pay_customer_no` (`customer_no`),
    KEY `idx_pay_company_code` (`company_code`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='支付单';

DROP TABLE IF EXISTS `t_ic_card`;
CREATE TABLE `t_ic_card` (
    `id`                 BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    `card_no`            VARCHAR(64)   NOT NULL COMMENT '卡号',
    `customer_no`        VARCHAR(64)   NOT NULL COMMENT '用户编号',
    `company_code`       VARCHAR(64)   NOT NULL COMMENT '所属公司编码',
    `balance`            DECIMAL(12,2) DEFAULT 0 COMMENT '卡内余额',
    `total_recharge`     DECIMAL(12,2) DEFAULT 0 COMMENT '累计充值',
    `status`             TINYINT       DEFAULT 0 COMMENT '状态:0正常 1挂失 2注销',
    `last_recharge_time` DATETIME      DEFAULT NULL COMMENT '最近充值时间',
    `create_time`        DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`        DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `create_by`          BIGINT        DEFAULT NULL,
    `update_by`          BIGINT        DEFAULT NULL,
    `deleted`            TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`            INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_card_no` (`card_no`),
    KEY `idx_ic_customer_no` (`customer_no`),
    KEY `idx_ic_company_code` (`company_code`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='IC卡';

DROP TABLE IF EXISTS `t_ic_card_trans`;
CREATE TABLE `t_ic_card_trans` (
    `id`             BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    `card_no`        VARCHAR(64)   NOT NULL COMMENT '卡号',
    `trans_type`     VARCHAR(16)   NOT NULL COMMENT '类型:recharge充值 consume扣费',
    `amount`         DECIMAL(12,2) NOT NULL COMMENT '交易金额',
    `balance_before` DECIMAL(12,2) NOT NULL COMMENT '变动前余额',
    `balance_after`  DECIMAL(12,2) NOT NULL COMMENT '变动后余额',
    `operator_name`  VARCHAR(64)   DEFAULT NULL COMMENT '操作人',
    `remark`         VARCHAR(255)  DEFAULT NULL COMMENT '备注',
    `create_time`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`    DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `deleted`        TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`        INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    KEY `idx_ict_card_no` (`card_no`),
    KEY `idx_ict_create_time` (`create_time`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='IC卡资金流水';

DROP TABLE IF EXISTS `t_reconcile_record`;
CREATE TABLE `t_reconcile_record` (
    `id`             BIGINT        NOT NULL COMMENT '主键',
    `batch_no`       VARCHAR(64)   DEFAULT NULL COMMENT '对账批次号',
    `bill_no`        VARCHAR(64)   DEFAULT NULL COMMENT '账单号',
    `payment_no`     VARCHAR(64)   DEFAULT NULL COMMENT '支付单号',
    `customer_no`    VARCHAR(64)   NOT NULL COMMENT '用户编号',
    `company_code`   VARCHAR(64)   NOT NULL COMMENT '所属公司编码',
    `bill_amount`    DECIMAL(12,2) DEFAULT 0 COMMENT '应付金额',
    `paid_amount`    DECIMAL(12,2) DEFAULT 0 COMMENT '实付金额',
    `diff_amount`    DECIMAL(12,2) DEFAULT 0 COMMENT '差额',
    `status`         TINYINT       DEFAULT 0 COMMENT '结果:0待对账 1一致 2不一致',
    `reconcile_time` DATETIME      DEFAULT NULL COMMENT '对账时间',
    `remark`         VARCHAR(512)  DEFAULT NULL COMMENT '差异说明',
    `create_time`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`    DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `create_by`      BIGINT        DEFAULT NULL,
    `update_by`      BIGINT        DEFAULT NULL,
    `deleted`        TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`        INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    KEY `idx_rc_batch_no` (`batch_no`),
    KEY `idx_rc_customer_no` (`customer_no`),
    KEY `idx_rc_company_code` (`company_code`),
    KEY `idx_rc_status` (`status`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='对账记录';
```

## 5. 端点矩阵（13 端点）

| # | 端点 | 方法 | 权限码 | @OperLog(module="payment") |
|---|---|---|---|---|
| 1 | /api/payment/create | POST | payment:pay:create | create-payment |
| 2 | /api/payment/success | POST | payment:pay:success | pay-success |
| 3 | /api/payment/refund | POST | payment:pay:refund | refund |
| 4 | /api/payment/page | GET | payment:pay:query | —（读） |
| 5 | /api/payment/iccard/open | POST | iccard:card:open | open-card |
| 6 | /api/payment/iccard/recharge | POST | iccard:card:recharge | recharge |
| 7 | /api/payment/iccard/consume | POST | iccard:card:consume | consume |
| 8 | /api/payment/iccard/report-loss | POST | iccard:card:loss | report-loss |
| 9 | /api/payment/iccard/page | GET | iccard:card:query | —（读） |
| 10 | /api/payment/iccard/trans/page | GET | iccard:trans:query | —（读） |
| 11 | /api/payment/iccard/trans/export | GET | iccard:trans:export | export-iccard-trans |
| 12 | /api/payment/reconcile/run | POST | reconcile:run:execute | reconcile-run |
| 13 | /api/payment/reconcile/page | GET | reconcile:record:query | —（读） |

- @PreAuthorize("@ss.hasPermi('…')") 13/13；@OperLog 写端 9（含流水导出）；读端 4 零挂牌
- 参数保真：success/refund=@RequestParam paymentNo(+tradeNo/amount)；report-loss=POST @RequestParam cardNo；trans/page=@RequestParam cardNo（isBlank 守卫）+current/size；reconcile/run=@RequestBody List<ReconcileRecord>
- Result<Page>→Result<PageResult<T>> 适配 ×4（page→PageResult.of(p.getTotal(),current,size,p.getRecords())）
- trans/export：iccard-trans.xlsx + filename*=utf-8'' + sheet「IC卡流水」（旧源逐字）

## 6. 实体/Service/Controller 逐字口径

- **四实体**（org.openwater.payment.entity）：PaymentOrder（@TableName t_payment_order；11 业务+平铺 by 2）；IcCard（t_ic_card；8 业务+by 2）；IcCardTrans（t_ic_card_trans；8 业务、**无 by 字段**）；ReconcileRecord（t_reconcile_record；11 业务+by 2）。全部 extends MpBaseEntity+@Data+@EqualsAndHashCode(callSuper=true)；createBy/updateBy 平铺 Long 无填充（仅三表有）。
- **PaymentService**：extends IService<PaymentOrder>；createPayment/paySuccess/refund；javadoc 删改备案（Kafka→联动账单核销）。
- **PaymentServiceImpl**：@Slf4j @Service @RequiredArgsConstructor extends ServiceImpl<PaymentOrderMapper,PaymentOrder>+final BillingService（D-P2）；PAY_SEQ/nextPaymentNo 逐字；三方法逐字（字面量改 STATUS_* 常量对位）；checkBilling 适配（D-P2：`private void checkBilling(String failPrefix, Supplier<?> call)`→`Runnable`/lambda 直调+BusinessException rethrow/其他 wrap）。
- **IcCardService/IcCardServiceImpl**：接口 5 方法；实现 @RequiredArgsConstructor+final IcCardTransMapper；@RedisLock 四方法逐字（D-P1）；openCard/recharge/consume/reportLoss/getByCardNo/ensureTradeable/saveTrans 逐字；currentOperator 改 SecurityContext credentials（D-P4）；listTransForExport 逐字（IN 批量防 N+1+「-」占位备案）。
- **ReconcileService/Impl**：reconcileBatch/autoReconcile 逐字；final BillMapper（org.openwater.billing.mapper，D-P2 pom）+PaymentOrderMapper；BATCH_SEQ/nextBatchNo 逐字。
- **三 Controller**：@RestController+@RequestMapping（D-P5）+@RequiredArgsConstructor；端点/参数逐字（@SysLog/@Operation/@InternalApi/@RequireRoles→@PreAuthorize+@OperLog 映射按 §5）；PaymentController.page/IcCardController.page/ReconcileController.page 内联 lambdaQuery 旧款保留+PageResult.of 适配；IcCardController trans/page 用 icCardTransMapper.selectPage（LambdaQueryWrapper eq cardNo isBlank 守卫）。
- **IcCardTransExcelVO**：9 列逐字（@NumberFormat("#.00") ×3/@DateTimeFormat("yyyy-MM-dd HH:mm:ss") transTime）。

## 7. V11__payment_seed.sql

**菜单 17 行**（列序照 V5/V7/V9：(id,parent_id,name,path,component,icon,sort,menu_type,perm)；BUTTON 行 path/component/icon=NULL）：

| id | parent | name | path | component | icon | sort | type | perm |
|---|---|---|---|---|---|---|---|---|
| 4800 | 0 | 收费支付 | /payment | NULL | wallet | 50 | 1 | NULL |
| 4810 | 4800 | 支付管理 | /payment/pay | payment/pay/index | credit-card | 1 | 2 | NULL |
| 4811 | 4810 | 创建支付单 | | | | 1 | 3 | payment:pay:create |
| 4812 | 4810 | 支付成功回调 | | | | 2 | 3 | payment:pay:success |
| 4813 | 4810 | 退款 | | | | 3 | 3 | payment:pay:refund |
| 4814 | 4810 | 支付单查询 | | | | 4 | 3 | payment:pay:query |
| 4820 | 4800 | IC卡管理 | /payment/iccard | payment/iccard/index | bank-card | 2 | 2 | NULL |
| 4821 | 4820 | 开卡 | | | | 1 | 3 | iccard:card:open |
| 4822 | 4820 | 充值 | | | | 2 | 3 | iccard:card:recharge |
| 4823 | 4820 | 扣费 | | | | 3 | 3 | iccard:card:consume |
| 4824 | 4820 | 挂失 | | | | 4 | 3 | iccard:card:loss |
| 4825 | 4820 | 卡片查询 | | | | 5 | 3 | iccard:card:query |
| 4826 | 4820 | 流水查询 | | | | 6 | 3 | iccard:trans:query |
| 4827 | 4820 | 流水导出 | | | | 7 | 3 | iccard:trans:export |
| 4830 | 4800 | 对账管理 | /payment/reconcile | payment/reconcile/index | finished | 3 | 2 | NULL |
| 4831 | 4830 | 执行对账 | | | | 1 | 3 | reconcile:run:execute |
| 4832 | 4830 | 对账查询 | | | | 2 | 3 | reconcile:record:query |

（设计呈现草稿「13 行」为笔误：13 为权限码数；菜单实为 1 DIR+3 MENU+13 BUTTON=**17 行**，role_menu 17 对。）
- role_menu 17 对全 (2001,X)；operator 2002 零授（仅注释提及）。本步不新增演示种子（Step 3 demo 单+冒烟链数据已够催缴/对账演示）。

## 8. 测试编排（目标 ≈20：旧测逐字带入+D-P2 适配+新红线测）

- **PaymentServiceImplTest**（org.openwater.payment.service.impl）：旧测逐字带入+D-P2 适配（@Mock BillingClient→@Mock BillingService；checkBilling 桩改直调语义）；新增红线测（plan 定稿）：paySuccess 幂等重放同 tradeNo/异 tradeNo 拒/终态拒/抢占 claimed==0 回查双路径/refund 抢占失败拒/金额非法拒——旧测若无则按红线补齐。
- **IcCardServiceImplTest**（org.openwater.payment.service.impl）：旧测逐字带入（consumeRejectsLostCardBeforeChangingBalance/rechargeRejectsLostCardBeforeChangingBalance 等）；新增：recharge 原子累加+saveTrans captor（balance_before/after 链一致）/consume 余额不足拒/openCard 查重 409 式拒/reportLoss 状态机。
- **ReconcileServiceImplTest**（如有旧测则带入；无则新增）：dedupe updateById vs save 双路径/autoReconcile skip 已对平/diff==0→1 否则 2。
- 陷阱预防（spec §9 通道，先例 a714508/c2ba426/61a77ff/af553bb）：三 Service 均 lambdaQuery/lambdaUpdate 触发→@BeforeEach setField entityClass+@BeforeAll TableInfoHelper.initTableInfo(X.class)；Mockito 纯 mock；setField baseMapper 旧款。

## 9. 红线（测试/Gate 必测）

- **R-P1 支付回调幂等+重放**：同 tradeNo 重放 return；异 tradeNo 拒；终态 3/4 拒复活；tradeNo 唯一绑定；原子抢占 in(0,1)→2+pay_time；claimed==0 回查双路径
- **R-P2 退款核销回滚**：抢占 eq(2)→4 防并发重复退款；金额 >0 且 ≤payAmount；billNo→rollbackBill 递减联动（Step 3 R-B3 复用）
- **R-P3 IC 卡流水余额一致性**：原子 setSql（条件扣减 apply IFNULL>=amount）；saveTrans 同事务（流水写失败整体回滚）；balance_before/after 与余额链一致；@RedisLock leaseTime=-1 看门狗
- **R-P4 账单核销原子性**：Step 3 已闭（settleBill 直调复用）
- **R-P5 单号幂等**：PAY-/BATCH- 款式逐字（uk_payment_no 兜底）
- **R-P6 迁移纪律**：V1~V9 零改动；V10/V11 由 Flyway apply

## 10. pom 接线

- `modules/module-payment/pom.xml`：=module-billing pom 基底+改写（artifactId=openwater-module-payment/name=OpenWater :: Modules :: Payment/description=收费支付模块：支付单/退款/IC卡/对账（回调幂等/退款回滚/流水余额一致））；easyexcel 块注释→「EasyExcel（IC卡流水导出）。」；**删块 A（module-metering）/块 B（module-asset）**；块 A′=module-billing 依赖+D-P2 注释；其余六件套+module-system+easyexcel 3.3.3+lombok+test 逐字保留。
- 根 pom：modules 行 billing 后+depMgmt billing 条目后（同款注释+${project.version}）；server pom：billing 依赖行后+注释+无版本依赖。

## 11. Gate 冒烟（14 行）

1. admin 登录 → token（userId=5001）
2. generate CUST-SM-PAY-00/2026-11-01/usage 10 → total=28.00 status=0（复用 /api/billing/generate）
3. create payment（billNo=该单/payAmount=28/payChannel=counter）→ paymentNo=PAY-… payStatus=0
4. paySuccess(paymentNo, TRADE-001) → payStatus=2 + **bill paid=28 status=1**（R-P4 核销联动）
5. 同参数二次 paySuccess → **幂等重放同单 return**（R-P1）
6. paySuccess 异 tradeNo=TRADE-002 → 1501「支付单已成功且交易号不一致」（R-P1）
7. refund(paymentNo, 10) → payStatus=4 + **bill paid=18**（R-P2+R-B3 联动递减）
8. refund 二次同参 → 幂等 return（R-P2）
9. iccard open CARD-SM-001 → recharge 100 → balance=100+total_recharge=100+trans(before=0/after=100)（R-P3）
10. consume 30 → balance=70 + trans(before=100/after=70)；trans/page count=2
11. reconcile/run 显式 1 条（billNo=该单/bill_amount=28/paid_amount=28）→ status=1；reconcile/page 可查
12. operator(5002)：create+recharge 双 403「没有相关权限」，BAD_WRITE=0
13. oper_log module='payment' 9 action 全≥1
14. Flyway history 恰 11 行 success=1（v1~v11）；`mvn clean verify` 全绿（175+新增）

## 12. 参考文件

- 模板：Step 3 spec/plan（文体+编排）；台账 PROGRESS（Gate 段后追加）
- 代码先例：module-billing（V8/V9/T4/T5/T6 同构）；starter-cache（RedisLock/Aspect）
- 旧仓源：water-service-payment / water-service-iccard / water-service-reconcile / sql/init.sql / sql/upgrade-003
- 迁移：V1~V9 冻结；本步 V10/V11
