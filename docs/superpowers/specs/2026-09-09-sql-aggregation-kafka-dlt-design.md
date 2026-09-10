# Dashboard/报表 SQL 聚合下推 + Kafka 死信队列设计

日期：2026-09-09
范围：`water-supply-platform` 后端（主体在 `water-data-center`，枚举在 `water-common`）
用户确认的决策：
- 改造范围为**全量统计入口**（Dashboard、报表、工单/告警/水表/巡检/催缴统计接口）；导出与业务扫描不改
- 聚合方式为**方案 A：SQL 只返回聚合结果**，彻底去掉 `selectList(null)` 全表拉取
- 聚合返回值用 **DTO 实体**（类型安全），不用裸 `Map`
- Kafka 消费异常**抛给 Spring Kafka 走本地重试 + DLT**，本地同步重试 **3 次**
- DLT 消费后**写入 `DataSyncRecord`** 落库监控

## 1. 背景与问题

两类已确认的缺陷：

1. **统计接口全表内存聚合**：`DashboardController` 的 `stats()/billStatus()/companyUsage()/nrw()` 用 `selectList(null)` 把整张 bill/payment/meter_read_record 表拉进 JVM 再 `stream().reduce/groupingBy`；`trend()` 循环 7 天逐天拉明细；`workorderReport()` 拉整年工单；`RepairOrderServiceImpl/AlarmServiceImpl/MeterInfoServiceImpl/InspectionController/WorkOrderController/UrgeController` 的 `stats()/timeliness()/trend()` 同样把全量结果集拉内存计数。数据量增长后这些接口会拖垮 JVM 堆与响应时间。
2. **Kafka 消费无重试无死信**：`CompanyDataConsumer.onMessage()` 用 try/catch 吞掉全部异常（仅回写 `DataSyncRecord=FAILED`），offset 继续前移。瞬时故障（DB 抖动、Feign 超时）无自动重试；不可恢复消息也没有死信落地，只能翻日志。

项目中已有正确范例：`ReportController.monthly()/dmaBalance()`、`DataAccessController.quality()` 用 `selectMaps(QueryWrapper.select("SUM..").groupBy(..))` 做 SQL 聚合。本设计把该惯例推广到全部统计入口。

## 2. 目标与非目标

**目标**
- 所有统计/报表接口的 COUNT/SUM/AVG/GROUP BY 全部下推到 MySQL，Java 侧只做"补零、格式化、组装 DTO"
- Kafka 消费链路具备：本地同步重试 3 次 → 死信 topic（`<原topic>.DLT`）→ DLT 消费写 `DataSyncRecord(DEAD_LETTER)`
- 前端接口返回协议（字段名、结构）完全不变，前端零改动

**非目标（明确排除）**
- 全量导出类接口（`listForExport`、`export()`、日志导出）——是数据搬运输出，不是聚合，另行处理
- 业务扫描 `AlarmServiceImpl.scan()`、对账 `ReconcileServiceImpl.autoReconcile()`（全表 load + 内存 join 属业务关联逻辑，非统计口径，不在本轮）
- 不引入物化表/定时预聚合、不加缓存、不动前端
- 不为 5 个"只有 consumer 配置没有 listener"的模块（billing/iccard/meter/payment/reconcile）配 DLT——它们目前无消费者，无死信可言

## 3. SQL 聚合下推设计

### 3.1 实现惯例（沿用项目现有模式）

- 查询主体用 MyBatis-Plus `selectMaps(new QueryWrapper<T>().select("COUNT(*) AS cnt", "IFNULL(SUM(x),0) AS amt").groupBy(..))`，与 `ReportController.monthly()` 同款；不引入 mapper XML、不加 `@Select` 注解（保持全项目零 XML/零注解 SQL 的现状）
- 聚合结果 `Map<String,Object>` → 在调用方就近转成 DTO（record），DTO 放 `water-data-center/src/main/java/com/water/supply/dto/`（已有 `CompanyDataDTO` 在此）；不放 `water-common`，避免公共模块堆积统计视图对象
- 逻辑删除：全局 `logic-delete-field: deleted` 会让 MP 自动追加 `deleted=0`；与 `ReportController.monthly()` 现状一致，聚合查询同时显式 `.eq("deleted", 0)` 双保险
- 数值口径保持与原实现逐字段一致：`IFNULL(SUM(col),0)` 对应 Java 侧 `filter(nonNull).reduce(ZERO, add)`；比率/精度在 Java 侧 `setScale` 维持原返回值

