package com.water.supply.service.impl;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.water.supply.entity.FieldMapping;
import com.water.supply.mapper.FieldMappingMapper;
import com.water.supply.service.FieldMappingService;
import org.springframework.stereotype.Service;
@Service public class FieldMappingServiceImpl extends ServiceImpl<FieldMappingMapper, FieldMapping> implements FieldMappingService {}