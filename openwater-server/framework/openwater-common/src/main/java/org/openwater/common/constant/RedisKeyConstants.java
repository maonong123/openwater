package org.openwater.common.constant;

/**
 * Redis Key 常量（Phase 1a 内核仅保留当前用得到的 Key；
 * Kafka / 数据同步 / 公司层级相关常量已随旧代码裁剪，后续需要时再增补）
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
