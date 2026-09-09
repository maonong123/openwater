package com.water.supply.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.water.supply.entity.WaterCompany;
import com.water.supply.enums.CompanyLevelEnum;
import com.water.supply.exception.BusinessException;
import com.water.supply.mapper.WaterCompanyMapper;
import com.water.supply.result.ResultCode;
import com.water.supply.service.WaterCompanyService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 供水公司服务实现
 */
@Service
@RequiredArgsConstructor
public class WaterCompanyServiceImpl extends ServiceImpl<WaterCompanyMapper, WaterCompany>
        implements WaterCompanyService {

    @Override
    public List<WaterCompany> listByLevel(Integer level) {
        LambdaQueryWrapper<WaterCompany> wrapper = new LambdaQueryWrapper<>();
        if (level != null) {
            wrapper.eq(WaterCompany::getCompanyLevel, level);
        }
        wrapper.orderByAsc(WaterCompany::getCompanyCode);
        return this.list(wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean registerCompany(WaterCompany company) {
        if (company == null) {
            throw new BusinessException(ResultCode.WATER_COMPANY_NOT_SUPPORTED, "公司信息不能为空");
        }
        CompanyLevelEnum level = CompanyLevelEnum.of(company.getCompanyLevel());
        if (level == null) {
            throw new BusinessException(ResultCode.WATER_COMPANY_NOT_SUPPORTED);
        }
        if (company.getCompanyCode() == null || company.getCompanyCode().isBlank()) {
            throw new BusinessException(ResultCode.DATA_ALREADY_EXISTS, "公司编码不能为空");
        }
        long exists = this.count(new LambdaQueryWrapper<WaterCompany>()
                .eq(WaterCompany::getCompanyCode, company.getCompanyCode()));
        if (exists > 0) {
            throw new BusinessException(ResultCode.DATA_ALREADY_EXISTS, "公司编码已存在：" + company.getCompanyCode());
        }
        return this.save(company);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean updateCompany(WaterCompany company) {
        if (company == null || company.getId() == null) {
            throw new BusinessException(ResultCode.WATER_COMPANY_NOT_SUPPORTED, "公司信息或主键不能为空");
        }
        WaterCompany db = this.getById(company.getId());
        if (db == null) {
            throw new BusinessException(ResultCode.WATER_COMPANY_NOT_SUPPORTED, "公司不存在：id=" + company.getId());
        }
        if (company.getCompanyCode() == null || company.getCompanyCode().isBlank()) {
            throw new BusinessException(ResultCode.DATA_ALREADY_EXISTS, "公司编码不能为空");
        }
        CompanyLevelEnum level = CompanyLevelEnum.of(company.getCompanyLevel());
        if (level == null) {
            throw new BusinessException(ResultCode.WATER_COMPANY_NOT_SUPPORTED);
        }
        // 编码唯一性校验，排除自身
        long exists = this.count(new LambdaQueryWrapper<WaterCompany>()
                .eq(WaterCompany::getCompanyCode, company.getCompanyCode())
                .ne(WaterCompany::getId, company.getId()));
        if (exists > 0) {
            throw new BusinessException(ResultCode.DATA_ALREADY_EXISTS, "公司编码已存在：" + company.getCompanyCode());
        }
        return this.updateById(company);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean deleteCompany(Long id) {
        if (id == null) {
            throw new BusinessException(ResultCode.WATER_COMPANY_NOT_SUPPORTED, "主键不能为空");
        }
        WaterCompany db = this.getById(id);
        if (db == null) {
            throw new BusinessException(ResultCode.WATER_COMPANY_NOT_SUPPORTED, "公司不存在：id=" + id);
        }
        return this.removeById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean updateStatus(Long id, Integer status) {
        if (id == null) {
            throw new BusinessException(ResultCode.WATER_COMPANY_NOT_SUPPORTED, "主键不能为空");
        }
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException(ResultCode.WATER_COMPANY_NOT_SUPPORTED, "状态仅允许 0-停用 / 1-启用");
        }
        WaterCompany db = this.getById(id);
        if (db == null) {
            throw new BusinessException(ResultCode.WATER_COMPANY_NOT_SUPPORTED, "公司不存在：id=" + id);
        }
        return this.update(new LambdaUpdateWrapper<WaterCompany>()
                .eq(WaterCompany::getId, id)
                .set(WaterCompany::getStatus, status));
    }
}
