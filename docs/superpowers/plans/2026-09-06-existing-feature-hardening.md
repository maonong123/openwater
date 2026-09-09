# 已有功能打磨 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 按 A→B→C 把现有营收/接入链路打通：页面写操作可用、支付与账单同成败、接入状态可信、列表筛选与导出一致。

**Architecture:** `@InternalApi` 改为 secret 或 JWT 双鉴权；支付先调账单再改本地终态；Kafka 消费落 PROCESSING，分发后回写 SUCCESS/FAILED；对账按 billNo upsert。不新建微服务。

**Tech Stack:** Spring Boot 3.2 / Spring MVC Interceptor / RestTemplate / Kafka / MyBatis-Plus / Vue3 + Element Plus。仓库无测试骨架，规格不强制新建 JUnit；每步用编译或 `rg` 验收，阶段结束用手验。

**规格：** `docs/superpowers/specs/2026-09-06-existing-feature-hardening-design.md`

**提交：** 仅当用户明确要求 `git commit` 时才执行各任务的 Commit 步；默认跳过。

---

## File map

| 文件 | 职责 |
|------|------|
| `water-supply-platform/start-all.sh` | 启动 8087 用户服务 |
| `water-common/.../AuthInterceptor.java` | 双鉴权 + `message`/`msg` |
| `water-common/.../result/ResultJson.java` | 解析内部 HTTP 的 `Result` JSON |
| `water-service-payment/.../PaymentServiceImpl.java` | 先 settle/rollback 再改支付状态；create 幂等 |
| `water-data-center/.../DataSyncService.java` + Impl | PROCESSING + `markResult` |
| `water-data-center/.../DataAccessController.java` | `/save` 立即 SUCCESS；page 加筛选 |
| `water-data-center/.../CompanyDataConsumer.java` | 状态机 + 五类分发 |
| `water-data-center/.../CustomerServiceImpl.java` | upsert 合并 |
| `water-data-center/.../application.yml` | payment/iccard dispatch URL |
| `water-service-reconcile/.../ReconcileServiceImpl.java` | 按 billNo upsert |
| `water-service-billing/.../Billing*.java` | 导出带 status |
| `water-common/.../JwtUtil.java` + user `JwtConfig.java` | `water.jwt.secret` |
| `water-supply-platform/README.md` | 文档对齐 |
| `water-web/src/api/*.ts` + `types/index.ts` | ID 字符串 |
| `water-web/src/views/{billing,payment,reconcile,dataAccess,dashboard}` | 筛选/导出/去 console.error |

---

### Task 1: A1 启动脚本补用户服务

**Files:**
- Modify: `water-supply-platform/start-all.sh`

- [ ] **Step 1: 改启动列表**

把第 27–34 行换成：

```bash
# 依次启动: 网关、数据接入中心、6 个业务服务
start_jar "water-gateway"       "${ROOT_DIR}/water-gateway/target/water-gateway-1.0.0-SNAPSHOT.jar" 8080
start_jar "water-data-center"    "${ROOT_DIR}/water-data-center/target/water-data-center-1.0.0-SNAPSHOT.jar" 8081
start_jar "water-service-meter"  "${ROOT_DIR}/water-service-meter/target/water-service-meter-1.0.0-SNAPSHOT.jar" 8082
start_jar "water-service-reconcile" "${ROOT_DIR}/water-service-reconcile/target/water-service-reconcile-1.0.0-SNAPSHOT.jar" 8083
start_jar "water-service-payment" "${ROOT_DIR}/water-service-payment/target/water-service-payment-1.0.0-SNAPSHOT.jar" 8084
start_jar "water-service-iccard"  "${ROOT_DIR}/water-service-iccard/target/water-service-iccard-1.0.0-SNAPSHOT.jar" 8085
start_jar "water-service-billing" "${ROOT_DIR}/water-service-billing/target/water-service-billing-1.0.0-SNAPSHOT.jar" 8086
start_jar "water-service-user"    "${ROOT_DIR}/water-service-user/target/water-service-user-1.0.0-SNAPSHOT.jar" 8087
```

- [ ] **Step 2: 验收**

Run: `rg "water-service-user" water-supply-platform/start-all.sh`

Expected: 有 8087 那一行。

- [ ] **Step 3: Commit（仅用户要求时）**

```bash
git add water-supply-platform/start-all.sh
git commit -m "fix: start user service 8087 in start-all.sh"
```

---

### Task 2: A2 AuthInterceptor 双鉴权

**Files:**
- Modify: `water-supply-platform/water-common/src/main/java/com/water/supply/security/AuthInterceptor.java`

- [ ] **Step 1: 改类注释与 preHandle / writeUnauthorized**

类注释改为：

```java
/**
 * 统一鉴权拦截器：
 * <ul>
 *   <li>{@link InternalApi}：合法 {@code X-Internal-Secret} 或登录 JWT/Sa-Token 均可</li>
 *   <li>非 {@link InternalApi}：必须已登录</li>
 *   <li>健康检查、Swagger、登录注册等路径白名单放行</li>
 * </ul>
 */
```

把 `preHandle` 从 `boolean isInternal = ...` 起到方法结束换成：

```java
        boolean isInternal = handler instanceof HandlerMethod hm && hm.hasMethodAnnotation(InternalApi.class);

        if (isInternal) {
            String secret = request.getHeader("X-Internal-Secret");
            if (secret != null && constantTimeEquals(secret, internalSecret)) {
                return true;
            }
            if (authenticateUser(request, response, false)) {
                return true;
            }
            writeUnauthorized(response, 403, "内部接口需要有效的 X-Internal-Secret 或登录态");
            return false;
        }

        return authenticateUser(request, response, true);
```

在 `isWhitelist` 之前新增：

