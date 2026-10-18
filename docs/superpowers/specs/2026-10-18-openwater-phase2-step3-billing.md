# OpenWater Phase ② Step 3：module-billing（账单+阶梯+催缴）实施规格（设计确认稿）

- 日期：2026-10-18
- 状态：设计已获用户确认（「确认」@88@，含 D-B1~D-B8 全推荐案）；本文为实施唯一口径
- 上游真相：`specs/2026-10-17-openwater-open-source-design.md`（项目级 §5/§7/§9/§10）+ `specs/2026-10-17-openwater-phase2-decomposition.md`（Step 3 行=账单+阶梯+催缴，旧单测带入、账单生成/违约金 SQL 保真）+ Step 2 模块先例（module-metering 同构模板）
- 执行方式：三段式 subagent（实现→spec 评审→quality 评审），每任务定点 commit，禁 `git add -A`；连续执行，三类分歧例外请示

## 1. 范围与砍除

**收编（逐字 port）**：
| 旧源文件 | 内容 | 去向 |
|---|---|---|
| `water-service-billing/.../service/impl/BillingServiceImpl.java`（237 行） | generateBill 幂等重放/阶梯计费/settleBill 核销原子/rollbackBill 退款回滚/listForExport | `org.openwater.billing.service.impl.BillingServiceImpl` |
| `water-service-billing/.../service/BillingService.java`（39 行） | 接口 5 方法 | `org.openwater.billing.service.BillingService` |
| `water-service-billing/.../controller/BillingController.java`（89 行） | 6 端点 | `org.openwater.billing.controller.BillingController` |
| `water-service-billing/.../excel/BillExcelVO.java`（64 行） | 13 列导出视图 | `org.openwater.billing.excel.BillExcelVO` |
| `water-data-center/.../controller/UrgeController.java`（237 行） | 催缴分页+违约金试算+SQL 聚合汇总+导出 | `org.openwater.billing.controller.UrgeController` |
| `water-data-center/.../excel/UrgeExcelVO.java`（44 行） | 11 列催缴单视图 | `org.openwater.billing.excel.UrgeExcelVO` |
| `water-data-center/.../util/Aggregates.java`（25 行） | selectMaps 聚合转换 | `org.openwater.billing.util.Aggregates`（D-B5） |
| `water-service-billing/.../test/BillingServiceImplTest.java`（149 行） | 旧 9 单测带入 | 测试类同款逐字 |
| `water-data-center/.../test/UrgeSummaryTest.java`（49 行） | 旧 1 单测带入 | 测试类同款逐字 |

**砍除**：Feign（`BillingClient`→服务层直调+HTTP 权限化双轨）、`@InternalApi`（改 @ss.hasPermi，D-B2）、`@SysLog`/@Operation（换 @OperLog）、water-gateway 路由、water-data-center kafka 消费方（CompanyDataConsumer 用 BillingClient 属数据中心域，非本步）、water-common 重复实体（`com.water.supply.entity.*` 平射统一）

**不迁（Step 4 范围）**：t_payment_order / t_ic_card / t_ic_card_trans / t_reconcile_record 四表与 payment/IC 卡/对账服务

**不复建（单源已立）**：WaterPriceTier 实体/Mapper/CRUD 在 Step 2 module-metering——billing 只消费（D-B1）

## 2. 溯源档案

