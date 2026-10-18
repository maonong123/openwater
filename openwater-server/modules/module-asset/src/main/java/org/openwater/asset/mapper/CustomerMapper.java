package org.openwater.asset.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.openwater.asset.entity.Customer;

/** 客户 Mapper——无手写 SQL；逻辑删/乐观锁/审计字段由 MpBaseEntity 承担。唯一键 uk_customer_no。 */
public interface CustomerMapper extends BaseMapper<Customer> { }