```java
    /**
     * @param writeOnFail true 时按原逻辑写 401；false 时失败不写 body（由调用方写 403）
     */
    private boolean authenticateUser(HttpServletRequest request, HttpServletResponse response, boolean writeOnFail)
            throws Exception {
        String auth = request.getHeader("Authorization");
        if (auth != null && !auth.isBlank()) {
            String jwt = auth.startsWith("Bearer ") ? auth.substring(7) : auth;
            try {
                Claims claims = jwtUtil.verify(jwt);
                String userId = claims.getSubject();
                if (userId != null && !StpUtil.isLogin()) {
                    StpUtil.login(Long.valueOf(userId));
                }
                return true;
            } catch (Exception e) {
                log.warn("[Auth] JWT 验证失败 uri={}, msg={}", request.getRequestURI(), e.getMessage());
                if (writeOnFail) {
                    writeUnauthorized(response, 401, "Token 无效或已过期");
                }
                return false;
            }
        }
        try {
            StpUtil.checkLogin();
            return true;
        } catch (Exception e) {
            log.warn("[Auth] 未登录访问 uri={}, msg={}", request.getRequestURI(), e.getMessage());
            if (writeOnFail) {
                writeUnauthorized(response, 401, "未登录或登录已过期");
            }
            return false;
        }
    }
```

`writeUnauthorized` 的 body 同时放两个字段：

```java
        body.put("code", code);
        body.put("message", msg);
        body.put("msg", msg);
        body.put("data", null);
```

- [ ] **Step 2: 编译 common**

Run: `mvn -q -pl water-common -am compile`

Working directory: `d:\shuiwu\water-supply-platform`

Expected: BUILD SUCCESS

- [ ] **Step 3: Commit（仅用户要求时）**

```bash
git add water-supply-platform/water-common/src/main/java/com/water/supply/security/AuthInterceptor.java
git commit -m "fix: allow JWT or internal secret on InternalApi"
```

---

### Task 3: A3 支付与账单同成败

**Files:**
- Create: `water-supply-platform/water-common/src/main/java/com/water/supply/result/ResultJson.java`
- Modify: `water-supply-platform/water-service-payment/src/main/java/com/water/supply/service/impl/PaymentServiceImpl.java`

- [ ] **Step 1: 新增 ResultJson**

```java
package com.water.supply.result;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 解析内部 HTTP 返回的 {@link Result} JSON（RestTemplate 拿到的是字符串）。
 */
public final class ResultJson {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ResultJson() {
    }

    public static boolean isSuccess(String body) {
        Integer code = readCode(body);
        return code != null && code == ResultCode.SUCCESS.getCode();
    }

    public static String message(String body) {
        if (body == null || body.isBlank()) {
            return "空响应";
        }
        try {
            JsonNode node = MAPPER.readTree(body);
            if (node.hasNonNull("message")) {
                return node.get("message").asText();
            }
            if (node.hasNonNull("msg")) {
                return node.get("msg").asText();
            }
        } catch (Exception ignored) {
        }
        return body.length() > 200 ? body.substring(0, 200) : body;
    }

    private static Integer readCode(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            JsonNode node = MAPPER.readTree(body);
            if (node.has("code") && node.get("code").canConvertToInt()) {
                return node.get("code").asInt();
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}
```

- [ ] **Step 2: 改 paySuccess / refund**

`PaymentServiceImpl` 增加 import：

```java
import com.water.supply.result.ResultJson;
import org.springframework.http.ResponseEntity;
```

整段替换 `paySuccess` 与 `refund`：

```java
    @Override
    @Transactional(rollbackFor = Exception.class)
    public PaymentOrder paySuccess(String paymentNo, String tradeNo) {
        PaymentOrder order = this.lambdaQuery().eq(PaymentOrder::getPaymentNo, paymentNo).one();
        if (order == null) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "支付单不存在：" + paymentNo);
        }
        if (order.getBillNo() != null && !order.getBillNo().isBlank()) {
            callBilling("/billing/settle?billNo=" + order.getBillNo()
                    + "&paidAmount=" + (order.getPayAmount() == null ? java.math.BigDecimal.ZERO : order.getPayAmount()),
                    "账单核销失败");
        }
        order.setPayStatus(2);
        order.setTradeNo(tradeNo);
        order.setPayTime(LocalDateTime.now());
        this.updateById(order);
        log.info("支付成功: paymentNo={}, tradeNo={}", paymentNo, tradeNo);
        return order;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PaymentOrder refund(String paymentNo, BigDecimal amount) {
        PaymentOrder order = this.lambdaQuery().eq(PaymentOrder::getPaymentNo, paymentNo).one();
        if (order == null) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "支付单不存在：" + paymentNo);
        }
        if (order.getPayStatus() != 2) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "仅已成功支付的单据可退款");
        }
        if (order.getBillNo() != null && !order.getBillNo().isBlank()) {
            callBilling("/billing/rollback?billNo=" + order.getBillNo(), "账单回滚失败");
        }
        order.setPayStatus(4);
        this.updateById(order);
        log.info("退款处理: paymentNo={}, amount={}", paymentNo, amount);
        return order;
    }

    private void callBilling(String path, String failPrefix) {
        try {
            ResponseEntity<String> resp = restTemplate.postForEntity(
                    billingServiceUrl + path, buildInternalEntity(null), String.class);
            String body = resp.getBody();
            if (!ResultJson.isSuccess(body)) {
                throw new BusinessException(ResultCode.PAYMENT_FAILED,
                        failPrefix + "：" + ResultJson.message(body));
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, failPrefix + "：" + e.getMessage());
        }
    }
```

- [ ] **Step 3: 编译 payment**

Run: `mvn -q -pl water-service-payment -am compile`

Working directory: `d:\shuiwu\water-supply-platform`

Expected: BUILD SUCCESS

- [ ] **Step 4: Commit（仅用户要求时）**

```bash
git add water-supply-platform/water-common/src/main/java/com/water/supply/result/ResultJson.java water-supply-platform/water-service-payment/src/main/java/com/water/supply/service/impl/PaymentServiceImpl.java
git commit -m "fix: settle or rollback bill before payment terminal status"
```

---

### Task 4: B1 接入批次状态机

**Files:**
- Modify: `water-supply-platform/water-data-center/src/main/java/com/water/supply/service/DataSyncService.java`
- Modify: `water-supply-platform/water-data-center/src/main/java/com/water/supply/service/impl/DataSyncServiceImpl.java`
- Modify: `water-supply-platform/water-data-center/src/main/java/com/water/supply/controller/DataAccessController.java`

