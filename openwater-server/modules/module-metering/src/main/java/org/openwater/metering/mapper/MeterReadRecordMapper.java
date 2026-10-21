package org.openwater.metering.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.metering.entity.MeterReadRecord;

/**
 * 抄表记录 Mapper（BaseMapper 空接口）。
 *
 * <p>迁移规约（B1-7 sweep）：
 * ① id 策略=MpBaseEntity {@code ASSIGN_ID} 显式雪花——DDL 的 AUTO_INCREMENT 休眠声明
 *   （应用层恒赋值入库，不依赖库自增，DDL 声明仅为兼容兜底）；
 * ② uk/idx 命名=表前缀式（idx_mrr_ 前缀）：uk_meter_natural（旧源原名逐字保留，
 *   customer_no+meter_no+read_time 幂等三元组）+ idx_mrr_customer_no / idx_mrr_company_code /
 *   idx_mrr_meter_no（V6__metering.sql）；
 * ③ @TableLogic deleted + @Version version 契约：逻辑删走 MP 注入、乐观锁由
 *   starter-data OptimisticLockerInnerInterceptor 承接。
 */
public interface MeterReadRecordMapper extends BaseMapper<MeterReadRecord> {
}