### 3.2 接口改造清单

下表"改后查询数"指替代原全量拉取的聚合 SQL 数量；`补零`指 Java 侧把不存在的分组（天/月/状态）填 0，保持返回数组长度不变。

| # | 文件 | 方法 | 原实现 | 改后 SQL（要点） | 改后查询数 |
|---|------|------|--------|------------------|-----------|
| 1 | DashboardController | `stats()` | bill/payment 两张全表 `selectList(null)` | `SELECT COUNT(*) cnt, IFNULL(SUM(total_amount),0) amt FROM bill`；`SELECT COUNT(*) cnt, IFNULL(SUM(pay_amount),0) amt FROM payment_order WHERE pay_status=2` | 2 |
| 2 | DashboardController | `trend()` | 7 天循环逐天拉明细 | `SELECT DATE(read_time) d, IFNULL(SUM(usage_amount),0) v FROM meter_read_record WHERE read_time>=? AND <? GROUP BY DATE(read_time)`；bill 按 `DATE(create_time)` 同理；Java 补齐 7 天缺失日期=0 | 2 |
| 3 | DashboardController | `billStatus()` | 全表 + `groupingBy(status)` | `SELECT status, COUNT(*) cnt, IFNULL(SUM(total_amount),0) amt FROM bill GROUP BY status`；Java 按 0-3 四状态补零 | 1 |
| 4 | DashboardController | `companyUsage()` | 全表 + `groupingBy(companyCode, reducing)` | `SELECT company_code, IFNULL(SUM(usage_amount),0) v FROM meter_read_record WHERE company_code IS NOT NULL AND company_code<>'' GROUP BY company_code ORDER BY v DESC LIMIT 10` | 1 |
| 5 | DashboardController | `nrw()` | meter/bill 两张全表 reduce | `SELECT IFNULL(SUM(usage_amount),0) v FROM meter_read_record`；`SELECT IFNULL(SUM(usage_amount),0) v FROM bill`（沿用原口径：不加 status 过滤） | 2 |
| 6 | ReportController | `workorderReport()` | 整年工单拉内存按月/类型/来源循环计数 | ① 月度：`SELECT DATE_FORMAT(create_time,'%Y-%m') ym, COUNT(*) created, SUM(status=2) finished ... GROUP BY ym`；② 类型：`SELECT CASE WHEN order_type=2 THEN '现场复核' WHEN order_type=3 THEN '催缴协办' ELSE '故障维修' END t, COUNT(*) c GROUP BY t`；③ 来源：`CASE WHEN alarm_id IS NOT NULL THEN '报警转工单' WHEN title LIKE '巡检异常%' THEN '巡检转工单' ELSE '手工创建' END` 同理；summary 由 ① 累加 | 3 |
| 7 | RepairOrderServiceImpl | `stats()` | 全量 list + 3 次 filter count | `SELECT status, COUNT(*) c FROM repair_order WHERE deleted=0 GROUP BY status` + `COUNT(*) WHERE DATE(create_time)=CURDATE()` | 2 |
| 8 | RepairOrderServiceImpl | `timeliness()` | 全量 list + average/count | ① `COUNT(*) dispatched, AVG(TIMESTAMPDIFF(MINUTE,create_time,dispatch_time))/60 avg_d WHERE dispatch_time IS NOT NULL AND create_time IS NOT NULL`；② `COUNT(*) finished, AVG(...finish_time...) avg_f, SUM(CASE WHEN TIMESTAMPDIFF(HOUR,create_time,finish_time)<=24 THEN 1 ELSE 0 END) within24`；③ `COUNT(*) WHERE status<>2 AND TIMESTAMPDIFF(HOUR,create_time,NOW())>48` | 3 |
| 9 | AlarmServiceImpl | `timeliness()` | **无过滤整表** list | ① `COUNT(*) handled, AVG(TIMESTAMPDIFF(MINUTE,create_time,handle_time))/60 avg_h WHERE status=1 AND handle_time IS NOT NULL AND create_time IS NOT NULL`；② 同条件 `SUM(CASE WHEN TIMESTAMPDIFF(HOUR,..)<=24 ..) within24`；③ `COUNT(*) WHERE status=0 AND TIMESTAMPDIFF(HOUR,create_time,NOW())>48`；④ `SELECT level, COUNT(*) c, AVG(..)/60 avg_h ... GROUP BY level` | 4 |
| 10 | MeterInfoServiceImpl | `stats()` | 全量 list + merge 计数 | `SELECT status, COUNT(*) c FROM meter_info WHERE deleted=0 GROUP BY status`；故障率 Java 算 | 1 |
| 11 | InspectionController | `stats()` | 条件全量 + 3 次 filter | `SELECT status, COUNT(*) c FROM inspection WHERE deleted=0 GROUP BY status` | 1 |
| 12 | InspectionController | `trend()` | 近 N 天全量 + 逐天 filter | `SELECT DATE_FORMAT(create_time,'%Y-%m-%d') d, COUNT(*) total, SUM(CASE WHEN status=1 THEN 1 ELSE 0 END) finished, SUM(CASE WHEN status=2 THEN 1 ELSE 0 END) abnormal ... GROUP BY d`（`Inspection.ST_FINISHED=1、ST_ABNORMAL=2`；原码语义：finished/abnormal 统计"当日**新建**且当前状态为完成/异常"的记录，按 create_time 分组与原实现一致）；Java 补齐日期 | 1 |
| 13 | WorkOrderController | `timelinessTrend()` | 近 N 天全量 + 逐天 average | `SELECT DATE(create_time) d, COUNT(*) created ... GROUP BY d` + `SELECT DATE(finish_time) d, COUNT(*) finished, AVG(TIMESTAMPDIFF(MINUTE,create_time,finish_time))/60 avg_h WHERE finish_time IS NOT NULL AND create_time IS NOT NULL ... GROUP BY d`（原码语义：created 按 create_time、finished/avg 按 **finish_time** 归日）；Java 按天合并补零 | 2 |
| 14 | UrgeController | `page()` | 明细已是 `selectPage` 分页；`selectList(buildWrapper)` 全量拉**只为算 summary**，且 `lateFee` 为 Java 试算（`unpaid×日费率×逾期天数` 封顶本金），非表字段 | summary 单条聚合 SQL（条件与 `buildWrapper` 完全一致：`status=0 AND generate_time<deadline AND deleted=0` + 可选 companyCode/keyword）：<br>`SELECT COUNT(*) cnt,`<br>`IFNULL(SUM(u),0) unpaid,`<br>`IFNULL(SUM(LEAST(ROUND(u*{rate}*d,2), u)),0) late_fee`<br>`FROM bill`，其中 `u = ROUND(GREATEST(IFNULL(total_amount,0)-IFNULL(paid_amount,0),0),2)`、`d = DATEDIFF(CURDATE(), DATE(IFNULL(generate_time, NOW())))`，`rate`（`lateFeeDailyRate` 配置）用 `apply("{0}", rate)` 参数绑定防注入；`totalDue = unpaid+late_fee` Java 算。分页明细查询不动 | 1 |