- [ ] **Step 1: 接口增加 markResult**

在 `DataSyncService` 中 `saveSyncRecord` 后追加：

```java
    /**
     * 回写接入结果。只允许 PROCESSING(1)/FAILED(3) → SUCCESS(2)/FAILED(3)。
     */
    void markResult(Long id, int status, String failReason);

    /**
     * 按批次号查找（含逻辑删除过滤）。
     */
    DataSyncRecord findByBatchNo(String batchNo);
```

- [ ] **Step 2: 实现 save / mark / find**

`saveSyncRecord` 的 try 块改为只插入 PROCESSING，不要立刻 SUCCESS：

```java
        record.setStatus(DataSyncStatusEnum.PROCESSING.getCode());
        record.setFailReason(null);
        try {
            this.save(record);
        } catch (Exception e) {
            log.error("接入记录保存失败 batchNo={}", dto.getBatchNo(), e);
            throw new BusinessException(ResultCode.DATA_ACCESS_FAILED, "保存失败：" + e.getMessage());
        }
        log.info("接入记录已保存(处理中): batchNo={}, count={}", dto.getBatchNo(), record.getDataCount());
        return record;
```

在 `parseTime` 之前追加：

```java
    @Override
    public void markResult(Long id, int status, String failReason) {
        if (id == null) {
            return;
        }
        DataSyncRecord db = this.getById(id);
        if (db == null) {
            return;
        }
        Integer cur = db.getStatus();
        if (cur != null && cur == DataSyncStatusEnum.SUCCESS.getCode()) {
            return;
        }
        if (status != DataSyncStatusEnum.SUCCESS.getCode()
                && status != DataSyncStatusEnum.FAILED.getCode()) {
            throw new BusinessException(ResultCode.DATA_ACCESS_FAILED, "非法终态：" + status);
        }
        String reason = failReason;
        if (reason != null && reason.length() > 500) {
            reason = reason.substring(0, 500);
        }
        this.lambdaUpdate()
                .eq(DataSyncRecord::getId, id)
                .set(DataSyncRecord::getStatus, status)
                .set(DataSyncRecord::getFailReason, reason)
                .set(DataSyncRecord::getSyncEndTime, LocalDateTime.now())
                .update();
    }

    @Override
    public DataSyncRecord findByBatchNo(String batchNo) {
        if (!StringUtils.hasText(batchNo)) {
            return null;
        }
        return this.lambdaQuery().eq(DataSyncRecord::getBatchNo, batchNo).one();
    }
```

- [ ] **Step 3: /save 立即标成功；page 增加筛选**

`DataAccessController.save`：

```java
    public Result<Long> save(@RequestBody CompanyDataDTO dto) {
        DataSyncRecord record = dataSyncService.saveSyncRecord(dto);
        dataSyncService.markResult(record.getId(), 2, null);
        return Result.success(record.getId());
    }
```

`page` 方法签名与查询改为：

```java
    public Result<Page<DataSyncRecord>> page(@RequestParam(defaultValue = "1") long current,
                                             @RequestParam(defaultValue = "10") long size,
                                             @RequestParam(required = false) String companyCode,
                                             @RequestParam(required = false) Integer status,
                                             @RequestParam(required = false) String dataType) {
        return Result.success(dataSyncService.lambdaQuery()
                .eq(companyCode != null && !companyCode.isBlank(),
                        DataSyncRecord::getCompanyCode, companyCode)
                .eq(status != null, DataSyncRecord::getStatus, status)
                .eq(dataType != null && !dataType.isBlank(),
                        DataSyncRecord::getDataType, dataType)
                .orderByDesc(DataSyncRecord::getCreateTime)
                .page(new Page<>(current, size)));
    }
```

- [ ] **Step 4: 编译 data-center**

Run: `mvn -q -pl water-data-center -am compile`

Working directory: `d:\shuiwu\water-supply-platform`

Expected: BUILD SUCCESS（此时 Consumer 尚未改，仍会把记录留在 PROCESSING，下一任务修）

- [ ] **Step 5: Commit（仅用户要求时）**

```bash
git add water-supply-platform/water-data-center/src/main/java/com/water/supply/service/DataSyncService.java water-supply-platform/water-data-center/src/main/java/com/water/supply/service/impl/DataSyncServiceImpl.java water-supply-platform/water-data-center/src/main/java/com/water/supply/controller/DataAccessController.java
git commit -m "fix: data sync stays processing until markResult"
```

---

### Task 5: B2 createPayment 幂等

**Files:**
- Modify: `water-supply-platform/water-service-payment/src/main/java/com/water/supply/service/impl/PaymentServiceImpl.java`

- [ ] **Step 1: 改 createPayment**

增加 import：`org.springframework.util.StringUtils`

替换 `createPayment`：

```java
    @Override
    @Transactional(rollbackFor = Exception.class)
    public PaymentOrder createPayment(PaymentOrder order) {
        if (order.getPayAmount() == null || order.getPayAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ResultCode.PAYMENT_FAILED, "支付金额必须大于0");
        }
        if (StringUtils.hasText(order.getPaymentNo())) {
            PaymentOrder existed = this.lambdaQuery()
                    .eq(PaymentOrder::getPaymentNo, order.getPaymentNo())
                    .one();
            if (existed != null) {
                return existed;
            }
        } else {
            order.setPaymentNo(nextPaymentNo());
        }
        order.setPayStatus(0);
        this.save(order);
        return order;
    }
```

- [ ] **Step 2: 编译**

Run: `mvn -q -pl water-service-payment -am compile`

Working directory: `d:\shuiwu\water-supply-platform`

Expected: BUILD SUCCESS

- [ ] **Step 3: Commit（仅用户要求时）**

```bash
git add water-supply-platform/water-service-payment/src/main/java/com/water/supply/service/impl/PaymentServiceImpl.java
git commit -m "fix: keep provided paymentNo and skip duplicate create"
```

---

### Task 6: B2 消费者分发补齐与回写