| 事实 | 出处 |
|---|---|
| t_bill DDL 16+基列、uk_bill_no、uk_bill_natural(customer_no,bill_month)、idx×3 | `water-supply-platform/sql/init.sql` L125~151 |
| 逾期演示种子 1 行 | `water-supply-platform/sql/demo-bill-overdue.sql`（BILL-URGE-DEMO-001，CUST-002 李四 SEC001，2026-05-01 账期，total 200 paid 0，出账 2026-06-01） |
| 生成/重放/核销/回滚/阶梯计费 | BillingServiceImpl（见 §6 逐字口径；`@Transactional(rollbackFor=Exception.class)` 四方法） |
| 单号款式 BILL-yyyyMMdd+%05d+3 位随机 | BillingServiceImpl L37~44（AtomicLong BILL_SEQ；uk_bill_no 兜底） |
| 核销原子 SQL | BillingServiceImpl L131~137：`setSql paid_amount=IFNULL(paid_amount,0)+{0}` + CASE WHEN 置 1 + `.in("status",0,2)`，rows==0 抛「账单状态已变化，请刷新后重试：」 |
| 回滚递减 SQL | BillingServiceImpl L159~163：`setSql paid_amount=GREATEST(IFNULL(paid_amount,0)-{0},0)` + CASE WHEN >=total 置 1 ELSE 保持 |
| 阶梯计费分段 | BillingServiceImpl L209~236：status=1+deleted=0+companyCode NULL-or-eq，orderByAsc minTon；空档 ZERO；`overlap=cap-prevMax` 交集累乘；setScale(2,HALF_UP) |
| 违约金公式 | UrgeController javadoc+L213~218：`本金×日费率×逾期天数，封顶 LEAST(本金)`；《城镇供水价格管理办法》第三十二条+《民法典》第585条；配置 `water.urge.overdue-days:30 / late-fee-daily-rate:0.001 / pay-deadline-days:15` |
| 违约金 SQL 聚合 | UrgeController L163~188 summaryOf：`ROUND(GREATEST(total-paid,0),2)`、`DATEDIFF(CURDATE(),DATE(generate_time))`、`LEAST(ROUND(u*rate*days,2),u)`，COUNT/SUM 双列 selectMaps |
| 催缴筛选 | UrgeController L148~160：status=0 + generate_time<deadline + deleted=0 + companyCode eq + keyword OR-like(bill_no/customer_no/customer_name) + orderByAsc generateTime |
| 地址回填 | UrgeController L221~234：customerNo IN 批量查 Customer 补 address |
| 旧测试款型 | BillingServiceImplTest：@InjectMocks+@Mock 双 mapper+`ReflectionTestUtils.setField(service,"baseMapper",mapper)`；UrgeSummaryTest：构造器 new UrgeController(billMapper,customerMapper)+setField 两配置 |
| OpenWater 资金 ResultCode 现成 | BILLING_FAILED=1501（零新增枚举）；PAYMENT_FAILED=1301/IC_CARD_FAILED=1401/RECONCILE_FAILED=1201 留 Step 4 |

## 3. D-B 决策记录（用户已批）

| # | 决策 | 内容 |
|---|---|---|
| D-B1 | 依赖拓扑 | `module-billing → module-metering`（WaterPriceTierMapper 阶梯计费单源）+ `module-billing → module-asset`（CustomerMapper 催缴地址回填）+ `module-billing → module-system`（@OperLog）。三条单向无环；mapper bean 由 @MapperScan("org.openwater.**.mapper") 全局注册，编译期可见性由 pom 依赖保证（asset 接 module-system 先例同款） |
| D-B2 | 内部接口权限化 | 旧 @InternalApi 四端点（generate/generate-batch/settle/rollback）改挂 @ss.hasPermi 权限码（Step 2 D-M2「submit 收编」先例）；Step 4 payment 直接注入 BillingService 服务层调用，不走 HTTP |
| D-B3 | 单号保真 | `BILL-yyyyMMdd+%05d(BILL_SEQ)+%03d(随机)` 逐字保留（**不**改 asset CA 款式）；uk_bill_no 最终兜底；实现注释备案多实例随机段动机 |
| D-B4 | 催缴配置零文件 | 三个 @Value 默认值保留（30/0.001/15），server yml 不加任何 water.urge.* 配置，开源即跑 |
| D-B5 | Aggregates 内联移植 | 移为 `org.openwater.billing.util.Aggregates`（module 本地 util，不动 framework；first/asLong/asDecimal 三方法逐字） |
| D-B6 | 阶梯计费补测 | 旧仓 calculateTieredWaterFee 零单测（红线级函数）→ 新增 6 测（产品码零改动，纯测试增强） |
| D-B7 | 菜单与权限码 | V9 种子 47xx 段 11 行 + role_menu 11 对（2001 全授/2002 零授）；8 权限码（§5） |
| D-B8 | 逾期演示种子 | demo-bill-overdue.sql 1 行并入 V9（Gate 催缴冒烟直接有数据；CUST-002 客户不存在时地址回填落 "-"，备案） |

