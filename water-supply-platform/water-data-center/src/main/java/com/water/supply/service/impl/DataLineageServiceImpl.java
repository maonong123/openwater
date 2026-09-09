package com.water.supply.service.impl;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.water.supply.entity.DataLineage;
import com.water.supply.mapper.DataLineageMapper;
import com.water.supply.service.DataLineageService;
import org.springframework.stereotype.Service;
@Service public class DataLineageServiceImpl extends ServiceImpl<DataLineageMapper, DataLineage> implements DataLineageService {}