**Files:**
- Modify: `water-supply-platform/water-data-center/src/main/java/com/water/supply/kafka/CompanyDataConsumer.java`
- Modify: `water-supply-platform/water-data-center/src/main/resources/application.yml`

- [ ] **Step 1: yml 增加 dispatch**

在 `logging:` 之前追加：

```yaml
water:
  internal:
    secret: ${WATER_INTERNAL_SECRET:water-internal-secret-2026}
  dispatch:
    meter-url: ${WATER_DISPATCH_METER:http://127.0.0.1:8082}
    billing-url: ${WATER_DISPATCH_BILLING:http://127.0.0.1:8086}
    payment-url: ${WATER_DISPATCH_PAYMENT:http://127.0.0.1:8084}
    iccard-url: ${WATER_DISPATCH_ICCARD:http://127.0.0.1:8085}
```

- [ ] **Step 2: 重写 Consumer**

用下面整文件覆盖 `CompanyDataConsumer.java`：

```java
package com.water.supply.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.water.supply.constant.KafkaTopicConstants;
import com.water.supply.dto.CompanyDataDTO;
import com.water.supply.entity.Bill;
import com.water.supply.entity.DataSyncRecord;
import com.water.supply.entity.IcCard;
import com.water.supply.entity.MeterReadRecord;
import com.water.supply.entity.PaymentOrder;
import com.water.supply.entity.WaterCompany;
import com.water.supply.enums.DataSyncStatusEnum;
import com.water.supply.exception.BusinessException;
import com.water.supply.result.ResultJson;
import com.water.supply.service.CustomerService;
import com.water.supply.service.DataSyncService;
import com.water.supply.service.WaterCompanyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class CompanyDataConsumer {

    private final ObjectMapper objectMapper;
    private final DataSyncService dataSyncService;
    private final CustomerService customerService;
    private final WaterCompanyService waterCompanyService;
    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${water.dispatch.meter-url:http://127.0.0.1:8082}")
    private String meterServiceUrl;
    @Value("${water.dispatch.billing-url:http://127.0.0.1:8086}")
    private String billingServiceUrl;
    @Value("${water.dispatch.payment-url:http://127.0.0.1:8084}")
    private String paymentServiceUrl;
    @Value("${water.dispatch.iccard-url:http://127.0.0.1:8085}")
    private String iccardServiceUrl;
    @Value("${water.internal.secret:water-internal-secret-2026}")
    private String internalSecret;

    @KafkaListener(topics = {
            KafkaTopicConstants.TOPIC_COMPANY_DATA,
            KafkaTopicConstants.TOPIC_METER_READ,
            KafkaTopicConstants.TOPIC_BILLING_RESULT,
            KafkaTopicConstants.TOPIC_PAYMENT_RESULT,
            KafkaTopicConstants.TOPIC_IC_CARD_RESULT
    }, groupId = KafkaTopicConstants.GROUP_DATA_CENTER)
    public void onMessage(String payload) {
        log.info("收到数据接入消息: {}", payload);
        DataSyncRecord record = null;
        try {
            CompanyDataDTO dto = objectMapper.readValue(payload, CompanyDataDTO.class);
            record = dataSyncService.findByBatchNo(dto.getBatchNo());
            if (record != null && Integer.valueOf(DataSyncStatusEnum.SUCCESS.getCode()).equals(record.getStatus())) {
                log.info("批次已成功，跳过重投: batchNo={}", dto.getBatchNo());
                return;
            }
            if (record == null) {
                record = dataSyncService.saveSyncRecord(dto);
            }
            DispatchStat stat = dispatch(dto);
            dataSyncService.markResult(record.getId(), stat.status, stat.failReason);
        } catch (Exception e) {
            log.error("消费/分发失败", e);
            String reason = shorten(e);
            if (record != null) {
                dataSyncService.markResult(record.getId(), DataSyncStatusEnum.FAILED.getCode(), reason);
            } else {
                trySaveFailed(payload, reason);
            }
        }
    }

    private void trySaveFailed(String payload, String reason) {
        try {
            CompanyDataDTO dto = objectMapper.readValue(payload, CompanyDataDTO.class);
            if (dto.getBatchNo() == null) {
                return;
            }
            DataSyncRecord existed = dataSyncService.findByBatchNo(dto.getBatchNo());
            if (existed == null) {
                existed = dataSyncService.saveSyncRecord(dto);
            }
            dataSyncService.markResult(existed.getId(), DataSyncStatusEnum.FAILED.getCode(), reason);
        } catch (Exception ignored) {
            log.error("回写失败批次失败", ignored);
        }
    }

    private DispatchStat dispatch(CompanyDataDTO dto) {
        List<String> dataList = dto.getDataList();
        if (dataList == null || dataList.isEmpty()) {
            return DispatchStat.fail("dataList 为空");
        }
        int ok = 0;
        int fail = 0;
        String firstFail = null;
        String type = dto.getDataType() == null ? "" : dto.getDataType();
        for (String item : dataList) {
            try {
                switch (type) {
                    case "meter" -> {
                        MeterReadRecord rec = objectMapper.readValue(item, MeterReadRecord.class);
                        customerService.upsertFromData(rec.getCustomerNo(), rec.getCustomerName(), rec.getCompanyCode());
                        postJson(meterServiceUrl + "/meter/submit", rec);
                        ok++;
                    }
                    case "bill" -> {
                        Bill bill = objectMapper.readValue(item, Bill.class);
                        customerService.upsertFromData(bill.getCustomerNo(), bill.getCustomerName(), bill.getCompanyCode());
                        postJson(billingServiceUrl + "/billing/generate", bill);
                        ok++;
                    }
                    case "payment" -> {
                        PaymentOrder order = objectMapper.readValue(item, PaymentOrder.class);
                        postJson(paymentServiceUrl + "/payment/create", order);
                        ok++;
                    }
                    case "iccard" -> {
                        IcCard card = objectMapper.readValue(item, IcCard.class);
                        postJsonIdempotent(iccardServiceUrl + "/iccard/open", card, "已存在");
                        ok++;
                    }
                    case "company" -> {
                        WaterCompany company = objectMapper.readValue(item, WaterCompany.class);
                        try {
                            waterCompanyService.registerCompany(company);
                        } catch (BusinessException e) {
                            if (e.getMessage() == null || !e.getMessage().contains("已存在")) {
                                throw e;
                            }
                        }
                        ok++;
                    }
                    default -> throw new IllegalArgumentException("未知 dataType：" + type);
                }
            } catch (Exception e) {
                fail++;
                if (firstFail == null) {
                    firstFail = shorten(e);
                }
                log.error("分发单条数据失败: batchNo={}, data={}", dto.getBatchNo(),
                        item.length() > 100 ? item.substring(0, 100) + "..." : item, e);
            }
        }
        log.info("数据分发完成: batchNo={}, type={}, 成功={}, 失败={}",
                dto.getBatchNo(), dto.getDataType(), ok, fail);
        if (fail == 0) {
            return DispatchStat.ok();
        }
        String reason = "成功" + ok + "/失败" + fail + "：" + firstFail;
        return DispatchStat.fail(reason);
    }

    private void postJson(String url, Object body) {
        ResponseEntity<String> resp = restTemplate.postForEntity(url, buildInternalEntity(body), String.class);
        if (!ResultJson.isSuccess(resp.getBody())) {
            throw new IllegalStateException(ResultJson.message(resp.getBody()));
        }
    }

    private void postJsonIdempotent(String url, Object body, String existsHint) {
        try {
            postJson(url, body);
        } catch (Exception e) {
            String msg = e.getMessage() == null ? "" : e.getMessage();
            if (!msg.contains(existsHint)) {
                throw e;
            }
        }
    }

    private <T> HttpEntity<T> buildInternalEntity(T body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Internal-Secret", internalSecret);
        return new HttpEntity<>(body, headers);
    }

    private static String shorten(Exception e) {
        String name = e.getClass().getSimpleName();
        String msg = e.getMessage() == null ? "" : e.getMessage();
        String text = name + ":" + msg;
        return text.length() > 500 ? text.substring(0, 500) : text;
    }

    private static final class DispatchStat {
        private final int status;
        private final String failReason;

        private DispatchStat(int status, String failReason) {
            this.status = status;
            this.failReason = failReason;
        }

        static DispatchStat ok() {
            return new DispatchStat(DataSyncStatusEnum.SUCCESS.getCode(), null);
        }

        static DispatchStat fail(String reason) {
            return new DispatchStat(DataSyncStatusEnum.FAILED.getCode(), reason);
        }
    }
}
```

