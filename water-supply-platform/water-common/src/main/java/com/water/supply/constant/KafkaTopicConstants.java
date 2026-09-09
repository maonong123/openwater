package com.water.supply.constant;

/**
 * Kafka 主题常量
 */
public interface KafkaTopicConstants {

    /** 供水公司基础数据接入主题 */
    String TOPIC_COMPANY_DATA = "water.company.data";

    /** 抄表数据接入主题 */
    String TOPIC_METER_READ = "water.meter.read";

    /** 对账结果主题 */
    String TOPIC_RECONCILE_RESULT = "water.reconcile.result";

    /** 支付结果主题 */
    String TOPIC_PAYMENT_RESULT = "water.payment.result";

    /** IC卡充值/写卡结果主题 */
    String TOPIC_IC_CARD_RESULT = "water.iccard.result";

    /** 账单生成结果主题 */
    String TOPIC_BILLING_RESULT = "water.billing.result";

    /** 消费者组前缀 */
    String GROUP_DATA_CENTER = "water-data-center-group";
    String GROUP_BIZ = "water-biz-group";
}
