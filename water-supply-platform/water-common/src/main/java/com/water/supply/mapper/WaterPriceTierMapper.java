package com.water.supply.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.water.supply.entity.WaterPriceTier;

// 不加 ：由 MybatisPlusConfig 的 Scan("com.water.supply.**.mapper") 统一注册，
// 否则 与 Scan 双通道会导致 MapperFactoryBean 重复定义（price-tier 接口 500）。
public interface WaterPriceTierMapper extends BaseMapper<WaterPriceTier> {
}