注意：`IcCard` / `PaymentOrder` 使用 `water-common` 包 `com.water.supply.entity`（data-center 已依赖 common）。若 IDE 报重复类，保持 common 包，不要引入 payment/iccard 模块实体。

- [ ] **Step 3: 编译**

Run: `mvn -q -pl water-data-center -am compile`

Working directory: `d:\shuiwu\water-supply-platform`

Expected: BUILD SUCCESS

- [ ] **Step 4: Commit（仅用户要求时）**

```bash
git add water-supply-platform/water-data-center/src/main/java/com/water/supply/kafka/CompanyDataConsumer.java water-supply-platform/water-data-center/src/main/resources/application.yml
git commit -m "feat: dispatch payment iccard company and write sync result"
```

---

### Task 7: B3 客户 upsert 合并

**Files:**
- Modify: `water-supply-platform/water-data-center/src/main/java/com/water/supply/service/impl/CustomerServiceImpl.java`

- [ ] **Step 1: 替换 upsertFromData**

```java
    @Override
    public void upsertFromData(String customerNo, String customerName, String companyCode) {
        if (!StringUtils.hasText(customerNo)) {
            return;
        }
        Customer existed = this.lambdaQuery().eq(Customer::getCustomerNo, customerNo).one();
        if (existed != null) {
            boolean changed = false;
            if (StringUtils.hasText(customerName) && !customerName.equals(existed.getCustomerName())) {
                existed.setCustomerName(customerName);
                changed = true;
            }
            if (StringUtils.hasText(companyCode) && !companyCode.equals(existed.getCompanyCode())) {
                existed.setCompanyCode(companyCode);
                changed = true;
            }
            if (changed) {
                this.updateById(existed);
                log.info("数据接入更新档案: customerNo={}, name={}, company={}",
                        customerNo, existed.getCustomerName(), existed.getCompanyCode());
            }
            return;
        }
        Customer customer = new Customer();
        customer.setCustomerNo(customerNo);
        customer.setCustomerName(StringUtils.hasText(customerName) ? customerName : customerNo);
        customer.setCompanyCode(companyCode);
        customer.setCustomerType(1);
        customer.setWaterUseType(1);
        customer.setStatus(Customer.STATUS_NORMAL);
        customer.setDeleted(0);
        this.save(customer);
        log.info("数据接入自动建档: customerNo={}, name={}", customerNo, customer.getCustomerName());
    }
```

- [ ] **Step 2: 编译**

Run: `mvn -q -pl water-data-center -am compile`

Working directory: `d:\shuiwu\water-supply-platform`

Expected: BUILD SUCCESS

- [ ] **Step 3: Commit（仅用户要求时）**

```bash
git add water-supply-platform/water-data-center/src/main/java/com/water/supply/service/impl/CustomerServiceImpl.java
git commit -m "fix: merge customer name and company on upsert"
```

---

### Task 8: B4 对账按 billNo upsert

**Files:**
- Modify: `water-supply-platform/water-service-reconcile/src/main/java/com/water/supply/service/impl/ReconcileServiceImpl.java`

- [ ] **Step 1: 改 reconcileBatch 为 upsert**

替换整个 `reconcileBatch` 方法体（`autoReconcile` 保持「跳过未支付 + 跳过已一致」逻辑，构造待处理列表不变）：

