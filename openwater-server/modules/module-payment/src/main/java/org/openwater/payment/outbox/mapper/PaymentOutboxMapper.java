package org.openwater.payment.outbox.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.payment.outbox.PaymentOutbox;

/**
 * 支付 outbox Mapper（@MapperScan("org.openwater.**.mapper") 全局注册——通配以 .mapper 包收口，
 * 故本接口落 outbox.mapper 子包而非 outbox 根包，硬约束备案；Phase ③ B3 新件）
 *
 * <p>迁移规约（B1-7 sweep 同款三行）：
 * ① id 策略=MpBaseEntity {@code ASSIGN_ID} 显式雪花——V15 DDL 主键即无 AUTO_INCREMENT
 *   （应用层恒赋值入库，不依赖库自增，V4/V10「自增休眠」声明的进一步归一）；
 * ② uk/idx 命名=表前缀式（pob 前缀）：uk_pob_event_biz（event_type+business_no，
 *   防重放幂等键，R-P3-9）+ idx_pob_status_retry（status+next_retry_time，
 *   OutboxScanJob 扫描条件专用，V15__payment_outbox.sql）；
 * ③ @TableLogic deleted + @Version version 契约：逻辑删走 MP 注入、乐观锁由
 *   starter-data OptimisticLockerInnerInterceptor 承接。
 */
public interface PaymentOutboxMapper extends BaseMapper<PaymentOutbox> {
}
