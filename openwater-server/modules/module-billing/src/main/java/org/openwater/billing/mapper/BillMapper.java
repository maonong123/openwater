package org.openwater.billing.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.billing.entity.Bill;

/**
 * 账单 Mapper（@MapperScan("org.openwater.**.mapper") 全局注册，asset/metering 同款空接口）
 *
 * <p>迁移规约（B1-7 sweep）：
 * ① id 策略=MpBaseEntity {@code ASSIGN_ID} 显式雪花——DDL 的 AUTO_INCREMENT 休眠声明
 *   （应用层恒赋值入库，不依赖库自增，DDL 声明仅为兼容兜底）；
 * ② uk/idx 命名=表前缀式（idx_bill_ 前缀）：uk_bill_no / uk_bill_natural（旧源原名逐字保留，
 *   customer_no+bill_month 幂等对）+ idx_bill_customer_no / idx_bill_company_code /
 *   idx_bill_status（V8__billing.sql）；
 * ③ @TableLogic deleted + @Version version 契约：逻辑删走 MP 注入、乐观锁由
 *   starter-data OptimisticLockerInnerInterceptor 承接。
 */
public interface BillMapper extends BaseMapper<Bill> {
}
