package org.openwater.payment.outbox;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.time.LocalDateTime;

/**
 * 支付落账 outbox 实体（本地消息表，Phase ③ B3 唯一后端新件）。
 * 基列五件套继承 MpBaseEntity（id/create_time/update_time/deleted/version）；
 * 业务列七枚对齐 V15__payment_outbox.sql（该 DDL 主键无 AUTO_INCREMENT——ASSIGN_ID
 * 显式雪花为唯一 id 源，见 PaymentOutboxMapper javadoc 迁移规约段）。
 *
 * <p>状态机（双路径，T7-R 对齐 评审 P1-1）：0 PENDING（rememberPending 独立事务写入，
 * 主事务回滚时幸存）；主回调路径 0→1 CONFIRMED（confirm 挂主事务随落账原子提交）；
 * job 重放路径 0→2 COMPENSATING（OutboxScanJob CAS 抢占）→ 1 CONFIRMED（重放成功/
 * 已核销幂等收口，confirm 守卫 in(0,2) 同式收口）；重放失败经 markFailed 退回 0
 * 并携带退避（retry_count+1 + next_retry_time）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_payment_outbox")
public class PaymentOutbox extends MpBaseEntity {

    /** 状态：0 待补偿（PENDING） */
    public static final int STATUS_PENDING = 0;
    /** 状态：1 已确认（CONFIRMED，补偿闭环终态） */
    public static final int STATUS_CONFIRMED = 1;
    /** 状态：2 补偿中（COMPENSATING，CAS 抢占态） */
    public static final int STATUS_COMPENSATING = 2;

    /** 事件类型（现仅 BILL_SETTLE） */
    private String eventType;

    /** 业务单号（payment_no）——uk_pob_event_biz（event_type+business_no）防重放幂等键 */
    private String businessNo;

    /** 补偿载荷 JSON（billNo+paidAmount） */
    private String payload;

    /** 状态：0待补偿 1已确认 2补偿中 */
    private Integer status;

    /** 重试次数（markFailed 每失败 +1） */
    private Integer retryCount;

    /** 下次重试时间（NULL=立即可扫） */
    private LocalDateTime nextRetryTime;

    /** 最近一次失败原因（写入侧 512 截断防溢出） */
    private String lastError;
}
