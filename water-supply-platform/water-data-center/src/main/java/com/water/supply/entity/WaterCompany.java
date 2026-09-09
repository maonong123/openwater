package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.water.supply.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 供水公司实体（二级/三级）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_water_company")
public class WaterCompany extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 公司编码，唯一 */
    private String companyCode;

    /** 公司名称 */
    private String companyName;

    /** 层级：1-总公司, 2-二级, 3-三级 */
    private Integer companyLevel;

    /** 上级公司编码 */
    private String parentCode;

    /** 所在省市 */
    private String province;
    private String city;

    /** 负责人 */
    private String manager;

    /** 联系电话 */
    private String phone;

    /** 状态：0-停用 1-启用 */
    private Integer status;
}
