package org.openwater.asset.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.asset.entity.CustomerApply;

/**
 * 申请单 Mapper——无手写 SQL；逻辑删/乐观锁/审计字段由 MpBaseEntity 承担。
 * 唯一键 uk_apply_no（旧名逐字保留）+ 状态索引（DDL 实名 idx_ca_status，表前缀式）。
 *
 * <p>迁移规约（B1-7 sweep）：
 * ① id 策略=MpBaseEntity {@code ASSIGN_ID} 显式雪花——DDL 的 AUTO_INCREMENT 休眠声明
 *   （应用层恒赋值入库，不依赖库自增，DDL 声明仅为兼容兜底）；
 * ② uk/idx 命名=表前缀式（idx_ca_ 前缀）：uk_apply_no + idx_ca_customer_no / idx_ca_status
 *   （V4__asset.sql；uk_apply_no 为旧源原名逐字保留）；
 * ③ @TableLogic deleted + @Version version 契约：逻辑删走 MP 注入、乐观锁由
 *   starter-data OptimisticLockerInnerInterceptor 承接。
 */
public interface CustomerApplyMapper extends BaseMapper<CustomerApply> { }
