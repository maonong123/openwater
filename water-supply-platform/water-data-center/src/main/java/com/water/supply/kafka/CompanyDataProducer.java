package com.water.supply.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.water.supply.constant.KafkaTopicConstants;
import com.water.supply.dto.CompanyDataDTO;
import com.water.supply.exception.BusinessException;
import com.water.supply.result.ResultCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * 数据接入生产者：将二级/三级供水公司上报的数据发送到对应 topic
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CompanyDataProducer {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    /**
     * 根据数据类型路由到对应主题
     */
    public void send(CompanyDataDTO dto) {
        try {
            String topic = routeTopic(dto.getDataType());
            String payload = objectMapper.writeValueAsString(dto);
            kafkaTemplate.send(topic, dto.getCompanyCode(), payload).whenComplete((result, ex) -> {
                if (ex != null) {
                    log.error("Kafka 发送失败 topic={} company={}", topic, dto.getCompanyCode(), ex);
                } else {
                    log.debug("Kafka 发送成功 topic={} offset={}", topic, result.getRecordMetadata().offset());
                }
            });
            log.info("数据已发送至主题[{}/{}]: batchNo={}, company={}",
                    topic, dto.getDataType(), dto.getBatchNo(), dto.getCompanyCode());
        } catch (Exception e) {
            log.error("数据发送失败", e);
            throw new BusinessException(ResultCode.KAFKA_SEND_FAILED);
        }
    }

    private String routeTopic(String dataType) {
        if (dataType == null) {
            return KafkaTopicConstants.TOPIC_COMPANY_DATA;
        }
        return switch (dataType) {
            case "meter" -> KafkaTopicConstants.TOPIC_METER_READ;
            case "bill" -> KafkaTopicConstants.TOPIC_BILLING_RESULT;
            case "payment" -> KafkaTopicConstants.TOPIC_PAYMENT_RESULT;
            case "iccard" -> KafkaTopicConstants.TOPIC_IC_CARD_RESULT;
            default -> KafkaTopicConstants.TOPIC_COMPANY_DATA;
        };
    }
}