**附加裁定**：
- **BillStatusEnum 不迁**：旧枚举在业务代码内零引用（impl 用字面量+switch statusText），枚举砍除，实体以 int 常量 STATUS_UNPAID/PAID/OVERDUE/CANCELLED=0/1/2/3 成文（Step 2 常量款型）。
- **calculateTieredWaterFee 保留 public 且不进接口**：旧签名（impl-only public method）逐字，测试直调 impl。
- **回滚状态不降级瑕疵备案**：rollbackBill CASE `GREATEST(...)>=total THEN 1 ELSE status END`——已缴单回滚后 status 保持 1（旧源语义，逐字保真，Phase ③ 债务台账记录，不改行为）。

## 4. V8__billing.sql（t_bill DDL）

```sql
-- =============================================================
-- V8: 账单表（module-billing）
-- 业务列逐字转录自 water-supply-platform/sql/init.sql L125~151（t_bill）
-- 基列五件套归一（D-M7 同款）：t_bill 保留旧 create_by/update_by（平铺无自动填充）、
--   补 version INT 归一 MpBaseEntity 五件套
-- id 策略：DDL 声明 AUTO_INCREMENT，实体 ASSIGN_ID 显式雪花携 id（自增休眠，V4 同款声明）
-- uk_bill_no / uk_bill_natural 旧名逐字保留；普通索引按规约前缀化 idx_bill_*
-- 本文件只写，由 Flyway 启动 apply
-- =============================================================
DROP TABLE IF EXISTS `t_bill`;
CREATE TABLE `t_bill` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `bill_no`       VARCHAR(64)  NOT NULL COMMENT '账单号',
    `customer_no`   VARCHAR(64)  NOT NULL COMMENT '用户编号',
    `customer_name` VARCHAR(64)  DEFAULT NULL COMMENT '用户名',
    `company_code`  VARCHAR(64)  NOT NULL COMMENT '所属公司编码',
    `bill_month`    DATE         DEFAULT NULL COMMENT '账单月份',
    `usage_amount`  DECIMAL(12,2) DEFAULT 0 COMMENT '用水量',
    `water_fee`     DECIMAL(12,2) DEFAULT 0 COMMENT '水费',
    `sewage_fee`    DECIMAL(12,2) DEFAULT 0 COMMENT '污水处理费',
    `extra_fee`     DECIMAL(12,2) DEFAULT 0 COMMENT '附加费',
    `total_amount`  DECIMAL(12,2) DEFAULT 0 COMMENT '应收金额',
    `paid_amount`   DECIMAL(12,2) DEFAULT 0 COMMENT '已收金额',
    `status`        TINYINT      DEFAULT 0 COMMENT '状态:0未缴 1已缴 2逾期 3作废',
    `generate_time` DATETIME     DEFAULT NULL COMMENT '出账时间',
    -- 统一基列
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `create_by`     BIGINT       DEFAULT NULL,
    `update_by`     BIGINT       DEFAULT NULL,
    `deleted`       TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`       INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_bill_no` (`bill_no`),
    UNIQUE KEY `uk_bill_natural` (`customer_no`, `bill_month`),
    KEY `idx_bill_customer_no` (`customer_no`),
    KEY `idx_bill_company_code` (`company_code`),
    KEY `idx_bill_status` (`status`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='账单';
```

## 5. 端点矩阵（8 端点，/api/billing/**）

| # | 端点 | 方法 | 权限码 | @OperLog(module="billing") |
|---|---|---|---|---|
| 1 | /api/billing/generate | POST | billing:bill:generate | generate-bill |
| 2 | /api/billing/generate-batch | POST | billing:bill:generate-batch | generate-batch |
| 3 | /api/billing/settle | POST | billing:bill:settle | settle-bill |
| 4 | /api/billing/rollback | POST | billing:bill:rollback | rollback-bill |
| 5 | /api/billing/page | GET | billing:bill:query | —（读） |
| 6 | /api/billing/export | GET | billing:bill:export | export-bill |
| 7 | /api/billing/urge/page | GET | billing:urge:query | —（读） |
| 8 | /api/billing/urge/export | GET | billing:urge:export | export-urge |

