package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.water.supply.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * IC卡实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_ic_card")
public class IcCard extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 卡号 */
    private String cardNo;

    /** 用户编号 */
    private String customerNo;

    /** 所属供水公司编码 */
    private String companyCode;

    /** 卡内余额 */
    private BigDecimal balance;

    /** 累计充值金额 */
    private BigDecimal totalRecharge;

    /** 卡状态: 0-正常 1-挂失 2-注销 */
    private Integer status;

    /** 最近充值时间 */
    private LocalDateTime lastRechargeTime;
}
