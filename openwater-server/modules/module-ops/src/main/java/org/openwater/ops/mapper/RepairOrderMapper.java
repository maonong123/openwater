package org.openwater.ops.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.ops.entity.RepairOrder;

/** 维修工单 Mapper（@MapperScan 全局注册，asset/metering/billing 同款空接口） */
public interface RepairOrderMapper extends BaseMapper<RepairOrder> {
}
