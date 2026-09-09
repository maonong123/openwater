package com.water.supply.constant;

/**
 * Redis Key 常量
 */
public interface RedisKeyConstants {

    /** 供水公司缓存 */
    String WATER_COMPANY_CACHE = "water:company:";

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