- @PreAuthorize("@ss.hasPermi('…')") 8/8；@OperLog 写端 6（含 2 导出，D-M4 同款口径）；读端 2 零挂牌
- settle/rollback 参数保持 @RequestParam（billNo/paidAmount、billNo/refundAmount(required=false)）
- page 返回 Result<PageResult<Bill>>（旧 Result<Page<Bill>> 适配：PageResult.of(total, current, size, records)，备案）
- export 文件名 bills.xlsx、sheet「账单列表」；urge export 文件名 urge-notice-yyyy-MM-dd.xlsx、sheet「催缴单」、payDeadline=今+15 天
- UrgeController.page 返回 Result<Map<String,Object>>：records(UrgeRow)/total/summary(count,totalUnpaid,totalLateFee,totalDue)/config(三配置)

## 6. 实体与 Service/Controller 逐字口径

**Bill 实体**（org.openwater.billing.entity.Bill）：@Data+@EqualsAndHashCode(callSuper=true)+@TableName("t_bill") extends MpBaseEntity；业务字段 13 个逐字（billMonth 用 **LocalDate**）；平铺 createBy/updateBy Long 无填充（D-M7，t_meter_read_record 同款）；int 常量 STATUS_UNPAID=0/STATUS_PAID=1/STATUS_OVERDUE=2/STATUS_CANCELLED=3。

**BillingService 接口**：extends IService<Bill>，5 方法（generateBill/generateBatch/settleBill/rollbackBill/listForExport）javadoc 逐字。

**BillingServiceImpl**：@Slf4j @Service **@RequiredArgsConstructor** extends ServiceImpl<BillMapper, Bill>（旧款保留：baseMapper 走 ServiceImpl 继承注入，**与 T4/T5 构造器注入款型差异备案**；final waterPriceTierMapper 由 @RequiredArgsConstructor 生成构造器）；静态 BILL_SEQ+nextBillNo/nvl 逐字；generateBill/generateBatch/settleBill/rollbackBill/listForExport/statusText/calculateTieredWaterFee 逐字 port；calculateTieredWaterFee 保留 public（不进接口）。

**BillingController**：@RestController @RequestMapping("/api/billing") @RequiredArgsConstructor；6 端点逐字（@SysLog→@OperLog(module="billing",action=矩阵)、@InternalApi→@PreAuthorize、Result<Page<Bill>>→Result<PageResult<Bill>>）；@Operation 注解砍除（OpenWater 无 swagger 依赖，备案）。

**UrgeController**：@RestController @RequestMapping("/api/billing/urge") @RequiredArgsConstructor；注入 BillMapper（本模块）+ CustomerMapper（org.openwater.asset.mapper，D-B1）；三个 @Value 逐字；UrgeRow 内部 @Data 类逐字；page/export/buildWrapper/summaryOf/toUrgeRows 逐字（SQL 聚合字符串、Aggregates 调用、ChronoUnit 天数、批量地址回填全部保真）；@SysLog→@OperLog（module="billing"，action=urge-page/export-urge…→ 按 §5 矩阵：page 读端零挂牌、export 挂 export-urge）；@Operation 砍除。

**Aggregates**：org.openwater.billing.util，final 类私有构造，first/asLong/asDecimal 三方法逐字（null→0 语义）。

**跨模块引用**：`org.openwater.metering.entity.WaterPriceTier` + `org.openwater.metering.mapper.WaterPriceTierMapper`（计费）；`org.openwater.asset.entity.Customer` + `org.openwater.asset.mapper.CustomerMapper`（地址回填，Customer.address 已在 Step 1 实体 L31）。

## 7. V9__billing_seed.sql

**菜单 11 行**（列序照 V5/V7：id,parent_id,name,path,component,icon,sort,menu_type,perm；BUTTON 行 parent/path/component/icon 为 NULL）：

