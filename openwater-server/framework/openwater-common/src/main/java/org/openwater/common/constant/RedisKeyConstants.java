package org.openwater.common.constant;

/**
 * Redis Key 常量（Phase 1a 内核仅保留当前用得到的 Key；
 * 公司层级常量已随多级公司设计裁剪；Kafka/数据同步常量属旧 KafkaTopicConstants，本项目未移植）
 */
public interface RedisKeyConstants {

    /** 用户会话 token 前缀 */
    String USER_TOKEN = "water:token:";

    /** 幂等 / 分布式锁前缀 */
    String LOCK_PREFIX = "water:lock:";

    /** 接口限流计数前缀 */
    String RATE_LIMIT = "water:rate:";

    /** 抄表任务缓存 */
    String METER_TASK = "water:meter:task:";

    /** 对账单缓存 */
    String RECONCILE_BILL = "water:reconcile:bill:";
}
