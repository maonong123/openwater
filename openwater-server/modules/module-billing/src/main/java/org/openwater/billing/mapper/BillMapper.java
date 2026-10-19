package org.openwater.billing.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.billing.entity.Bill;

/** 账单 Mapper（@MapperScan("org.openwater.**.mapper") 全局注册，asset/metering 同款空接口） */
public interface BillMapper extends BaseMapper<Bill> {
}