| id | parent | name | path | component | icon | sort | type | perm |
|---|---|---|---|---|---|---|---|---|
| 4700 | 0 | 账单管理 | /billing | NULL | money | 40 | 1 | NULL |
| 4710 | 4700 | 账单查询 | /billing/bill | billing/bill/index | tickets | 1 | 2 | NULL |
| 4711 | 4710 | 生成账单 | | | | 1 | 3 | billing:bill:generate |
| 4712 | 4710 | 批量生成 | | | | 2 | 3 | billing:bill:generate-batch |
| 4713 | 4710 | 账单核销 | | | | 3 | 3 | billing:bill:settle |
| 4714 | 4710 | 账单回滚 | | | | 4 | 3 | billing:bill:rollback |
| 4715 | 4710 | 账单列表 | | | | 5 | 3 | billing:bill:query |
| 4716 | 4710 | 账单导出 | | | | 6 | 3 | billing:bill:export |
| 4720 | 4700 | 催缴管理 | /billing/urge | billing/urge/index | bell | 2 | 2 | NULL |
| 4721 | 4720 | 催缴查询 | | | | 1 | 3 | billing:urge:query |
| 4722 | 4720 | 催缴导出 | | | | 2 | 3 | billing:urge:export |

- role_menu 11 对全 (2001,X)；operator 2002 零授（仅注释提及）
- **催缴演示账单 1 行**（D-B8，demo-bill-overdue.sql 逐字）：id=900000000000002001, bill_no=BILL-URGE-DEMO-001, CUST-002/李四/SEC001, bill_month=2026-05-01, usage 80.00, water 200.00, total 200.00, paid 0.00, status 0, generate_time=2026-06-01 00:00:00；基列补 version=0（其余 create_time/update_time 随源值）

## 8. 测试编排（20 测试：旧 10 逐字 + 新增 10）

**BillingServiceImplTest**（org.openwater.billing.service.impl）：
- 旧 9 测逐字带入（returnsExistingBillForSameCustomerAndBillMonth / settleBillAtomicallyAccumulatesAndReturnsUpdated / settleBillThrowsWhenBillNotExists / settleBillRejectsNegativeAmount / settleBillRejectsCancelledBillBeforeUpdating / settleBillRejectsAmountThatWouldExceedTotal / rollbackBillRejectsCancelledBillBeforeUpdating / rollbackBillDecrementByRefundAmount / rollbackBillReturnsNullWhenNotExists）——@ExtendWith(MockitoExtension)+@InjectMocks+@Mock BillMapper/WaterPriceTierMapper+setField(service,"baseMapper",mapper) 旧款逐字
- 新增 calculateTieredWaterFee 6 测（D-B6，mock waterPriceTierMapper.selectList 返构造档位表）：①无档→ZERO ②单档[0,∞) 3.0 元 usage 10→30.00 ③三档种子 usage 250→**770.00**（180×2.8+70×3.8）④usage 300→**1032.00**（504+80×3.8+40×5.6）⑤边界 usage 180→**504.00**（恰第一档）⑥跨档 usage 200→**580.00**（504+20×3.8）
- 陷阱预防案（spec §9 条款）：@BeforeEach `ReflectionTestUtils.setField(service,"entityClass",Bill.class)`（T4/T5 同款）+ @BeforeAll TableInfoHelper.initTableInfo(MapperBuilderAssistant(new MybatisConfiguration(),""), Bill.class)（settleBill/rollbackBill/listForExport 走 this.lambdaQuery()）

**UrgeControllerTest**（org.openwater.billing.controller）：
- 旧 1 测逐字带入（pageSummaryAggregatesViaSql：selectMaps 桩 3 行聚合→summary count=3/totalUnpaid=300.00/totalLateFee=9.00/totalDue=309.00）——构造器 new UrgeController(billMapper,customerMapper)+@BeforeEach setField overdueDays=30/lateFeeDailyRate=0.001 旧款
- 新增 4 测：①lateFee 封顶（rate 0.5×days 100 → LEAST 本金）②unpaid=0→fee=0 ③generateTime=今→days=0→fee=0 ④page 返回 config 三键（overdueDays/lateFeeDailyRate/payDeadlineDays）
- 陷阱预防：@BeforeAll initTableInfo(Bill.class)（buildWrapper LambdaQueryWrapper SFunction 解析）

## 9. 红线（测试/Gate 必测）