说明：
- MySQL 布尔求和 `SUM(status=2)` 与 `SUM(CASE WHEN ... THEN 1 ELSE 0 END)` 等价，实现时统一用显式 `CASE WHEN` 写法，便于阅读
- 表名以各实体 `@TableName` 为准；所有过滤条件（`ne("status",2)` 剔除异常读数等）对照原实现逐条保留，口径不变
- `SUM(...)/AVG(...)` 结果均为聚合单行或少量分组行，内存占用从 O(全表) 降为 O(分组数)

### 3.3 DTO 定义（`water-data-center/dto`，record）

```java
// 单行聚合计数+金额
public record CountAmountDTO(long count, BigDecimal amount) {}
// 分组计数（billStatus/meterInfo/inspection/status 分组通用；amount 可空）
public record GroupCountDTO(int status, long count, BigDecimal amount) {}
// 公司用水 TOP
public record CompanyUsageDTO(String companyCode, BigDecimal usage) {}
// 日趋势
public record DailyValueDTO(String date, BigDecimal value) {}
// 工单/告警时效
public record RepairTimelinessDTO(long dispatchedCount, BigDecimal avgDispatchHours,
        long finishedCount, BigDecimal avgFinishHours, BigDecimal within24Rate, long over48Unfinished) {}
public record AlarmTimelinessDTO(long handledCount, BigDecimal avgHandleHours,
        BigDecimal within24Rate, long over48Pending, List<GroupLevelDTO> byLevel) {}
public record GroupLevelDTO(int level, long count, BigDecimal avgHours) {}
// 催缴汇总
public record UrgeSummaryDTO(long count, BigDecimal totalUnpaid, BigDecimal totalLateFee) {}
```

