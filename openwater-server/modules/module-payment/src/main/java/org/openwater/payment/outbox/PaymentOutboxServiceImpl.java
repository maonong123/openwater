package org.openwater.payment.outbox;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.openwater.payment.outbox.mapper.PaymentOutboxMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 支付落账 outbox 服务实现（Phase ③ B3）。
 *
 * <p>事务语义设计备案（接口 javadoc 同源）：
 * ① {@link #rememberPending} REQUIRES_NEW 独立事务——主事务回滚时 PENDING 幸存=补偿链设计关键；
 * ② {@link #confirm} 不加 REQUIRES_NEW（REQUIRED 挂外层事务）——与本地落账原子提交，
 *    防「CONFIRMED 已记/落账已回滚」反向分叉；
 * ③ {@link #markFailed} 退避算术：next_retry_time=now+min(2^retry×30s, 30min)
 *    （retry=递增后 retry_count；2^1×30=60s 起步，2^6×30=1920s 起被 1800s 封顶）。
 */
@Slf4j
@Service
public class PaymentOutboxServiceImpl extends ServiceImpl<PaymentOutboxMapper, PaymentOutbox>
        implements PaymentOutboxService {

    /** 单次失败重试退避封顶：30min（秒） */
    private static final long MAX_BACKOFF_SECONDS = 1800L;

    /** DDL last_error VARCHAR(512) 对应的写入截断上限 */
    private static final int LAST_ERROR_MAX = 512;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void rememberPending(String eventType, String businessNo, String payloadJson) {
        PaymentOutbox row = new PaymentOutbox();
        row.setEventType(eventType);
        row.setBusinessNo(businessNo);
        row.setPayload(payloadJson);
        row.setStatus(PaymentOutbox.STATUS_PENDING);
        row.setRetryCount(0);
        try {
            baseMapper.insert(row);
        } catch (DuplicateKeyException e) {
            // uk_pob_event_biz 防重放（R-P3-9）：同（event_type, business_no）已有幸存行
            // （上轮回调 PENDING/CONFIRMED）→ 幂等吞并，不阻断回调主流程
            log.warn("outbox 重复事件按幂等吞并：eventType={}, businessNo={}", eventType, businessNo);
        }
    }

    @Override
    public int confirm(String businessNo) {
        // 挂调用方外层事务（REQUIRED）：与本地落账原子提交（见类 javadoc ②）。
        // T7-R：job CAS 先置 2（COMPENSATING），守卫放宽 in(0,2) 使 job 路径可达 CONFIRMED（评审 P1-1）
        return baseMapper.update(null,
                new UpdateWrapper<PaymentOutbox>()
                        .eq("business_no", businessNo)
                        .in("status", PaymentOutbox.STATUS_PENDING, PaymentOutbox.STATUS_COMPENSATING)
                        .set("status", PaymentOutbox.STATUS_CONFIRMED));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markFailed(String eventType, String businessNo, String error) {
        // T7-R：event_type 补全 uk 二元组过滤（评审 P2-1）
        List<PaymentOutbox> rows = lambdaQuery()
                .eq(PaymentOutbox::getEventType, eventType)
                .eq(PaymentOutbox::getBusinessNo, businessNo)
                .list();
        if (rows.isEmpty()) {
            log.warn("markFailed 未找到 outbox 行：eventType={}, businessNo={}", eventType, businessNo);
            return;
        }
        PaymentOutbox row = rows.get(0);
        int nextRetry = (row.getRetryCount() == null ? 0 : row.getRetryCount()) + 1;
        // 退避=2^retry×30s 封顶 30min（1L<<min(nextRetry,10) 防 long 移位溢出，×30 成秒，min 兜底封顶）
        long backoffSeconds = Math.min((1L << Math.min(nextRetry, 10)) * 30L, MAX_BACKOFF_SECONDS);
        row.setStatus(PaymentOutbox.STATUS_PENDING);
        row.setRetryCount(nextRetry);
        row.setNextRetryTime(LocalDateTime.now().plusSeconds(backoffSeconds));
        row.setLastError(error == null ? null
                : error.length() > LAST_ERROR_MAX ? error.substring(0, LAST_ERROR_MAX) : error);
        if (baseMapper.updateById(row) == 0) {
            // 乐观锁并发冲突（另一 worker 已推进该行）→ 放弃，不抛（job 捕获层保持无感）
            log.warn("markFailed 乐观锁并发冲突放弃：businessNo={}", businessNo);
        }
    }
}
