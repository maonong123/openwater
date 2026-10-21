package org.openwater.payment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.payment.entity.PaymentOrder;

/**
 * 支付单 Mapper（@MapperScan 全局注册，与 asset/metering/billing 同款空接口）
 *
 * <p>迁移规约（B1-7 sweep）：
 * ① id 策略=MpBaseEntity {@code ASSIGN_ID} 显式雪花——DDL 的 AUTO_INCREMENT 休眠声明
 *   （应用层恒赋值入库，不依赖库自增，DDL 声明仅为兼容兜底）；
 * ② uk/idx 命名=表前缀式（idx_pay_ 前缀）：uk_payment_no（旧源原名逐字保留）+
 *   idx_pay_bill_no / idx_pay_customer_no / idx_pay_company_code（V10__payment.sql）；
 * ③ @TableLogic deleted + @Version version 契约：逻辑删走 MP 注入、乐观锁由
 *   starter-data OptimisticLockerInnerInterceptor 承接。
 */
public interface PaymentOrderMapper extends BaseMapper<PaymentOrder> {
}