```java
    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<ReconcileRecord> reconcileBatch(List<ReconcileRecord> records) {
        if (records == null || records.isEmpty()) {
            records = autoReconcile();
        }
        String batchNo = nextBatchNo();
        List<ReconcileRecord> saved = new java.util.ArrayList<>();
        for (ReconcileRecord record : records) {
            BigDecimal bill = record.getBillAmount() == null ? BigDecimal.ZERO : record.getBillAmount();
            BigDecimal paid = record.getPaidAmount() == null ? BigDecimal.ZERO : record.getPaidAmount();
            BigDecimal diff = paid.subtract(bill);
            record.setDiffAmount(diff);
            record.setStatus(diff.compareTo(BigDecimal.ZERO) == 0 ? 1 : 2);
            record.setReconcileTime(LocalDateTime.now());
            record.setBatchNo(batchNo);

            ReconcileRecord existed = null;
            if (record.getBillNo() != null && !record.getBillNo().isBlank()) {
                existed = this.lambdaQuery()
                        .eq(ReconcileRecord::getBillNo, record.getBillNo())
                        .orderByDesc(ReconcileRecord::getId)
                        .last("LIMIT 1")
                        .one();
            }
            if (existed != null) {
                existed.setPaymentNo(record.getPaymentNo());
                existed.setCustomerNo(record.getCustomerNo());
                existed.setCompanyCode(record.getCompanyCode());
                existed.setBillAmount(record.getBillAmount());
                existed.setPaidAmount(record.getPaidAmount());
                existed.setDiffAmount(record.getDiffAmount());
                existed.setStatus(record.getStatus());
                existed.setReconcileTime(record.getReconcileTime());
                existed.setBatchNo(record.getBatchNo());
                this.updateById(existed);
                saved.add(existed);
            } else {
                this.save(record);
                saved.add(record);
            }
        }
        log.info("对账完成，批次号 {}，共 {} 条", batchNo, saved.size());
        return saved;
    }
```

`autoReconcile` 里「跳过已对平」保持：`status==1` 的 billNo 不进入列表。`status==2` 的会进入列表，随后被 upsert 更新。

- [ ] **Step 2: 编译**

Run: `mvn -q -pl water-service-reconcile -am compile`

Working directory: `d:\shuiwu\water-supply-platform`

Expected: BUILD SUCCESS

- [ ] **Step 3: Commit（仅用户要求时）**

```bash
git add water-supply-platform/water-service-reconcile/src/main/java/com/water/supply/service/impl/ReconcileServiceImpl.java
git commit -m "fix: upsert reconcile rows by billNo"
```

---

### Task 9: C1 前端雪花 ID 用字符串

**Files:**
- Modify: `water-web/src/types/index.ts`
- Modify: `water-web/src/api/customer.ts`
- Modify: `water-web/src/api/alarm.ts`
- Modify: `water-web/src/api/meter.ts`
- Modify: `water-web/src/api/company.ts`

- [ ] **Step 1: types 实体 id**

把 `WaterCompany` / `DataSyncRecord` / `MeterReadRecord` / `Bill` / `PaymentOrder` / `IcCard` / `IcCardTrans` / `ReconcileRecord` 的 `id?: number` 全部改为 `id?: string`。

- [ ] **Step 2: customer.ts**

```ts
export interface Customer {
  id?: string
  customerNo: string
  customerName: string
  phone?: string
  address?: string
  customerType: number
  waterUseType: number
  companyCode?: string
  status: number
  remark?: string
  createTime?: string
}

export function updateCustomerStatus(id: string | number, status: number) {
  return request({
    url: `/customer/customer/status/${String(id)}/${status}`,
    method: 'post'
  })
}

export function deleteCustomer(id: string | number) {
  return request({
    url: `/customer/customer/delete/${String(id)}`,
    method: 'post'
  })
}

export function customerProfile(id: string | number) {
  return request({
    url: `/customer/customer/profile/${String(id)}`,
    method: 'get'
  })
}
```

其余函数保持。

- [ ] **Step 3: alarm / meter / company**

`alarm.ts`：

```ts
export interface Alarm {
  id: string
  alarmType: string
  level: number
  title: string
  content: string
  bizNo: string
  companyCode?: string
  status: number
  handler?: string
  handlerRole?: string
  handleRemark?: string
  handleTime?: string
  createTime?: string
}

export function handleAlarm(id: string | number, remark: string) {
  return request({
    url: `/alarm/alarm/handle/${String(id)}`,
    method: 'post',
    params: { remark }
  })
}
```

`meter.ts`：

```ts
export function markNormal(id: string | number) {
  return request({ url: `/meter/meter/mark-normal/${String(id)}`, method: 'post' })
}
```

`company.ts`：

```ts
export function deleteCompany(id: string | number) {
  return request<boolean>({
    url: `/data-center/company/delete/${String(id)}`,
    method: 'post'
  })
}

export function updateCompanyStatus(id: string | number, status: number) {
  return request<boolean>({
    url: `/data-center/company/status/${String(id)}/${status}`,
    method: 'post'
  })
}
```

- [ ] **Step 4: 验收**

Run: `rg "id: number|id\\?: number" water-web/src/api/customer.ts water-web/src/api/alarm.ts water-web/src/api/meter.ts water-web/src/api/company.ts water-web/src/types/index.ts`

Expected: 这五个文件不再出现 `id: number` / `id?: number`（customer apply 的 `id?: number | string` 可保留）。

- [ ] **Step 5: Commit（仅用户要求时）**

```bash
git add water-web/src/types/index.ts water-web/src/api/customer.ts water-web/src/api/alarm.ts water-web/src/api/meter.ts water-web/src/api/company.ts
git commit -m "fix: treat snowflake ids as strings in frontend"
```

---

### Task 10: C2 筛选与导出对齐

**Files:**
- Modify: `water-supply-platform/water-service-billing/src/main/java/com/water/supply/service/BillingService.java`
- Modify: `water-supply-platform/water-service-billing/src/main/java/com/water/supply/service/impl/BillingServiceImpl.java`
- Modify: `water-supply-platform/water-service-billing/src/main/java/com/water/supply/controller/BillingController.java`
- Modify: `water-web/src/api/billing.ts`
- Modify: `water-web/src/views/billing/index.vue`
- Modify: `water-web/src/views/payment/index.vue`
- Modify: `water-web/src/views/reconcile/index.vue`
- Modify: `water-web/src/views/dataAccess/index.vue`

