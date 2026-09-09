package com.water.supply.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.water.supply.entity.WaterCompany;

import java.util.List;

/**
 * 供水公司服务
 */
public interface WaterCompanyService extends IService<WaterCompany> {

    /**
     * 按层级查询公司列表（2-二级, 3-三级）
     */
    List<WaterCompany> listByLevel(Integer level);

    /**
     * 接入/登记一家供水公司
     */
    Boolean registerCompany(WaterCompany company);

    /**
     * 修改供水公司（校验编码唯一性时排除自身）
     */
    Boolean updateCompany(WaterCompany company);

    /**
     * 删除供水公司（逻辑删除）
     */
    Boolean deleteCompany(Long id);

    /**
     * 修改公司启停状态（仅允许 0-停用 / 1-启用）
     */
    Boolean updateStatus(Long id, Integer status);
}
