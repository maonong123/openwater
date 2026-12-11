package com.water.supply.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.water.supply.constant.KafkaTopicConstants;
import com.water.supply.dto.CompanyDataDTO;
import com.water.supply.entity.DataSyncRecord;
import com.water.supply.enums.DataSyncStatusEnum;
import com.water.supply.service.DataSyncService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

/**
 * 死信消费：重试耗尽的消息落库 DataSyncRecord(DEAD_LETTER)，供人工排查与重放。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DeadLetterConsumer {

    private final ObjectMapper objectMapper;
    private final DataSyncService dataSyncService;

    @KafkaListener(topics = {
            KafkaTopicConstants.TOPIC_COMPANY_DATA_DLT,
            KafkaTopicConstants.TOPIC_METER_READ_DLT,
            KafkaTopicConstants.TOPIC_BILLING_RESULT_DLT,
            KafkaTopicConstants.TOPIC_PAYMENT_RESULT_DLT,
            KafkaTopicConstants.TOPIC_IC_CARD_RESULT_DLT
    }, groupId = KafkaTopicConstants.GROUP_DATA_CENTER_DLT)
    public void onDeadLetter(String payload,
                             @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
                             @Header(name = KafkaHeaders.DLT_EXCEPTION_MESSAGE, required = false) String exMessage) {
        log.error("死信消息: topic={}, error={}", topic, exMessage);
        try {
            CompanyDataDTO dto = objectMapper.readValue(payload, CompanyDataDTO.class);
            if (dto.getBatchNo() == null) {
                return;
            }
            DataSyncRecord existed = dataSyncService.findByBatchNo(dto.getBatchNo());
            if (existed == null) {
                existed = dataSyncService.saveSyncRecord(dto);
            }
            String reason = "DLT:" + (exMessage == null ? "未知异常" : abbreviate(exMessage));
            dataSyncService.markResult(existed.getId(), DataSyncStatusEnum.DEAD_LETTER.getCode(), reason);
        } catch (JsonProcessingException e) {
            // 脏消息无法解析 batchNo，保留原始死信在 Kafka 中供人工处理
            log.error("死信消息反序列化失败，无法建立批次关联: topic={}", topic, e);
        } catch (Exception e) {
            // 持久化失败必须抛出，避免 Kafka 提交 offset 后丢失可追踪的死信状态
            log.error("死信落库失败，将由 Kafka 容器重试: topic={}", topic, e);
            throw e;
        }
    }

    private static String abbreviate(String s) {
        return s.length() > 500 ? s.substring(0, 500) : s;
    }
}