- [ ] **Step 1: 账单导出带 status**

`BillingService`：

```java
    List<BillExcelVO> listForExport(Integer status);
```

`BillingServiceImpl.listForExport` 改为：

```java
    @Override
    public List<BillExcelVO> listForExport(Integer status) {
        List<Bill> list = this.lambdaQuery()
                .eq(status != null, Bill::getStatus, status)
                .orderByDesc(Bill::getGenerateTime)
                .list();
```

后面 VO 转换循环不变。

`BillingController.export`：

```java
    public void export(HttpServletResponse response,
                       @RequestParam(name = "status", required = false) Integer status) throws Exception {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        String fileName = URLEncoder.encode("bills", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");
        List<BillExcelVO> data = billingService.listForExport(status);
        EasyExcel.write(response.getOutputStream(), BillExcelVO.class).sheet("账单列表").doWrite(data);
    }
```

- [ ] **Step 2: 前端账单导出传 status**

`billing.ts` 的 `exportBillingExcel` 改为：

```ts
export async function exportBillingExcel(status?: number) {
  const token = getToken()
  const user = getUser()
  const resp = await axios.get('/api/billing/billing/export', {
    responseType: 'blob',
    params: status !== undefined && status !== null ? { status } : {},
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(user?.userId ? { 'X-User-Id': String(user.userId) } : {}),
      ...(user?.username ? { 'X-User-Name': user.username } : {})
    },
    timeout: 60000
  })
```

后面下载逻辑不变。

`billing/index.vue` 的 `handleExport`：

```ts
    await exportBillingExcel(query.status)
```

- [ ] **Step 3: 支付页状态下拉**

`payment/index.vue` 顶栏改成与账单类似的 actions：

```html
      <div class="card-header">
        <span>支付管理</span>
        <div class="actions">
          <el-select v-model="query.payStatus" placeholder="全部状态" clearable style="width: 130px" @change="onSearch">
            <el-option label="已创建" :value="0" />
            <el-option label="支付中" :value="1" />
            <el-option label="成功" :value="2" />
            <el-option label="失败" :value="3" />
            <el-option label="已退款" :value="4" />
          </el-select>
          <el-button type="primary" @click="openDialog">创建支付</el-button>
        </div>
      </div>
```

script：

```ts
const query = reactive({ current: 1, size: 10, payStatus: undefined as number | undefined })
function onSearch() {
  query.current = 1
  loadData()
}
```

`loadData` 继续把整个 `query` 传给 `pagePayment`（后端已接收 `payStatus`）。

scoped 增加：

```css
.actions { display: flex; align-items: center; gap: 8px; }
```

- [ ] **Step 4: 对账页结果下拉**

`reconcile/index.vue` 顶栏：

```html
      <div class="card-header">
        <span>对账管理</span>
        <div class="actions">
          <el-select v-model="query.status" placeholder="全部结果" clearable style="width: 130px" @change="onSearch">
            <el-option label="一致" :value="1" />
            <el-option label="不一致" :value="2" />
          </el-select>
          <el-button type="primary" @click="handleRunReconcile">执行对账</el-button>
        </div>
      </div>
```

```ts
const query = reactive({ current: 1, size: 10, status: undefined as number | undefined })
function onSearch() {
  query.current = 1
  loadData()
}
```

`loadData` 已传 `query` 给 `pageReconcile`，后端已有 `status`。

- [ ] **Step 5: 接入页筛选**

`dataAccess/index.vue` 列表卡 header：

```html
        <div class="card-header">
          <span>数据接入（二级/三级供水公司 → 总公司）</span>
          <div class="actions">
            <el-input v-model="query.companyCode" placeholder="公司编码" clearable style="width: 130px" @keyup.enter="onSearch" />
            <el-select v-model="query.dataType" placeholder="数据类型" clearable style="width: 120px" @change="onSearch">
              <el-option label="抄表" value="meter" />
              <el-option label="账单" value="bill" />
              <el-option label="支付" value="payment" />
              <el-option label="IC卡" value="iccard" />
              <el-option label="公司档案" value="company" />
            </el-select>
            <el-select v-model="query.status" placeholder="状态" clearable style="width: 110px" @change="onSearch">
              <el-option label="待处理" :value="0" />
              <el-option label="处理中" :value="1" />
              <el-option label="成功" :value="2" />
              <el-option label="失败" :value="3" />
            </el-select>
            <el-button type="primary" @click="openDialog">上报数据</el-button>
          </div>
        </div>
```

```ts
const query = reactive({
  current: 1,
  size: 10,
  companyCode: '',
  dataType: undefined as string | undefined,
  status: undefined as number | undefined
})
function onSearch() {
  query.current = 1
  loadData()
}
```

`loadData` 传参时去掉空公司编码：

```ts
    const params: any = { current: query.current, size: query.size }
    if (query.companyCode) params.companyCode = query.companyCode
    if (query.dataType) params.dataType = query.dataType
    if (query.status !== undefined) params.status = query.status
    const res = await pageSyncRecord(params)
```

- [ ] **Step 6: 编译账单服务**

Run: `mvn -q -pl water-service-billing -am compile`

Working directory: `d:\shuiwu\water-supply-platform`

Expected: BUILD SUCCESS

- [ ] **Step 7: Commit（仅用户要求时）**

```bash
git add water-supply-platform/water-service-billing water-web/src/api/billing.ts water-web/src/views/billing/index.vue water-web/src/views/payment/index.vue water-web/src/views/reconcile/index.vue water-web/src/views/dataAccess/index.vue
git commit -m "fix: align list filters with billing export"
```

---

### Task 11: C3 JWT 可配置 + README

**Files:**
- Modify: `water-supply-platform/water-common/src/main/java/com/water/supply/security/JwtUtil.java`
- Modify: `water-supply-platform/water-service-user/src/main/java/com/water/supply/config/JwtConfig.java`
- Modify: `water-supply-platform/water-service-user/src/main/resources/application.yml`
- Modify: `water-supply-platform/README.md`

- [ ] **Step 1: JwtUtil 注入密钥**