DTO 是模块内部视图对象，字段名与现有前端返回 JSON 的 key 解耦（Controller 组装 Map 时保持原 key 不变）。

## 4. Kafka 死信队列设计

### 4.1 组件与配置（`water-data-center/kafka/config/KafkaConsumerConfig.java` 新增）

```java
@Configuration
public class KafkaConsumerConfig {

    @Bean
    public DeadLetterPublishingRecoverer deadLetterPublishingRecoverer(KafkaTemplate<String, String> template) {
        // 默认目标：<原topic>.DLT，保留原分区
        return new DeadLetterPublishingRecoverer(template);
    }

    @Bean
    public DefaultErrorHandler errorHandler(DeadLetterPublishingRecoverer recoverer) {
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, new FixedBackOff(2000L, 3L)); // 重试3次、间隔2s
        // 反序列化失败属不可恢复，不重试直接进 DLT
        handler.addNotRetryableExceptions(JsonProcessingException.class, IllegalArgumentException.class);
        return handler;
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, String> kafkaListenerContainerFactory(
            ConcurrentKafkaListenerContainerFactoryConfigurer configurer,
            ConsumerFactory<Object, Object> consumerFactory,
            DefaultErrorHandler errorHandler) {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, String>();
        configurer.configure(factory, consumerFactory);
        factory.setCommonErrorHandler(errorHandler);
        return factory;
    }
}
```

- 覆盖 Spring Boot 自动配置的同名 `kafkaListenerContainerFactory`，`@KafkaListener`（无 `containerFactory` 指定）自动生效
- 复用已有 `KafkaTemplate<String,String>`（String 序列化与原消息一致，DLT 消息可原样读回）
- `application.yml` 无需新增配置项

### 4.2 异常分类语义（关键）

`onMessage()` 重构后的异常路径：

| 异常场景 | 处理 | 理由 |
|---|---|---|
| payload 反序列化失败（`JsonProcessingException`） | 不重试，直接 DLT | 重试必然再失败 |
| `dataSyncService`/DB 异常、未知运行时异常 | 抛出 → 本地重试 3 次 → 仍失败进 DLT | 瞬时故障自动恢复 |
| `dispatch()` 内**单条业务失败**（Feign 业务拒绝、字段映射失败等） | **维持现状**：计数 + `DispatchStat.fail` → `markResult(FAILED)`，不抛出 | 整批重放会产生重复出账/重复开户，业务幂等粒度在单条而非整批；部分成功批次由人工处置 |
| `markResult()` 回写本身失败 | 抛出走重试 | 原来的 `trySaveFailed` 二次兜底删除，统一交给重试+DLT |

即：**抛出的是"系统级异常"，业务失败仍走 FAILED 标记**。这保留了现有业务语义，同时为基础设施故障加上了自动恢复与死信兜底。

### 4.3 DLT 消费与落库（`water-data-center/kafka/DeadLetterConsumer.java` 新增）

