package org.openwater.asset.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.asset.entity.CustomerApply;

/** 申请单 Mapper——无手写 SQL；逻辑删/乐观锁/审计字段由 MpBaseEntity 承担。唯一键 uk_apply_no + 状态索引 idx_status。 */
public interface CustomerApplyMapper extends BaseMapper<CustomerApply> { }