```java
package com.water.supply.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Component
public class JwtUtil {

    @Value("${water.jwt.secret:water-platform-secret-key-must-be-at-least-256-bits-long}")
    private String secret;

    private static final long EXPIRATION = 30L * 24 * 60 * 60 * 1000;

    private SecretKey getKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String sign(Long userId, String username) {
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("username", username)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + EXPIRATION))
                .signWith(getKey())
                .compact();
    }

    public Claims verify(String token) {
        return Jwts.parser().verifyWith(getKey()).build().parseSignedClaims(token).getPayload();
    }
}
```

- [ ] **Step 2: JwtConfig 同样注入**

```java
package com.water.supply.config;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Component
public class JwtConfig {
    @Value("${water.jwt.secret:water-platform-secret-key-must-be-at-least-256-bits-long}")
    private String secret;
    private static final long EXPIRATION = 30L * 24 * 60 * 60 * 1000;

    private SecretKey getKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String sign(Long userId, String username) {
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("username", username)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + EXPIRATION))
                .signWith(getKey())
                .compact();
    }

    public Claims verify(String token) {
        return Jwts.parser().verifyWith(getKey()).build().parseSignedClaims(token).getPayload();
    }
}
```

`water-service-user/src/main/resources/application.yml` 在文件末尾追加：

```yaml
water:
  jwt:
    secret: ${WATER_JWT_SECRET:water-platform-secret-key-must-be-at-least-256-bits-long}
  internal:
    secret: ${WATER_INTERNAL_SECRET:water-internal-secret-2026}
```

保留原 `jwt.secret` 键不删，避免其它地方误读；签发/验签只认 `water.jwt.secret`。

- [ ] **Step 3: README §8.8.1 / §8.8.3**

把 8.8.1 表格 L1 行和 8.8.3 改成：

```markdown
| L1 Gateway | `InternalAuthGatewayFilter` | 透传 `Authorization` / `X-Internal-Secret`，**不校验 JWT** | 所有外部请求 |
| L2 业务拦截器 | `AuthInterceptor` | JWT（HS256）或 Sa-Token；`@InternalApi` = 合法 secret **或** 登录态 | 所有业务服务 |
| L3 内部互调 | `RestTemplate` + `X-Internal-Secret` | 内部服务间 secret | 跨服务写接口 |
```

```markdown
#### 8.8.3 内部接口鉴权

`@InternalApi`：请求带合法 `X-Internal-Secret`（`water.internal.secret`，默认 `water-internal-secret-2026`）则放行；否则走与普通接口相同的 JWT/登录校验。前端管理端只带 Bearer，不下发 secret。
```

在「二、模块结构」或启动说明中确认 user 服务 8087 已列出（若 `start-all.sh` 段落仍写 7 个 JAR，改为含 user 的 8 个）。

不要新增网关 JWT 过滤器，不要改 Nacos/Feign。

- [ ] **Step 4: 编译 user + common**

Run: `mvn -q -pl water-service-user,water-common -am compile`

Working directory: `d:\shuiwu\water-supply-platform`

Expected: BUILD SUCCESS

- [ ] **Step 5: Commit（仅用户要求时）**

```bash
git add water-supply-platform/water-common/src/main/java/com/water/supply/security/JwtUtil.java water-supply-platform/water-service-user/src/main/java/com/water/supply/config/JwtConfig.java water-supply-platform/water-service-user/src/main/resources/application.yml water-supply-platform/README.md
git commit -m "fix: load JWT secret from config and correct auth docs"
```

---

### Task 12: C4 去掉看板重复 console.error

**Files:**
- Modify: `water-web/src/views/dashboard/index.vue`

- [ ] **Step 1: 六处 catch 改为空或只注释**

把这六处：

```ts
  } catch (e) {
    console.error('加载统计失败', e)
  }
```

（以及趋势/账单状态/公司用水/最近账单/产销差）全部改成：

```ts
  } catch {
    // request.ts 拦截器已 ElMessage.error，避免二次 toast
  }
```

C5 不改 `/payment/success`、`/refund`。

- [ ] **Step 2: 验收**

Run: `rg "console.error" water-web/src/views/dashboard/index.vue`

Expected: 无匹配。

- [ ] **Step 3: Commit（仅用户要求时）**

```bash
git add water-web/src/views/dashboard/index.vue
git commit -m "fix: drop dashboard console.error after interceptor toast"
```

---

## 阶段手验（实施完成后）

**A**

1. `start-all.sh` 含 8087；登录 `admin/admin123`
2. 抄表提交、生成账单、执行对账成功（不再 403）
3. 创建支付 → 支付成功 → 对应账单已缴
4. 停 billing（8086）再点支付成功 → 报错且支付单仍为已创建

**B**

5. 接入页上报 payment / iccard / company 合法 JSON → 业务页能查到，记录 SUCCESS
6. 停 meter 后上报 meter → FAILED，质量 TOP5 有原因
7. 同一客户号改名再上报 → 档案名称变
8. 不一致账单连点两次对账 → 该 billNo 仍一行

**C**

9. 账单筛未缴再导出，仅未缴
10. 支付/对账/接入可按状态（接入还可按 dataType）过滤
11. 客户启停/删除/360、报警处置用列表返回的 id 成功
12. README 写明网关不验 JWT、HS256、双鉴权

---

## Self-review vs spec

| 规格项 | 任务 |
|--------|------|
| A1 start-all 8087 | Task 1 |
| A2 双鉴权 + message/msg | Task 2 |
| A3 先 settle/rollback | Task 3 |
| B1 PROCESSING + markResult + /save SUCCESS + 重投跳过 | Task 4 + Task 6 |
| B2 五类分发 + Result.code + 幂等 | Task 5 + Task 6 |
| B3 客户合并 | Task 7 |
| B4 对账 upsert | Task 8 |
| C1 ID 字符串 | Task 9 |
| C2 筛选导出 | Task 10 |
| C3 JWT 配置 + README | Task 11 |
| C4 看板不二次 toast | Task 12 |
| C5 支付回调不加角色 | 明确不改 |
| 不做 MQTT/GIS/网关 JWT/Nacos | 无对应任务 |