```java
@Slf4j
@Component
@RequiredArgsConstructor
public class DeadLetterConsumer {

    @KafkaListener(topics = {
            TOPIC_COMPANY_DATA + ".DLT", TOPIC_METER_READ + ".DLT", TOPIC_BILLING_RESULT + ".DLT",
            TOPIC_PAYMENT_RESULT + ".DLT", TOPIC_IC_CARD_RESULT + ".DLT"
    }, groupId = GROUP_DATA_CENTER + "-dlt")
    public void onDeadLetter(String payload,
                             @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
             @Header(name = "kafka_dlt-exception-message", required = false) String exMessage) {
        // 尽力解析 batchNo；解析得到则 upsert DataSyncRecord(status=DEAD_LETTER, failReason="DLT:"+摘要)
        // 解析失败（脏消息）仅 log.error 落 trace，不写表避免垃圾数据
    }
}
```

- `DeadLetterPublishingRecoverer` 自动带的 header（`kafka_dlt-exception-fqcn`、`kafka_dlt-exception-message`、`kafka_dlt-original-topic` 等）用于拼 `failReason`（截断 500，沿用现有约定）
- 独立 groupId（`water-data-center-group-dlt`），与主消费组互不干扰

### 4.4 枚举与常量

- `DataSyncStatusEnum`（water-common）新增：`DEAD_LETTER(4, "死信")`
- `KafkaTopicConstants` 新增 DLT topic 常量（`TOPIC_COMPANY_DATA_DLT = TOPIC_COMPANY_DATA + ".DLT"` 等 5 个），供 listener 引用，不硬编码字符串拼接

### 4.5 topic 创建

docker-compose 已开 `auto-create topics=true`，DLT topic 在首条死信发布时自动创建；预创建脚本（`_tools` 或 docs 中的 SQL/init 脚本如有 Kafka topic 初始化段）补充 5 个 DLT topic，分区数与原 topic 一致。

## 5. 错误处理

- 聚合 SQL 返回空结果集时（`selectMaps` 返回空 list 或 null 值），Java 侧统一 `getOrDefault/IFNULL` 补零，接口永不因空数据 NPE
- DTO 转换中对 `null` 聚合值一律按 `0/BigDecimal.ZERO` 处理（对应原 `filter(Objects::nonNull).reduce(ZERO)` 语义）
- DLT 落库失败只 `log.error`，不影响 DLT offset 提交（死信消息已在 topic 中持久化，可重放）

## 6. 测试策略（沿用各模块现有 Mockito 单测模式）

1. **聚合接口单测**（新增 `water-data-center` test 目录，参照 `water-service-billing/BillingServiceImplTest` 风格）：
   - mock mapper `selectMaps` 返回 → 验证 DTO 组装、缺失分组补零（7 天/12 月/4 状态）、比率精度
   - mock 返回空/null → 验证不抛 NPE、返回全零
   - `workorderReport()`：验证 CASE WHEN 分组映射与 summary 累加口径
2. **Kafka 错误处理单测**：
   - `CompanyDataConsumer`：DB 异常 → 验证异常抛出（不再吞）；单条业务失败 → 仍标记 FAILED 不抛
   - `DeadLetterConsumer`：可解析 payload → `DataSyncRecord` 写 `status=4`；脏 payload → 不写表
   - `KafkaConsumerConfig`：`errorHandler` 重试次数=3、`notRetryable` 包含反序列化异常
3. **回归**：`mvn -q test` 全模块绿

## 7. 验收标准

- 全库 grep 统计入口无 `selectList(null)` 全表拉取（`recentBills/recentPayments` 等 LIMIT 查询除外）
- Dashboard/报表各接口返回 JSON 与改造前字段、结构、样例值一致（前端零改动可验证）
- 模拟 DB 异常一次：消费重试 3 次后消息进入 `<topic>.DLT`，`DataSyncRecord` 出现 `status=4` 记录，`failReason` 带异常摘要
- 反序列化脏消息：不重试直接进 DLT
- 单条业务失败：批次仍标 FAILED（与现状一致），不进 DLT
