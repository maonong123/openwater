package org.openwater.payment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.payment.entity.PaymentOrder;

/** 支付单 Mapper（@MapperScan 全局注册，与 asset/metering/billing 同款空接口） */
public interface PaymentOrderMapper extends BaseMapper<PaymentOrder> {
}
