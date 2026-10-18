package org.openwater.asset.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.asset.entity.MeterChange;

/** 表务流水 Mapper——无手写 SQL；逻辑删/乐观锁/审计字段由 MpBaseEntity 承担。存表务流水，无唯一键。 */
public interface MeterChangeMapper extends BaseMapper<MeterChange> { }