- **R-B1 账单幂等**：uk_bill_natural(customer_no,bill_month)；generateBill 预查重放（命中即返不 insert）+ DataIntegrityViolationException 回查兜底（双路径，T4 同款）
- **R-B2 核销原子性**：setSql 原子累加 + status IN(0,2) 条件 + CASE WHEN 缴清置 1；负数/超额/不可核销态/rows==0 四拒绝
- **R-B3 退款回滚**：GREATEST 递减不穿越 0；作废单拒滚；账单不存在静默 null（支付直付兼容语义）
- **R-B4 违约金 SQL 保真**：行算（×rate×days 封顶 LEAST）与 SQL 聚合（GREATEST/DATEDIFF/LEAST）逐字段一致；三配置默认值
- **R-B5 阶梯计费**：分段交集 cap-prevMax、∞ 档（maxTon null）、setScale(2,HALF_UP)
- **R-B6 迁移纪律**：V1~V7 零改动；V8/V9 由 Flyway apply；uk 旧名逐字

## 10. pom 接线（T1 教训：depMgmt 条目本次直接写入 plan）

- `modules/module-billing/pom.xml`：parent=openwater-parent；artifactId=openwater-module-billing；name=OpenWater :: Modules :: Billing；description=账单模块：账单生成/核销/回滚/阶梯计费/欠费催缴（幂等 uk/核销原子/违约金保真）；依赖：openwater-common/web/security/data/cache/mq（六件套）+ openwater-module-system（@OperLog 单源）+ **openwater-module-metering**（WaterPriceTier 计费单源）+ **openwater-module-asset**（Customer 地址回填）+ easyexcel 3.3.3（模块级自管，注释同 metering）+ lombok(provided) + spring-boot-starter-test(test)——全部无版本（easyexcel 除外）
- 根 pom `<modules>`：metering 行后加 `<module>modules/module-billing</module>`
- 根 pom `<dependencyManagement>`：asset 条目后加 metering 同款注释+`openwater-module-billing ${project.version}` 条目（**T1 偏离教训固化：缺此行 server 无版本声明无法解析，首跑即红**）
- server pom：asset 依赖行后加注释行+无版本 `<dependency>openwater-module-billing</dependency>`

## 11. Gate 冒烟（12 行）

1. admin 登录 → token（userId=5001）
2. generate CUST-SM-BILL-00/月 2026-10-01/HQ001/usage 250（waterFee 不传）→ **阶梯计费 waterFee=770.00、total=770.00**、billNo BILL- 前缀、status=0
3. 同 (customer_no,bill_month) 二次 generate → **同 id 幂等红线**（R-B1）
4. settle 100 → paid=100 status=0（未缴清）
5. settle 1000 → 400「核销金额超过应缴金额」（R-B2 超额拒绝）
6. settle 670 → paid=770 **status=1 已缴**
7. 再 settle → 400「账单当前状态不可核销」
8. generate 月 2026-09-01（同客户第二单）→ settle 50 → rollback 50 → **paid=0 status=0**（R-B3 干净回滚路径）
9. urge/page → **count=1（demo 单）**、totalUnpaid=200.00、totalLateFee=**27.80**（200×0.001×139 天，2026-10-18 基准；日期漂移按公式重算备案）、config 三键
10. urge/export → xlsx PK 头 50 4B 03 04，户号 CUST-002
11. operator(5002)：generate+settle 双 403「没有相关权限」，BAD_WRITE=0
12. oper_log module='billing' 6 action 全≥1；Flyway history 恰 9 行 success=1（v1~v9）；`mvn clean verify` 全绿（既有 155+新增 20=**175**）

## 12. 参考文件

- 模板：`specs/2026-10-18-openwater-phase2-step2-metering.md`（文体）+ `plans/2026-10-18-openwater-phase2-step2-metering.md`（编排：7 任务/TDD/定点 commit/checkbox）
- 台账：`plans/2026-10-17-openwater-phase1-PROGRESS.md`（Step 2 Gate 段后追加 Step 3 段）
- 代码先例：`modules/module-metering/`（实体/Service/Controller/V6V7 全套同构）+ `modules/module-asset/`（Customer 实体与 mapper）
- 旧仓源：water-service-billing（账单核心）、water-data-center（催缴+Aggregates）、sql/init.sql L125~151、sql/demo-bill-overdue.sql
- 迁移：`server/src/main/resources/db/migration/`（V1~V7 冻结，本步落 V8/V9）
