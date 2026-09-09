package com.water.supply.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.water.supply.adapter.AdapterRegistry;
import com.water.supply.adapter.FieldMappingApplier;
import com.water.supply.adapter.StandardRecord;
import com.water.supply.constant.KafkaTopicConstants;
import com.water.supply.dto.CompanyDataDTO;
import com.water.supply.entity.Bill;
import com.water.supply.entity.DataLineage;
import com.water.supply.entity.DataSyncRecord;
import com.water.supply.entity.IcCard;
import com.water.supply.entity.MeterReadRecord;
import com.water.supply.entity.PaymentOrder;
import com.water.supply.entity.WaterCompany;
import com.water.supply.enums.DataSyncStatusEnum;
import com.water.supply.exception.BusinessException;
import com.water.supply.feign.BillingClient;
import com.water.supply.feign.IcCardClient;
import com.water.supply.feign.MeterClient;
import com.water.supply.feign.PaymentClient;
import com.water.supply.result.Result;
import com.water.supply.result.ResultCode;
import com.water.supply.service.CustomerService;
import com.water.supply.service.DataLineageService;
import com.water.supply.service.DataSyncService;
import com.water.supply.service.WaterCompanyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class CompanyDataConsumer {

    private final ObjectMapper objectMapper;
    private final DataSyncService dataSyncService;
    private final DataLineageService dataLineageService;
    private final CustomerService customerService;
    private final WaterCompanyService waterCompanyService;
    private final AdapterRegistry adapterRegistry;
    private final FieldMappingApplier fieldMappingApplier;
    private final MeterClient meterClient;
    private final BillingClient billingClient;
    private final PaymentClient paymentClient;
    private final IcCardClient icCardClient;

    @KafkaListener(topics = {
            KafkaTopicConstants.TOPIC_COMPANY_DATA,
            KafkaTopicConstants.TOPIC_METER_READ,
            KafkaTopicConstants.TOPIC_BILLING_RESULT,
            KafkaTopicConstants.TOPIC_PAYMENT_RESULT,
            KafkaTopicConstants.TOPIC_IC_CARD_RESULT
    }, groupId = KafkaTopicConstants.GROUP_DATA_CENTER)
    public void onMessage(String payload) {
        DataSyncRecord record = null;
        String batchNo = null;
        try {
            CompanyDataDTO dto = objectMapper.readValue(payload, CompanyDataDTO.class);
            batchNo = dto.getBatchNo();
            // 仅打批次号/类型/体积，避免整包业务报文刷爆日志并泄漏敏感数据
            log.info("收到数据接入消息: batchNo={}, dataType={}, size={}", batchNo, dto.getDataType(), payload.length());
            record = dataSyncService.findByBatchNo(dto.getBatchNo());
            if (record != null && Integer.valueOf(DataSyncStatusEnum.SUCCESS.getCode()).equals(record.getStatus())) {
                log.info("批次已成功，跳过重投: batchNo={}", dto.getBatchNo());
                return;
            }
            if (record == null) {
                record = dataSyncService.saveSyncRecord(dto);
            }
            DispatchStat stat = dispatch(record, dto);
            dataSyncService.markResult(record.getId(), stat.getStatus(), stat.getFailReason());
        } catch (Exception e) {
            log.error("消费/分发失败: batchNo={}", batchNo, e);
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

    public DispatchStat dispatch(DataSyncRecord record, CompanyDataDTO dto) {
        List<String> dataList = dto.getDataList();
        if (dataList == null || dataList.isEmpty()) {
            return DispatchStat.fail("dataList 为空");
        }
        writeLineage(record, dto, 1, null, null, 0, null);
        String protocol = dto.getProtocol() == null || dto.getProtocol().isBlank() ? "http-json" : dto.getProtocol();
        String type = dto.getDataType() == null ? "" : dto.getDataType();
        int ok = 0;
        int fail = 0;
        String firstFail = null;
        for (String item : dataList) {
            try {
                List<StandardRecord> records;
                try {
                    Map<String,Object> ctx = new HashMap<>();
                    ctx.put("dataType", type);
                    records = adapterRegistry.parse(protocol, item, ctx);
                } catch (Exception e) {
                    writeLineage(record, dto, 2, null, null, 1, shorten(e));
                    throw e;
                }
                for (StandardRecord sr : records) {
                    try {
                        Map<String,Object> mapped = fieldMappingApplier.apply(protocol, type, sr.getFields());
                        sr.setFields(mapped);
                        writeLineage(record, dto, 3, null, null, 0, null);
                        dispatchOne(record, dto, sr, protocol);
                        ok++;
                    } catch (Exception e) {
                        fail++;
                        if (firstFail == null) firstFail = shorten(e);
                        log.error("分发单条数据失败: batchNo={}, data={}", dto.getBatchNo(),
                                sr.getRaw() != null && sr.getRaw().length() > 100 ? sr.getRaw().substring(0, 100) + "..." : sr.getRaw(), e);
                    }
                }
            } catch (Exception e) {
                fail++;
                if (firstFail == null) firstFail = shorten(e);
                log.error("适配解析失败: batchNo={}, data={}", dto.getBatchNo(),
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

    private void dispatchOne(DataSyncRecord record, CompanyDataDTO dto, StandardRecord sr, String protocol) {
        Map<String,Object> f = sr.getFields();
        String type = dto.getDataType() == null ? "" : dto.getDataType();
        String bizNo = null;
        String entity = null;
        switch (type) {
            case "meter" -> {
                MeterReadRecord rec = objectMapper.convertValue(f, MeterReadRecord.class);
                customerService.upsertFromData(rec.getCustomerNo(), rec.getCustomerName(), rec.getCompanyCode());
                checkResult(meterClient.submit(rec));
                bizNo = rec.getMeterNo(); entity = "MeterReadRecord";
            }
            case "bill" -> {
                Bill bill = objectMapper.convertValue(f, Bill.class);
                customerService.upsertFromData(bill.getCustomerNo(), bill.getCustomerName(), bill.getCompanyCode());
                checkResult(billingClient.generate(bill));
                bizNo = bill.getBillNo(); entity = "Bill";
            }
            case "payment" -> {
                PaymentOrder order = objectMapper.convertValue(f, PaymentOrder.class);
                checkResult(paymentClient.create(order));
                bizNo = order.getPaymentNo(); entity = "PaymentOrder";
            }
            case "iccard" -> {
                IcCard card = objectMapper.convertValue(f, IcCard.class);
                checkResultIdempotent(icCardClient.open(card), "已存在");
                bizNo = card.getCardNo(); entity = "IcCard";
            }
            case "company" -> {
                WaterCompany company = objectMapper.convertValue(f, WaterCompany.class);
                try {
                    waterCompanyService.registerCompany(company);
                } catch (BusinessException e) {
                    if (e.getMessage() == null || !e.getMessage().contains("已存在")) {
                        throw e;
                    }
                }
                bizNo = company.getCompanyCode(); entity = "WaterCompany";
            }
            default -> throw new IllegalArgumentException("未知 dataType：" + type);
        }
        writeLineage(record, dto, 4, entity, bizNo, 0, null);
    }

    private void writeLineage(DataSyncRecord record, CompanyDataDTO dto, int nodeNo, String targetEntity, String bizNo, int status, String failReason) {
        try {
            DataLineage l = new DataLineage();
            l.setBatchNo(dto.getBatchNo());
            l.setCompanyCode(dto.getCompanyCode());
            l.setDataType(dto.getDataType());
            l.setProtocol(dto.getProtocol());
            if (record != null) l.setSyncRecordId(record.getId());
            l.setNodeNo(nodeNo);
            l.setStatus(status);
            l.setTargetEntity(targetEntity);
            l.setTargetBizNo(bizNo);
            if (failReason != null && failReason.length() > 500) failReason = failReason.substring(0, 500);
            l.setFailReason(failReason);
            dataLineageService.save(l);
        } catch (Exception e) {
            log.warn("写数据血缘失败 node={}, batchNo={}", nodeNo, dto.getBatchNo(), e);
        }
    }

    private void checkResult(Result<?> r) {
        if (r != null && r.getCode() == ResultCode.SUCCESS.getCode()) {
            return;
        }
        String msg = (r != null && r.getMessage() != null && !r.getMessage().isBlank())
                ? r.getMessage()
                : (r != null ? r.toString() : "空响应");
        throw new IllegalStateException(msg);
    }

    private void checkResultIdempotent(Result<?> r, String existsHint) {
        try {
            checkResult(r);
        } catch (Exception e) {
            String msg = e.getMessage() == null ? "" : e.getMessage();
            if (!msg.contains(existsHint)) {
                throw e;
            }
        }
    }

    private static String shorten(Exception e) {
        String name = e.getClass().getSimpleName();
        String msg = e.getMessage() == null ? "" : e.getMessage();
        String text = name + ":" + msg;
        return text.length() > 500 ? text.substring(0, 500) : text;
    }

    public static final class DispatchStat {
        private final int status;
        private final String failReason;
        private DispatchStat(int status, String failReason) { this.status = status; this.failReason = failReason; }
        public static DispatchStat ok() { return new DispatchStat(DataSyncStatusEnum.SUCCESS.getCode(), null); }
        public static DispatchStat fail(String reason) { return new DispatchStat(DataSyncStatusEnum.FAILED.getCode(), reason); }
        public int getStatus(){ return status; }
        public String getFailReason(){ return failReason; }
    }
}