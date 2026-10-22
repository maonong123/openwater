package org.openwater.payment.outbox;

import com.baomidou.mybatisplus.extension.service.IService;

/**
 * 支付落账 outbox 服务（Phase ③ B3 本地消息表：支付回调落账的最终一致补偿）。
 *
 * <p>事务语义设计备案（spec §4 / plan §Task 7 定稿，REQUIRES_NEW 是本方案的设计关键）：
 * <ul>
 *   <li>{@link #rememberPending} 必须 REQUIRES_NEW 独立事务提交——分叉场景
 *       （远端渠道已扣款、本地主事务提交失败回滚）时 PENDING 记录必须幸存，
 *       OutboxScanJob 才有重放依据；若挂入主事务会随回滚湮灭，补偿链断裂。</li>
 *   <li>{@link #confirm} 反之必须挂入调用方外层事务（REQUIRED 默认，禁 REQUIRES_NEW）——
 *       CONFIRMED 与本地落账（账单核销/支付单抢占）须随主事务原子提交；若独立提交，
 *       主事务回滚后会留下「outbox 已 CONFIRMED/落账已回滚」的反向分叉，
 *       重放被 status=1 拦截，补偿永久失效。</li>
 *   <li>{@link #markFailed} 由 job 无外层事务调用（自带新事务）：COMPENSATING→PENDING
 *       回退 + retry_count+1 + next_retry_time 退避，退避后重新入扫。</li>
 * </ul>
 */
public interface PaymentOutboxService extends IService<PaymentOutbox> {

    /**
     * 独立事务（REQUIRES_NEW）写入 PENDING 补偿记录——必须先于远端核销调用；
     * uk_pob_event_biz 撞既有行（上轮回调 PENDING/CONFIRMED 幸存）按幂等吞并不阻断主流程。
     *
     * @param eventType   事件类型（现仅 BILL_SETTLE）
     * @param businessNo  业务单号（payment_no）
     * @param payloadJson 补偿载荷 JSON（{"billNo":...,"paidAmount":...}）
     */
    void rememberPending(String eventType, String businessNo, String payloadJson);

    /**
     * 置 CONFIRMED（守卫 status in(0,2)→1）：挂入调用方外层事务（REQUIRED），随本地落账原子提交。
     * 双路径同式收口（T7-R 评审 P1-1）：主回调路径 0→1；job 重放路径先 CAS 0→2（COMPENSATING）
     * 再 confirm 2→1——原 eq(status=0) 守卫使 job 路径 CONFIRMED 永不可达、行滞留 COMPENSATING。
     *
     * @return 受影响行数（0=无 status∈{0,2} 行可确认，如已被并发确认）
     */
    int confirm(String eventType, String businessNo);

    /**
     * 兼容旧单键签名（P4-B2 前调用面）：委托 {@link #confirm(String, String)}，
     * event_type 传 null=仅按 business_no 定位（现业务 event_type 单值 BILL_SETTLE 等价）。
     *
     * @deprecated P4-B2 双键化过渡垫片——新调用一律用双键；保留供既有测试/外部调用方平移。
     */
    @Deprecated
    default int confirm(String businessNo) {
        return confirm(null, businessNo);
    }

    /**
     * 补偿失败退避：COMPENSATING→PENDING + retry_count+1 +
     * next_retry_time=now+min(2^retry×30s, 30min) + last_error（512 截断）。
     * 定位过滤补全 uk 二元组（event_type+business_no，T7-R 评审 P2-1）。
     *
     * @param eventType  事件类型（uk_pob_event_biz 二元组前键，现仅 BILL_SETTLE）
     * @param businessNo 业务单号（payment_no）
     * @param error      失败原因（512 截断）
     */
    void markFailed(String eventType, String businessNo, String error);
}
